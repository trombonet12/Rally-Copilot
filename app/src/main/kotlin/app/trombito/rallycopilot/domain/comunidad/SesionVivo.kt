package app.trombito.rallycopilot.domain.comunidad

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlinx.coroutines.flow.StateFlow

/**
 * Sesión en vivo de un grupo (H40–H41, DECISIONES § v2.0): de 2 a 4 coches que se ven en el mapa mientras conducen.
 * Viaja por relays públicos de Nostr (eventos efímeros cifrados con la clave del grupo, cada 2–3 s); nada se guarda
 * fuera de los móviles. Se empieza desde la pantalla del grupo con «Salir juntos»: quien convoca es el líder si hay
 * ruta. Solo comparte posición entre «Salir juntos»/«Unirse» y «Terminar» (o al acabar la conducción).
 */

/** Convocatoria recibida de alguien del grupo que ha pulsado «Salir juntos» (se ofrece unirse con un toque). */
data class Convocatoria(
    val sesionId: String,
    val grupoId: String,
    val lider: Miembro,
    val conRuta: Boolean,
    val recibidaEnMs: Long,
)

/** Otro coche de la sesión tal como lo vemos ahora. */
data class CocheVivo(
    val miembro: Miembro,
    val posicion: PuntoGeo,
    val rumboGrados: Float,
    val kmh: Float,
    /** Antigüedad del último dato recibido. */
    val edadMs: Long,
    /** true si la posición es estimada sobre la carretera (sin datos recientes): se pinta atenuada. */
    val estimada: Boolean,
    /** true si lleva más de ~60 s sin datos: se queda fija con «hace N s». */
    val congelada: Boolean,
    /** Puesto en la fila (1 = líder) si la sesión va con ruta; null en libre. */
    val orden: Int?,
    /** Tiempo hasta el coche de delante en la fila (null si es el primero o no hay ruta). */
    val intervaloMs: Long?,
)

sealed interface EstadoSesion {
    data object Inactiva : EstadoSesion

    data class Activa(
        val sesionId: String,
        val grupo: Grupo,
        val lider: Miembro,
        val yo: Miembro,
        val coches: List<CocheVivo>,
        /** Ruta del líder (polyline 1e6) si la sesión va con ruta. */
        val rutaPolyline: String?,
        /** Avisos de la fila: «líder parado», «reagrupar»… (null si no hay). */
        val aviso: AvisoSesion?,
        /** Sin conexión con ningún relay ahora mismo. */
        val sinConexion: Boolean,
    ) : EstadoSesion
}

enum class AvisoSesion { LIDER_PARADO, REAGRUPAR, ALGUIEN_SIN_SENAL }

interface SesionVivo {
    val estado: StateFlow<EstadoSesion>

    /** Convocatorias pendientes de mis grupos (solo mientras la app está abierta). */
    val convocatorias: StateFlow<List<Convocatoria>>

    /** «Salir juntos» desde un grupo; con [rutaPolyline] (la ruta guiada actual) el que convoca es el líder. */
    suspend fun convocar(
        grupoId: String,
        rutaPolyline: String?,
    )

    suspend fun unirse(convocatoria: Convocatoria)

    /** Cambia el orden de la fila (solo parado; la UI lo comprueba). */
    suspend fun reordenar(autoresEnOrden: List<String>)

    suspend fun terminar()
}
