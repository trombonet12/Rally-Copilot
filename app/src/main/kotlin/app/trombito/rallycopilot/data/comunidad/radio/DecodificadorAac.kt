package app.trombito.rallycopilot.data.comunidad.radio

import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import java.io.IOException
import java.nio.ByteOrder
import java.nio.ShortBuffer

/** Audio PCM de 16 bits mono ya decodificado, listo para el [app.trombito.rallycopilot.data.voz.ReproductorPcm]. */
class PcmDecodificado(
    val muestras: ShortArray,
    val frecuenciaHz: Int,
)

/** Pasa el audio de una nota recibida a PCM; null si no se puede decodificar. Bloqueante: fuera del hilo principal. */
fun interface DecodificadorNota {
    fun decodificar(audio: ByteArray): PcmDecodificado?
}

/**
 * [DecodificadorNota] con [MediaExtractor] y [MediaCodec] (AAC-LC en MPEG-4, lo que graba `GrabadorMediaRecorder`), sin
 * archivos temporales: el audio se lee de memoria. Si el audio trae más de un canal se mezcla a mono. Está en el límite
 * de los 10 s de una nota, así que cabe de sobra en memoria (unos 320 KB de PCM).
 */
class DecodificadorAac : DecodificadorNota {
    override fun decodificar(audio: ByteArray): PcmDecodificado? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(FuenteEnMemoria(audio))
            decodificarPista(extractor)
        } catch (e: IOException) {
            Log.w(ETIQUETA, "Nota ilegible: ${e.javaClass.simpleName}")
            null
        } catch (e: IllegalStateException) {
            Log.w(ETIQUETA, "Nota no decodificable: ${e.javaClass.simpleName}")
            null
        } catch (e: IllegalArgumentException) {
            Log.w(ETIQUETA, "Nota con formato no válido: ${e.javaClass.simpleName}")
            null
        } finally {
            extractor.release()
        }
    }

    private fun decodificarPista(extractor: MediaExtractor): PcmDecodificado? {
        val pista =
            (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            }
        val formato = pista?.let { extractor.getTrackFormat(it) }
        val mime = formato?.getString(MediaFormat.KEY_MIME)
        if (pista == null || formato == null || mime == null) return null
        extractor.selectTrack(pista)
        val codec = MediaCodec.createDecoderByType(mime)
        return try {
            codec.configure(formato, null, null, 0)
            codec.start()
            bombear(extractor, codec, formato)
        } finally {
            codec.release()
        }
    }

    /** Alimenta al códec con las muestras del extractor y recoge el PCM hasta el fin del flujo. */
    private fun bombear(
        extractor: MediaExtractor,
        codec: MediaCodec,
        formatoInicial: MediaFormat,
    ): PcmDecodificado? {
        val info = MediaCodec.BufferInfo()
        var frecuencia = formatoInicial.enteroONulo(MediaFormat.KEY_SAMPLE_RATE) ?: FRECUENCIA_POR_DEFECTO
        var canales = formatoInicial.enteroONulo(MediaFormat.KEY_CHANNEL_COUNT) ?: 1
        val salida = AcumuladorPcm()
        var entradaTerminada = false
        var vueltas = 0
        while (vueltas++ < MAX_VUELTAS) {
            if (!entradaTerminada) entradaTerminada = alimentar(extractor, codec)
            val indice = codec.dequeueOutputBuffer(info, ESPERA_US)
            when {
                indice == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val nuevo = codec.outputFormat
                    frecuencia = nuevo.enteroONulo(MediaFormat.KEY_SAMPLE_RATE) ?: frecuencia
                    canales = nuevo.enteroONulo(MediaFormat.KEY_CHANNEL_COUNT) ?: canales
                }

                indice >= 0 -> {
                    codec.getOutputBuffer(indice)?.let { buffer ->
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        salida.agregar(buffer.order(ByteOrder.nativeOrder()).asShortBuffer(), canales)
                    }
                    codec.releaseOutputBuffer(indice, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        return salida.resultado(frecuencia)
                    }
                }
            }
        }
        Log.w(ETIQUETA, "La decodificación no termina: se descarta la nota")
        return null
    }

    /** Pasa una muestra del extractor al códec; `true` cuando ya no quedan más (se avisa el fin del flujo). */
    private fun alimentar(
        extractor: MediaExtractor,
        codec: MediaCodec,
    ): Boolean {
        val indice = codec.dequeueInputBuffer(ESPERA_US)
        val buffer = if (indice < 0) null else codec.getInputBuffer(indice)
        if (buffer == null) return false
        val leidos = extractor.readSampleData(buffer, 0)
        val fin = leidos < 0
        if (fin) {
            codec.queueInputBuffer(indice, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        } else {
            codec.queueInputBuffer(indice, 0, leidos, extractor.sampleTime, 0)
            extractor.advance()
        }
        return fin
    }

    private fun MediaFormat.enteroONulo(clave: String): Int? = if (containsKey(clave)) getInteger(clave) else null

    private class FuenteEnMemoria(
        private val datos: ByteArray,
    ) : MediaDataSource() {
        override fun readAt(
            position: Long,
            buffer: ByteArray,
            offset: Int,
            size: Int,
        ): Int {
            if (position >= datos.size) return -1
            val n = minOf(size.toLong(), datos.size - position).toInt()
            System.arraycopy(datos, position.toInt(), buffer, offset, n)
            return n
        }

        override fun getSize(): Long = datos.size.toLong()

        override fun close() = Unit
    }

    private companion object {
        const val ETIQUETA = "RadioGrupo"
        const val ESPERA_US = 10_000L
        const val FRECUENCIA_POR_DEFECTO = 16_000
        const val MAX_VUELTAS = 1_500
    }
}

/** Junta los bloques de PCM que salen del códec, mezclando a mono si vienen con varios canales. */
private class AcumuladorPcm {
    private var muestras = ShortArray(TAMANO_INICIAL)
    private var total = 0

    fun agregar(
        bloque: ShortBuffer,
        canales: Int,
    ) {
        val paso = canales.coerceAtLeast(1)
        while (bloque.remaining() >= paso) {
            var suma = 0
            repeat(paso) { suma += bloque.get() }
            if (total == muestras.size) muestras = muestras.copyOf(muestras.size * 2)
            muestras[total++] = (suma / paso).toShort()
        }
    }

    fun resultado(frecuenciaHz: Int): PcmDecodificado? =
        if (total == 0) null else PcmDecodificado(muestras.copyOf(total), frecuenciaHz)

    private companion object {
        const val TAMANO_INICIAL = 16_000
    }
}
