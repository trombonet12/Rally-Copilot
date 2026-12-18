package app.trombito.rallycopilot.data.repeticion.render

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.view.Surface
import java.io.File

/**
 * Contexto EGL con `EGL_RECORDABLE_ANDROID` sobre la superficie de entrada de un codificador: lo que se dibuja y se
 * «intercambia» entra como fotograma de vídeo con el instante que se fije en [fijarInstante].
 */
internal class ContextoEgl(
    superficie: Surface,
) {
    private var display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private var contexto: EGLContext = EGL14.EGL_NO_CONTEXT
    private var ventana: EGLSurface = EGL14.EGL_NO_SURFACE

    init {
        check(display != EGL14.EGL_NO_DISPLAY) { "Sin pantalla EGL" }
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) { "eglInitialize falló" }
        val atributos =
            intArrayOf(
                EGL14.EGL_RED_SIZE,
                8,
                EGL14.EGL_GREEN_SIZE,
                8,
                EGL14.EGL_BLUE_SIZE,
                8,
                EGL14.EGL_ALPHA_SIZE,
                8,
                EGL14.EGL_RENDERABLE_TYPE,
                EGLExt.EGL_OPENGL_ES3_BIT_KHR,
                EGLExt.EGL_RECORDABLE_ANDROID,
                1,
                EGL14.EGL_NONE,
            )
        val configs = arrayOfNulls<EGLConfig>(1)
        val n = IntArray(1)
        check(EGL14.eglChooseConfig(display, atributos, 0, configs, 0, 1, n, 0) && n[0] > 0) {
            "Sin configuración EGL grabable ES 3"
        }
        contexto =
            EGL14.eglCreateContext(
                display,
                configs[0],
                EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE),
                0,
            )
        check(contexto != EGL14.EGL_NO_CONTEXT) { "eglCreateContext falló: ${EGL14.eglGetError()}" }
        ventana = EGL14.eglCreateWindowSurface(display, configs[0], superficie, intArrayOf(EGL14.EGL_NONE), 0)
        check(ventana != EGL14.EGL_NO_SURFACE) { "eglCreateWindowSurface falló: ${EGL14.eglGetError()}" }
    }

    fun activar() = check(EGL14.eglMakeCurrent(display, ventana, ventana, contexto)) { "eglMakeCurrent falló" }

    fun fijarInstante(nanos: Long) {
        EGLExt.eglPresentationTimeANDROID(display, ventana, nanos)
    }

    fun intercambiar() =
        check(EGL14.eglSwapBuffers(display, ventana)) { "eglSwapBuffers falló: ${EGL14.eglGetError()}" }

    fun liberar() {
        if (display != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (ventana != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, ventana)
            if (contexto != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, contexto)
            EGL14.eglReleaseThread()
            EGL14.eglTerminate(display)
        }
        display = EGL14.EGL_NO_DISPLAY
    }
}

/** H.264 por `MediaCodec` con entrada por superficie, multiplexado en MP4 con `MediaMuxer`. */
internal class CodificadorMp4(
    ancho: Int,
    alto: Int,
    fps: Int,
    bitsPorSegundo: Int,
    private val salida: File,
) {
    private val codec: MediaCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    val superficie: Surface
    private val muxer: MediaMuxer
    private var pista = -1
    private var muxerIniciado = false
    private val info = MediaCodec.BufferInfo()
    var nombreCodec: String = codec.name
        private set

    init {
        val formato =
            MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, ancho, alto).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitsPorSegundo)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
        codec.configure(formato, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        superficie = codec.createInputSurface()
        codec.start()
        salida.parentFile?.mkdirs()
        muxer = MediaMuxer(salida.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    }

    /** Pasa al muxer lo que el codificador tenga listo. Con [esperarFin] bloquea hasta el final del flujo. */
    fun vaciar(esperarFin: Boolean) {
        var intentosVacios = 0
        while (true) {
            val i = codec.dequeueOutputBuffer(info, if (esperarFin) TIMEOUT_US else 0L)
            when {
                i == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!esperarFin) return
                    check(++intentosVacios < INTENTOS_FIN) { "El codificador no llegó al final del flujo" }
                }

                i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    check(!muxerIniciado) { "Formato de salida cambiado dos veces" }
                    pista = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                    muxerIniciado = true
                }

                i >= 0 -> {
                    val buffer = checkNotNull(codec.getOutputBuffer(i)) { "Buffer de salida nulo" }
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0 && muxerIniciado) {
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        muxer.writeSampleData(pista, buffer, info)
                    }
                    codec.releaseOutputBuffer(i, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
    }

    fun terminar() {
        codec.signalEndOfInputStream()
        vaciar(esperarFin = true)
    }

    fun liberar() {
        runCatching { codec.stop() }
        codec.release()
        if (muxerIniciado) runCatching { muxer.stop() }
        muxer.release()
        superficie.release()
    }

    private companion object {
        const val TIMEOUT_US = 10_000L
        const val INTENTOS_FIN = 500
    }
}
