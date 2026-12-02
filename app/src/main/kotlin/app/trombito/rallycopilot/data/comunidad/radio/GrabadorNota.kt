package app.trombito.rallycopilot.data.comunidad.radio

/** El audio de una nota ya grabada: AAC-LC mono en MPEG-4 ([bytes]) y lo que duró ([duracionMs]). */
class AudioGrabado(
    val bytes: ByteArray,
    val duracionMs: Int,
)

/** Una grabación de la radio en curso. Todas las llamadas son bloqueantes: hacerlas fuera del hilo principal. */
interface GrabacionEnCurso {
    /** Amplitud de pico (0–32767) desde la última llamada; 0 si no se puede medir. */
    fun amplitud(): Int

    /** Para la grabación y devuelve el audio; null si no se grabó nada utilizable. Libera el micrófono. */
    fun terminar(): AudioGrabado?

    /** Descarta la grabación y libera el micrófono. Se puede llamar después de [terminar]. */
    fun cancelar()
}

/** Abre el micrófono para una nota de la radio; null si no se puede (sin permiso, micrófono en uso). */
fun interface GrabadorNota {
    fun iniciar(): GrabacionEnCurso?
}
