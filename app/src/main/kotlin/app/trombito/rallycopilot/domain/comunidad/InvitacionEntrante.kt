package app.trombito.rallycopilot.domain.comunidad

import app.trombito.rallycopilot.motor.comunidad.Invitacion
import kotlinx.coroutines.flow.StateFlow

/** Tipo MIME propio para compartir un `.rcgrupo` (el contenido es JSON): no se confunde con un GPX. */
const val MIME_GRUPO = "application/vnd.rallycopilot.grupo+json"

/**
 * Lo que llega a la app desde fuera para los grupos: la invitación pendiente y el aviso (resultado de importar un
 * `.rcgrupo` o un error). La interfaz los consume y avisa con `consumir…` al atenderlos. La invitación lleva la clave
 * del grupo: nunca se registra.
 */
interface InvitacionesEntrantes {
    /** La última invitación recibida y aún sin atender. */
    val invitacion: StateFlow<Invitacion?>

    /** Aviso pendiente para el usuario. */
    val avisos: StateFlow<String?>

    fun consumirInvitacion()

    fun consumirAviso()
}
