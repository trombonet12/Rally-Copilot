package app.trombito.rallycopilot.domain.region

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.region.CapaRegion
import app.trombito.rallycopilot.motor.region.CapasRegion
import app.trombito.rallycopilot.motor.region.NivelSatelite
import app.trombito.rallycopilot.motor.region.Region
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Progreso 0..1 de cada capa de la descarga de una comunidad; null si esa capa no se está descargando (datos y relieve
 * van en la descarga de los packs; el satélite es otra descarga aparte).
 */
data class ProgresoCapas(
    val datos: Float? = null,
    val relieve: Float? = null,
    val satelite: Float? = null,
    /** El satélite está en cola esperando red (WiFi, si «Solo con WiFi» está activado). */
    val sateliteEsperando: Boolean = false,
) {
    val alguna: Boolean get() = datos != null || relieve != null || satelite != null
}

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
    /** El relieve (opcional) está instalado. */
    val relieveInstalado: Boolean = false,
    /** Hasta qué nivel está completo el satélite bajado de esta comunidad. */
    val sateliteInstalado: NivelSatelite = NivelSatelite.NINGUNO,
    /**
     * Bytes estimados que faltan por bajar para llegar a [NivelSatelite.GENERAL] y [NivelSatelite.DETALLADO]
     * (descontado lo ya instalado); vacío si la comunidad no está disponible.
     */
    val bytesSatelite: Map<NivelSatelite, Long> = emptyMap(),
    /** Lo que ocupa el satélite ya instalado. */
    val bytesSateliteInstalado: Long = 0L,
    /** Progreso de la descarga por capa. */
    val capas: ProgresoCapas = ProgresoCapas(),
) {
    val descargando: Boolean get() = progreso != null

    /** Se baja algo de esta comunidad (datos, relieve o satélite). */
    val descargandoAlgo: Boolean get() = descargando || capas.alguna

    /** Lo que costaría subir el satélite a [nivel]: lo que falta estimado, o 0 si no se sabe o ya está. */
    fun bytesParaSatelite(nivel: NivelSatelite): Long = bytesSatelite[nivel] ?: 0L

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
    /** Lo que cabe aún para bajar satélite: el límite de Mapas offline menos lo que ya ocupa y lo libre en el móvil. */
    val espacioSatelite: Long = Long.MAX_VALUE,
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

    /**
     * Descarga la región [id] con las [capas] elegidas (mapas y vías van siempre): el relieve si se pide y el satélite
     * hasta el nivel pedido. Lo que ya está instalado no se repite. El usuario ya vio el tamaño de cada capa antes de
     * pedirlo, así que baja con cualquier red.
     */
    fun descargarCapas(
        id: String,
        capas: CapasRegion,
    ) = descargar(id)

    /** Quita una capa ya instalada de la región [id] ([CapaRegion.DATOS] la borra entera) y libera su espacio. */
    fun quitarCapa(
        id: String,
        capa: CapaRegion,
    ) {
        if (capa == CapaRegion.DATOS) borrar(id)
    }

    /** Para lo que se esté bajando de la región [id] (lo bajado se conserva y volver a pedirlo reanuda). */
    fun cancelarDescarga(id: String) = Unit

    /** Baja de nuevo el índice de regiones en segundo plano (el resultado llega por [estado]). */
    fun refrescarIndice() = Unit

    /** Sin regiones: tests y entornos sin `regiones.json`. */
    object Ninguno : GestorRegiones {
        override val estado: StateFlow<EstadoRegiones> = MutableStateFlow(EstadoRegiones())

        override fun descargar(id: String) = Unit

        override fun borrar(id: String) = Unit
    }
}
