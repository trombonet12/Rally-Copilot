package app.trombito.rallycopilot.domain.comunidad

import kotlinx.coroutines.flow.StateFlow

/**
 * La radio del grupo (H47, DECISIONES § v2.0): notas de voz cortas dentro de una salida en vivo. Se graba mientras se
 * mantiene pulsado el botón del mapa (o con «Copiloto, radio», que graba hasta 10 s o hasta que uno se calla) y se
 * envía al soltar; las notas de los demás suenan solas en cuanto calla el copiloto, sin pisarlo nunca: la voz del
 * copiloto siempre tiene prioridad (si empieza a hablar con una nota sonando, la nota se corta y se repite después).
 * Solo existe con una salida activa; sin ella no se graba, no se envía y no se escucha nada.
 */

/** Por qué no se pudo grabar o enviar una nota. */
enum class FalloRadio {
    /** No hay una salida en vivo activa. */
    SIN_SESION,

    /** No se pudo abrir el micrófono (sin permiso o en uso por otra app). */
    SIN_MICROFONO,

    /** No se grabó nada (se soltó al instante, o con la orden de voz no se dijo nada). */
    SIN_AUDIO,

    /** Ningún relay aceptó la nota. */
    SIN_CONEXION,
}

/** Quién habla ahora por la radio: su [miembro] (seudónimo y color) y desde cuándo, para el aviso breve del mapa. */
data class HablaPorRadio(
    val miembro: Miembro,
    val desdeMs: Long,
)

/** Lo que la interfaz necesita de la radio. */
data class EstadoRadio(
    /** Hay una salida en vivo activa: el botón solo se ofrece entonces. */
    val disponible: Boolean = false,
    /** El micrófono está grabando una nota mía. */
    val grabando: Boolean = false,
    /** Se está enviando mi última nota. */
    val enviando: Boolean = false,
    /** La nota que suena ahora (null si ninguna). */
    val hablando: HablaPorRadio? = null,
    /** Notas recibidas que esperan a que calle el copiloto. */
    val pendientes: Int = 0,
    /** El último fallo al grabar o enviar (se borra al volver a intentarlo). */
    val fallo: FalloRadio? = null,
)

interface RadioGrupo {
    val estado: StateFlow<EstadoRadio>

    /** Empieza a vigilar la salida en vivo: con una activa, conecta con los relays y recibe. Idempotente. */
    fun arrancar()

    /** Botón pulsado: empieza a grabar (el copiloto deja el micrófono). Sin salida activa, falla con [FalloRadio]. */
    fun empezarAGrabar()

    /** Botón soltado: acaba la grabación y envía la nota. */
    fun terminarDeGrabar()

    /** «Copiloto, radio»: graba hasta 10 s o hasta silencio y envía; vuelve con la nota enviada o descartada. */
    suspend fun grabarPorVoz(): Boolean

    /** Descarta la grabación en curso sin enviarla. */
    fun cancelarGrabacion()
}
