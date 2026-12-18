package app.trombito.rallycopilot.data.repeticion.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import app.trombito.rallycopilot.data.repeticion.MezcladorMusica
import app.trombito.rallycopilot.data.repeticion.recursoRaw
import app.trombito.rallycopilot.domain.repeticion.PistaMusica
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException
import javax.inject.Inject
import kotlin.math.min

/** PCM de 16 bits entrelazado ya decodificado. */
internal class PcmDecodificado(
    val muestras: ShortArray,
    val canales: Int,
    val frecuenciaHz: Int,
)

/** Una muestra de AAC lista para el multiplexor. */
internal class MuestraAac(
    val datos: ByteArray,
    val instanteUs: Long,
    val banderas: Int,
)

/** Estado de una codificación a AAC en curso (lo que se envió, lo recogido y si ya acabó). */
private class EstadoCodificacion {
    var enviadas = 0
    var finEnviado = false
    var fin = false
    var formato: MediaFormat? = null
    val muestras = ArrayList<MuestraAac>()
}

/**
 * Pone el audio sobre el MP4 del render: la pista de música CC BY 4.0 (MP3 de `res/raw`, si la hay) decodificada con
 * `MediaCodec` y recortada o repetida con [AjustePcm] (duración exacta y fundido final), más la voz del copiloto
 * ([MezclaVoz]: sintetizada fuera de línea, con la música rebajada bajo ella). El resultado se codifica a AAC-LC y se
 * multiplexa junto al vídeo con `MediaMuxer`, que copia las muestras de vídeo sin recodificarlas. Bloqueante.
 */
