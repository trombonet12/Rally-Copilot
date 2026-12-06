package app.trombito.rallycopilot.domain.comunidad

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// Sesión en vivo de un grupo (H40–H41, DECISIONES § v2.0): de 2 a 4 coches que se ven en el mapa mientras conducen.
// Viaja por relays públicos de Nostr (eventos efímeros cifrados con la clave del grupo, cada 2–3 s); nada se guarda
// fuera de los móviles. Se empieza desde la pantalla del grupo con «Salir juntos»: quien convoca es el líder si hay
// ruta. Solo comparte posición entre «Salir juntos»/«Unirse» y «Terminar» (o al acabar la conducción).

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
        /** Quien convocó la salida (no cambia). El líder de ahora es [liderActual]. */
        val lider: Miembro,
        val yo: Miembro,
        val coches: List<CocheVivo>,
        /** Ruta del líder (polyline 1e6) si la sesión va con ruta. */
        val rutaPolyline: String?,
        /** Avisos de la fila: «líder parado», «reagrupar»… (null si no hay). */
        val aviso: AvisoSesion?,
        /** Sin conexión con ningún relay ahora mismo. */
        val sinConexion: Boolean,
        /** Quien lidera ahora: el que convocó hasta que cede (o lo toma otro si pierde señal > 2 min). */
        val liderActual: Miembro = lider,
    ) : EstadoSesion {
        /** Yo llevo el liderazgo: no sigo a nadie y puedo cederlo. */
        val soyLider: Boolean get() = liderActual.autor == yo.autor
    }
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

    /**
     * Cedo el liderazgo a [autor] (otro coche de la sesión). Solo vale si soy el líder; la UI lo ofrece solo parado.
     * Sin efecto en otro caso.
     */
    suspend fun ceder(autor: String) = Unit

    /**
     * Posición del coche del líder mientras soy seguidor (la de ahora o estimada sobre la carretera); null si lidero
     * yo, no hay sesión o aún no he recibido nada de él. La navegación de un seguidor es una ruta guiada recalculada
     * hacia aquí (cada ~30 s o al alejarse el líder > 300 m), así que la UI la usa para pintar el objetivo.
     */
    val objetivoSeguimiento: StateFlow<PuntoGeo?> get() = SIN_OBJETIVO

    /** Ruta (polyline 1e6) que lleva el líder, para dibujarla al seguidor; null si lidero yo o no hay ruta. */
    val rutaLider: StateFlow<String?> get() = SIN_RUTA_LIDER

    suspend fun terminar()
}

private val SIN_OBJETIVO: StateFlow<PuntoGeo?> = MutableStateFlow(null)
private val SIN_RUTA_LIDER: StateFlow<String?> = MutableStateFlow(null)
