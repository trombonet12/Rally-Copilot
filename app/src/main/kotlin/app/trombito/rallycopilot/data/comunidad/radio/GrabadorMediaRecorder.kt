package app.trombito.rallycopilot.data.comunidad.radio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import app.trombito.rallycopilot.data.audio.ReservaAudio
import app.trombito.rallycopilot.data.audio.RutaAudio
import app.trombito.rallycopilot.data.audio.UsoRuta
import app.trombito.rallycopilot.motor.comunidad.radio.LimitesRadio
import java.io.File
import java.io.IOException

/**
 * [GrabadorNota] sobre [MediaRecorder]: AAC-LC mono a 16 kHz y 24 kbps en un MPEG-4 (unos 3 KB por segundo, sin
 * dependencias nuevas). Con un intercom de casco ([ruta]) graba por su micrófono (fuente de comunicación y casco como
 * dispositivo preferido, en Android 9 o posterior); sin él, por el del móvil. El archivo es temporal en la caché y se
 * borra al acabar. [permiso] dice si `RECORD_AUDIO` está concedido.
 */
class GrabadorMediaRecorder(
    private val contexto: Context,
    private val ruta: RutaAudio,
    private val permiso: () -> Boolean,
    /** Reloj monótono en ms para medir lo que dura la nota. */
    private val reloj: () -> Long,
    /** Espera bloqueante (el canal del casco tarda un poco en abrirse); en las pruebas, sin dormir. */
    private val esperar: (Long) -> Unit = { ms -> Thread.sleep(ms) },
) : GrabadorNota {
    override fun iniciar(): GrabacionEnCurso? = if (permiso()) abrir() else null

    private fun abrir(): GrabacionEnCurso? {
        val reserva = ruta.reservar(UsoRuta.ENTRADA)
        val casco = reserva.dispositivo != null
        val archivo =
            try {
                File.createTempFile(PREFIJO, SUFIJO, contexto.cacheDir)
            } catch (e: IOException) {
                Log.w(ETIQUETA, "Sin archivo temporal para la nota: ${e.javaClass.simpleName}")
                reserva.close()
                null
            }
        return if (archivo == null) null else grabar(archivo, reserva, casco)
    }

    @Suppress("TooGenericExceptionCaught") // MediaRecorder lanza RuntimeException a secas si el micrófono está ocupado
    private fun grabar(
        archivo: File,
        reserva: ReservaAudio,
        casco: Boolean,
    ): GrabacionEnCurso? {
        val grabadora = crearGrabadora()
        return try {
            if (casco) esperar(reserva.msHastaListo())
            configurar(grabadora, archivo, reserva, casco)
            grabadora.prepare()
            grabadora.start()
            GrabacionMediaRecorder(grabadora, archivo, reserva, reloj, reloj())
        } catch (e: RuntimeException) {
            Log.w(ETIQUETA, "No se pudo abrir el micrófono para la radio: ${e.javaClass.simpleName}")
            abandonar(grabadora, archivo, reserva)
            null
        } catch (e: IOException) {
            Log.w(ETIQUETA, "No se pudo preparar la grabación de la radio: ${e.javaClass.simpleName}")
            abandonar(grabadora, archivo, reserva)
            null
        }
    }

    private fun crearGrabadora(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(contexto)
        } else {
            @Suppress("DEPRECATION") // el constructor con contexto es de Android 12; minSdk es 26
            MediaRecorder()
        }

    private fun configurar(
        grabadora: MediaRecorder,
        archivo: File,
        reserva: ReservaAudio,
        casco: Boolean,
    ) {
        val fuente = if (casco) MediaRecorder.AudioSource.VOICE_COMMUNICATION else MediaRecorder.AudioSource.MIC
        grabadora.setAudioSource(fuente)
        grabadora.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        grabadora.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        grabadora.setAudioSamplingRate(FRECUENCIA_HZ)
        grabadora.setAudioChannels(1)
        grabadora.setAudioEncodingBitRate(BITRATE)
        grabadora.setMaxDuration(LimitesRadio.MAX_DURACION_MS)
        grabadora.setOutputFile(archivo.absolutePath)
        if (casco && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ruta.infoEntrada(reserva)?.let { grabadora.setPreferredDevice(it) }
        }
    }

    private fun abandonar(
        grabadora: MediaRecorder,
        archivo: File,
        reserva: ReservaAudio,
    ) {
        grabadora.release()
        archivo.delete()
        reserva.close()
    }

    private companion object {
        const val ETIQUETA = "RadioGrupo"
        const val PREFIJO = "radio"
        const val SUFIJO = ".m4a"
        const val FRECUENCIA_HZ = 16_000
        const val BITRATE = 24_000
    }
}

/** La grabación abierta de [GrabadorMediaRecorder]. */
private class GrabacionMediaRecorder(
    private val grabadora: MediaRecorder,
    private val archivo: File,
    private val reserva: ReservaAudio,
    private val reloj: () -> Long,
    private val inicioMs: Long,
) : GrabacionEnCurso {
    private var cerrada = false

    @Synchronized
    override fun amplitud(): Int =
        if (cerrada) {
            0
        } else {
            try {
                grabadora.maxAmplitude
            } catch (e: IllegalStateException) {
                Log.w(ETIQUETA, "No se pudo medir la amplitud: ${e.javaClass.simpleName}")
                0
            }
        }

    @Synchronized
    @Suppress("TooGenericExceptionCaught") // stop() lanza RuntimeException a secas si no llegó a haber audio
    override fun terminar(): AudioGrabado? {
        if (cerrada) return null
        val duracion = (reloj() - inicioMs).toInt()
        val parada =
            try {
                grabadora.stop()
                true
            } catch (e: RuntimeException) {
                Log.w(ETIQUETA, "La grabación de la radio no tiene audio: ${e.javaClass.simpleName}")
                false
            }
        val bytes = if (parada) leer() else null
        liberar()
        return bytes?.let { AudioGrabado(it, duracion.coerceIn(1, LimitesRadio.MAX_DURACION_MS)) }
    }

    @Synchronized
    override fun cancelar() {
        if (!cerrada) liberar()
    }

    private fun leer(): ByteArray? =
        try {
            archivo.readBytes().takeIf { it.isNotEmpty() }
        } catch (e: IOException) {
            Log.w(ETIQUETA, "No se pudo leer la nota grabada: ${e.javaClass.simpleName}")
            null
        }

    private fun liberar() {
        cerrada = true
        grabadora.release()
        archivo.delete()
        reserva.close()
    }

    private companion object {
        const val ETIQUETA = "RadioGrupo"
    }
}
