package app.trombito.rallycopilot.motor.comunidad.radio

import app.trombito.rallycopilot.motor.comunidad.ComunidadInvalida
import app.trombito.rallycopilot.motor.comunidad.MiembroFirmado

/** Un mensaje de radio no es utilizable: no descifra, está mal formado, es demasiado grande o su autor no vale. */
class NotaRadioInvalida(
    mensaje: String,
    causa: Throwable? = null,
) : ComunidadInvalida(mensaje, causa)

/** Límites de la radio del grupo (H47): notas de voz cortas, que caben de sobra en un evento de relay. */
object LimitesRadio {
    /** Lo máximo que dura una nota grabada (la grabación se corta sola a los 10 s). */
    const val MAX_DURACION_MS = 10_000

    /** Margen sobre [MAX_DURACION_MS] al aceptar una nota recibida: el grabador se pasa unos milisegundos. */
    const val MARGEN_DURACION_MS = 1_000

    /** Tamaño máximo del contenido cifrado (base64url) de un evento: más se rechaza al enviar y al recibir (60 KiB). */
    const val MAX_CONTENIDO_BYTES = 60 * 1024

    /** Tamaño máximo del audio AAC de una nota: con la cabecera firmada cabe siempre en [MAX_CONTENIDO_BYTES]. */
    const val MAX_AUDIO_BYTES = 44_000

    /** Tamaño máximo de la cabecera JSON (sesión, duración y miembro firmado; el real ronda los 600 bytes). */
    const val MAX_CABECERA_BYTES = 1_500
}

/**
 * Una nota de voz de la radio del grupo ya descifrada: de quién es ([miembro], firmado con su clave: seudónimo y color
 * vienen de ahí), en qué salida en vivo se grabó ([sesionId], 16 hex), cuánto dura y el audio (AAC-LC mono 16 kHz en
 * MPEG-4, tal cual sale del grabador).
 */
class NotaRadio(
    val sesionId: String,
    val miembro: MiembroFirmado,
    val duracionMs: Int,
    audio: ByteArray,
) {
    private val bytes = audio.copyOf()

    init {
        require(ID_SESION.matches(sesionId)) { "El id de sesión son 16 hex en minúsculas: $sesionId" }
        require(duracionMs in 1..(LimitesRadio.MAX_DURACION_MS + LimitesRadio.MARGEN_DURACION_MS)) {
            "Duración fuera de rango: $duracionMs ms"
        }
        require(bytes.isNotEmpty()) { "Nota sin audio" }
        require(bytes.size <= LimitesRadio.MAX_AUDIO_BYTES) { "Audio demasiado grande: ${bytes.size} bytes" }
    }

    /** Copia del audio. */
    val audio: ByteArray get() = bytes.copyOf()

    val tamanoAudio: Int get() = bytes.size

    override fun equals(other: Any?): Boolean =
        other is NotaRadio &&
            other.sesionId == sesionId &&
            other.miembro == miembro &&
            other.duracionMs == duracionMs &&
            other.bytes.contentEquals(bytes)

    override fun hashCode(): Int = listOf(sesionId, miembro, duracionMs, bytes.contentHashCode()).hashCode()

    override fun toString(): String = "NotaRadio($sesionId, ${miembro.identidad.seudonimo}, $duracionMs ms)"

    private companion object {
        val ID_SESION = Regex("[0-9a-f]{16}")
    }
}
