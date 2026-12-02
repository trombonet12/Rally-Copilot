package app.trombito.rallycopilot.domain.comunidad

import kotlinx.coroutines.flow.StateFlow

/** Lo que ve la interfaz de la sincronización por Wi-Fi local. */
sealed interface EstadoSincroWifi {
    /** Apagada: no se anuncia ni se busca nada. */
    data object Inactivo : EstadoSincroWifi

    /** Anunciándose y buscando compañeros del grupo en la red. */
    data object Buscando : EstadoSincroWifi

    /** Sincronizado con [pares] compañeros desde que se activó; [nuevos] mensajes (pasadas, miembros) recibidos. */
    data class Sincronizado(
        val pares: Int,
        val nuevos: Int,
    ) : EstadoSincroWifi

    /** No se pudo (sin Wi-Fi, sin grupos, un compañero que corta…); [mensaje] está en español. */
    data class Error(
        val mensaje: String,
    ) : EstadoSincroWifi
}

/**
 * Sincronización automática de los grupos con los móviles cercanos por Wi-Fi local (misma red o punto de acceso de
 * uno de ellos), sin internet. **Solo en primer plano**: la pantalla de un grupo llama a [activar] al entrar en
 * pantalla y a [desactivar] al salir (o lo gobierna un interruptor); nunca debe quedar activa en segundo plano.
 */
interface SincroWifi {
    val estado: StateFlow<EstadoSincroWifi>

    /** Empieza a anunciarse y buscar. Si ya estaba activa, no hace nada. */
    fun activar()

    /** Para todo y cierra las conexiones. */
    fun desactivar()
}
