package app.trombito.rallycopilot.domain.region

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.region.Region
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Una comunidad autónoma tal como la ve la pantalla de Mapas offline: lo que dice `regiones.json` ([id], [nombre],
 * [bbox], [anillos]) y su estado de descarga en este móvil.
 *
 * [bytes] son los datos obligatorios de la región y [bytesRelieve] el relieve opcional (0 = no publica). [progreso] es
 * la fracción 0..1 de la descarga en curso, o null si no se está descargando.
 */
data class EstadoRegion(
    val id: String,
    val nombre: String,
    val bbox: Rectangulo,
    val anillos: List<List<PuntoGeo>> = emptyList(),
    val bytes: Long = 0L,
    val bytesRelieve: Long = 0L,
    val instalada: Boolean = false,
    val actualizable: Boolean = false,
    val progreso: Float? = null,
    /** false si la comunidad está en el índice pero aún no tiene datos publicados («Pronto»). */
    val disponible: Boolean = true,
) {
    val descargando: Boolean get() = progreso != null

    /** La región del motor (recuadro y contorno), para saber si un punto cae dentro. */
    fun region(): Region = Region(id = id, nombre = nombre, bbox = bbox, anillos = anillos)
}

/**
 * Todas las regiones que publica la release de datos; vacío mientras no hay `regiones.json`.
 *
 * [buscando] es true mientras se baja el índice y [errorIndice] si no se pudo bajar (sin red o no válido): la pantalla
 * enseña «Buscando regiones…» o el error con «Reintentar» en vez de dejar la sección vacía.
 */
data class EstadoRegiones(
    val regiones: List<EstadoRegion> = emptyList(),
    val buscando: Boolean = false,
    val errorIndice: Boolean = false,
) {
    fun porId(id: String): EstadoRegion? = regiones.firstOrNull { it.id == id }
}

/**
 * Descarga y borrado de los packs por comunidad autónoma. La implementa `data/region`; la UI solo observa [estado] y
 * pide [descargar] o [borrar] (fire-and-forget: el estado cambia por el flujo).
 */
interface GestorRegiones {
    val estado: StateFlow<EstadoRegiones>

    /** Descarga (o actualiza, si ya estaba instalada) la región [id]. */
    fun descargar(id: String)

    /** Borra la región [id] y libera su espacio. */
    fun borrar(id: String)

    /** Baja de nuevo el índice de regiones en segundo plano (el resultado llega por [estado]). */
    fun refrescarIndice() = Unit

    /** Sin regiones: tests y entornos sin `regiones.json`. */
    object Ninguno : GestorRegiones {
        override val estado: StateFlow<EstadoRegiones> = MutableStateFlow(EstadoRegiones())

        override fun descargar(id: String) = Unit

        override fun borrar(id: String) = Unit
    }
}