@Suppress("TooManyFunctions")
class MezcladorMusicaAndroid
    @Inject
    constructor(
        @ApplicationContext private val contexto: Context,
        private val sintetizador: SintetizadorVocesTts,
    ) : MezcladorMusica {
        override suspend fun mezclar(
            videoSinAudio: File,
            pista: PistaMusica?,
            voces: List<FraseVoz>,
            duracionS: Double,
            salida: File,
            cancelado: () -> Boolean,
        ) {
            val pcm =
                if (pista != null) {
                    decodificar(pista.recursoRaw(), duracionS, cancelado)
                } else {
                    PcmDecodificado(ShortArray(0), CANALES_SIN_MUSICA, FRECUENCIA_SIN_MUSICA_HZ)
                }
            val ajustado = AjustePcm.ajustar(pcm.muestras, pcm.canales, pcm.frecuenciaHz, duracionS)
            val frases = sintetizador.sintetizar(voces)
            if (cancelado()) throw CancellationException("Cancelado")
            val conVoz =
                if (frases.isEmpty()) ajustado else MezclaVoz.mezclar(ajustado, pcm.canales, pcm.frecuenciaHz, frases)
            val (formato, aac) = codificar(conVoz, pcm.canales, pcm.frecuenciaHz, cancelado)
            multiplexar(videoSinAudio, formato, aac, salida, cancelado)
        }

        /** Decodifica el MP3 hasta tener [duracionS] de audio (o hasta el final de la pista, si es más corta). */
        private fun decodificar(
            recurso: Int,
            duracionS: Double,
            cancelado: () -> Boolean,
        ): PcmDecodificado {
            contexto.resources.openRawResourceFd(recurso).use { afd ->
                val extractor = MediaExtractor()
                var codec: MediaCodec? = null
                try {
                    extractor.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    val pista = pistaDe(extractor, "audio/")
                    extractor.selectTrack(pista)
                    val formato = extractor.getTrackFormat(pista)
                    val dec = MediaCodec.createDecoderByType(checkNotNull(formato.getString(MediaFormat.KEY_MIME)))
                    codec = dec
                    dec.configure(formato, null, null, 0)
                    dec.start()
                    return bombear(extractor, dec, formato, duracionS, cancelado)
                } finally {
                    runCatching { codec?.stop() }
                    codec?.release()
                    extractor.release()
                }
            }
        }

        private fun bombear(
            extractor: MediaExtractor,
            dec: MediaCodec,
            formato: MediaFormat,
            duracionS: Double,
            cancelado: () -> Boolean,
        ): PcmDecodificado {
            var canales = formato.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var hz = formato.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var acumulado = ShortArray(hz * canales * INICIO_S)
            var usadas = 0
            val info = MediaCodec.BufferInfo()
            var entradaTerminada = false
            var salidaTerminada = false
            while (!salidaTerminada && usadas < duracionS * hz * canales) {
                if (cancelado()) throw CancellationException("Cancelado")
                if (!entradaTerminada) entradaTerminada = alimentar(extractor, dec)
                val i = dec.dequeueOutputBuffer(info, TIMEOUT_US)
                when {
                    i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        canales = dec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        hz = dec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }

                    i >= 0 -> {
                        val buffer = checkNotNull(dec.getOutputBuffer(i)).order(ByteOrder.nativeOrder())
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        val cortas = buffer.asShortBuffer()
                        val n = cortas.remaining()
                        if (usadas + n > acumulado.size) {
                            acumulado = acumulado.copyOf(maxOf(acumulado.size * 2, usadas + n))
                        }
                        cortas.get(acumulado, usadas, n)
                        usadas += n
                        salidaTerminada = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        dec.releaseOutputBuffer(i, false)
                    }
                }
            }
            return PcmDecodificado(acumulado.copyOf(usadas), canales, hz)
        }

        /** Pasa una muestra del extractor al decodificador; true cuando ya no queda más entrada. */
        private fun alimentar(
            extractor: MediaExtractor,
            dec: MediaCodec,
        ): Boolean {
            val i = dec.dequeueInputBuffer(TIMEOUT_US)
            if (i < 0) return false
            val buffer = checkNotNull(dec.getInputBuffer(i))
            val n = extractor.readSampleData(buffer, 0)
            return if (n < 0) {
                dec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                true
            } else {
                dec.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                extractor.advance()
                false
            }
        }

        /** Codifica [pcm] a AAC-LC; devuelve el formato de salida (con su configuración) y las muestras. */
        private fun codificar(
            pcm: ShortArray,
            canales: Int,
            hz: Int,
            cancelado: () -> Boolean,
        ): Pair<MediaFormat, List<MuestraAac>> {
            val formato =
                MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, hz, canales).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, BITRATE_AAC)
                }
            val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            try {
                enc.configure(formato, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                enc.start()
                val estado = EstadoCodificacion()
                val info = MediaCodec.BufferInfo()
                while (!estado.fin) {
                    if (cancelado()) throw CancellationException("Cancelado")
                    if (!estado.finEnviado) enviar(enc, pcm, canales, hz, estado)
                    recoger(enc, info, estado)
                }
                return checkNotNull(estado.formato) { "El codificador de audio no dio formato" } to estado.muestras
            } finally {
                runCatching { enc.stop() }
                enc.release()
            }
        }

        /** Mete en el codificador el siguiente trozo de [pcm] (o el fin de flujo si ya no queda). */
        private fun enviar(
            enc: MediaCodec,
            pcm: ShortArray,
            canales: Int,
            hz: Int,
            estado: EstadoCodificacion,
        ) {
            val i = enc.dequeueInputBuffer(TIMEOUT_US)
            if (i < 0) return
            val buffer = checkNotNull(enc.getInputBuffer(i)).order(ByteOrder.nativeOrder())
            buffer.clear()
            val n = min(buffer.capacity() / Short.SIZE_BYTES / canales * canales, pcm.size - estado.enviadas)
            val us = estado.enviadas.toLong() / canales * MICRO / hz
            if (n <= 0) {
                enc.queueInputBuffer(i, 0, 0, us, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                estado.finEnviado = true
            } else {
                buffer.asShortBuffer().put(pcm, estado.enviadas, n)
                enc.queueInputBuffer(i, 0, n * Short.SIZE_BYTES, us, 0)
                estado.enviadas += n
            }
        }

        /** Recoge lo que el codificador tenga listo: el formato de salida o una muestra de AAC. */
        private fun recoger(
            enc: MediaCodec,
            info: MediaCodec.BufferInfo,
            estado: EstadoCodificacion,
        ) {
            val o = enc.dequeueOutputBuffer(info, TIMEOUT_US)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                estado.formato = enc.outputFormat
            } else if (o >= 0) {
                val buffer = checkNotNull(enc.getOutputBuffer(o))
                if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                    val datos = ByteArray(info.size)
                    buffer.limit(info.offset + info.size)
                    buffer.position(info.offset)
                    buffer.get(datos)
                    estado.muestras += MuestraAac(datos, info.presentationTimeUs, info.flags)
                }
                estado.fin = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                enc.releaseOutputBuffer(o, false)
            }
        }

        /** Escribe [salida] con el vídeo de [video] (sin recodificar) y las muestras [aac], por orden de tiempo. */
        private fun multiplexar(
            video: File,
            formatoAudio: MediaFormat,
            aac: List<MuestraAac>,
            salida: File,
            cancelado: () -> Boolean,
        ) {
            val extractor = MediaExtractor()
            var muxer: MediaMuxer? = null
            var iniciado = false
            try {
                extractor.setDataSource(video.path)
                val pistaVideo = pistaDe(extractor, "video/")
                extractor.selectTrack(pistaVideo)
                val formatoVideo = extractor.getTrackFormat(pistaVideo)
                val m = MediaMuxer(salida.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                muxer = m
                val pv = m.addTrack(formatoVideo)
                val pa = m.addTrack(formatoAudio)
                m.start()
                iniciado = true
                intercalar(extractor, m, pv, pa, aac, tamanoMuestraVideo(formatoVideo), cancelado)
            } finally {
                extractor.release()
                if (iniciado) runCatching { muxer?.stop() }
                muxer?.release()
            }
        }

        private fun tamanoMuestraVideo(formato: MediaFormat): Int =
            maxOf(
                MIN_MUESTRA_VIDEO,
                if (formato.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    formato.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                } else {
                    0
                },
            )

        /** Escribe en el multiplexor, siempre la más antigua primero, las muestras de vídeo y las de audio. */
        @Suppress("LongParameterList")
        private fun intercalar(
            extractor: MediaExtractor,
            muxer: MediaMuxer,
            pistaVideo: Int,
            pistaAudio: Int,
            aac: List<MuestraAac>,
            tamanoVideo: Int,
            cancelado: () -> Boolean,
        ) {
            val buffer = ByteBuffer.allocate(tamanoVideo)
            val info = MediaCodec.BufferInfo()
            var ia = 0
            var contador = 0
            while (extractor.sampleTime >= 0L || ia < aac.size) {
                if (++contador % COMPROBAR_CADA == 0 && cancelado()) throw CancellationException("Cancelado")
                val tVideo = extractor.sampleTime
                val tAudio = if (ia < aac.size) aac[ia].instanteUs else Long.MAX_VALUE
                if (tVideo in 0L..tAudio) {
                    copiarMuestraVideo(extractor, muxer, pistaVideo, buffer, info)
                } else {
                    val muestra = aac[ia++]
                    info.set(0, muestra.datos.size, muestra.instanteUs, 0)
                    muxer.writeSampleData(pistaAudio, ByteBuffer.wrap(muestra.datos), info)
                }
            }
        }

        private fun copiarMuestraVideo(
            extractor: MediaExtractor,
            muxer: MediaMuxer,
            pista: Int,
            buffer: ByteBuffer,
            info: MediaCodec.BufferInfo,
        ) {
            buffer.clear()
            val n = extractor.readSampleData(buffer, 0)
            if (n >= 0) {
                buffer.position(0)
                buffer.limit(n)
                val sincronia = extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
                val banderas = if (sincronia) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                info.set(0, n, extractor.sampleTime, banderas)
                muxer.writeSampleData(pista, buffer, info)
            }
            extractor.advance()
        }

        private fun pistaDe(
            extractor: MediaExtractor,
            prefijoMime: String,
        ): Int =
            (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith(prefijoMime) == true
            } ?: error("El archivo no tiene pista $prefijoMime")

        private companion object {
            const val TIMEOUT_US = 10_000L
            const val MICRO = 1_000_000L
            const val INICIO_S = 4
            const val CANALES_SIN_MUSICA = 1
            const val FRECUENCIA_SIN_MUSICA_HZ = 44_100
            const val BITRATE_AAC = 128_000
            const val MIN_MUESTRA_VIDEO = 2 * 1024 * 1024
            const val COMPROBAR_CADA = 64
        }
    }
