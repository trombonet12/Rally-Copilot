package app.trombito.rallycopilot.data.region

import app.trombito.rallycopilot.di.ApplicationScope
import app.trombito.rallycopilot.domain.region.EstadoRegion
import app.trombito.rallycopilot.domain.region.GestorRegiones
import app.trombito.rallycopilot.domain.region.ProgresoCapas
import app.trombito.rallycopilot.motor.region.CapaRegion
import app.trombito.rallycopilot.motor.region.CapasRegion
import app.trombito.rallycopilot.motor.region.EstimacionSatelite
import app.trombito.rallycopilot.motor.region.IndiceRegiones
import app.trombito.rallycopilot.motor.region.NivelSatelite
import app.trombito.rallycopilot.motor.region.Region
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import app.trombito.rallycopilot.data.region.GestorRegiones as GestorDeDatos
import app.trombito.rallycopilot.domain.region.EstadoRegiones as EstadoParaPantalla

/**
 * Lo que la pantalla de Mapas offline ve del gestor de regiones: [GestorRegiones] (interfaz de `domain`) sobre el
 * [GestorDeDatos] de `data`. Cada región del índice `regiones.json` sale con su recuadro y su contorno, sus tamaños
 * (obligatorio y relieve opcional), si está instalada o es actualizable y el progreso 0..1 si es la que se descarga.
 *
 * [descargar] instala la región, o la actualiza si ya estaba instalada (también si son los datos de Mallorca de antes);
 * [borrar] la quita. [descargarCapas] baja solo las capas elegidas (relieve y nivel de satélite) y [quitarCapa] las
 * quita después, cada una por su lado. Las órdenes van en segundo plano: el resultado llega por [estado].
 *
 * El satélite no sale de `regiones.json`: se baja del IGN por recuadro ([SateliteRegiones]) y su tamaño es una
 * estimación con la matemática de teselas ([EstimacionSatelite]).
 */
@Singleton
@Suppress("LongParameterList") // una orden por cada acción del gestor, inyectadas para probarlas
class AdaptadorGestorRegiones internal constructor(
    estadoDatos: StateFlow<EstadoRegiones>,
    private val indice: () -> IndiceRegiones?,
    private val alcance: CoroutineScope,
    private val instalar: (String) -> Unit,
    private val actualizar: (String) -> Unit,
    private val quitar: suspend (String) -> Unit,
    private val bajarIndice: suspend () -> Unit = {},
    private val estadoSatelite: Flow<EstadoSatelite> = flowOf(EstadoSatelite()),
    /** Región, con relieve o sin él, y si hay que actualizar lo instalado (también los datos de Mallorca de antes). */
    private val instalarCapas: (String, Boolean, Boolean) -> Unit = { id, _, _ -> instalar(id) },
    private val quitarOpcionales: suspend (String) -> Unit = {},
    private val pedirSatelite: suspend (String, NivelSatelite) -> Unit = { _, _ -> },
    private val quitarSatelite: suspend (String) -> Unit = {},
    private val cancelarSatelite: (String) -> Unit = {},
    private val cancelarPacks: () -> Unit = {},
) : GestorRegiones {
    @Inject
    constructor(
        gestor: GestorDeDatos,
        activa: RegionActiva,
        satelite: SateliteRegiones,
        @ApplicationScope alcance: CoroutineScope,
    ) : this(
        gestor.estado,
        activa::indice,
        alcance,
        { gestor.descargar(it) },
        { gestor.actualizar(it) },
        { gestor.borrar(it) },
        { gestor.refrescarIndice() },
        satelite.estado,
        { id, conRelieve, actualizar -> gestor.descargarCapas(id, conRelieve, actualizar) },
        { gestor.quitarOpcionales(it) },
        { id, nivel -> satelite.pedir(id, nivel) },
        { satelite.quitar(it) },
        { satelite.cancelar(it) },
        { gestor.cancelar() },
    )

    override val estado: StateFlow<EstadoParaPantalla> =
        combine(estadoDatos, estadoSatelite) { datos, satelite -> aEstado(datos, indice(), satelite) }
            .stateIn(alcance, SharingStarted.Eagerly, aEstado(estadoDatos.value, indice()))

    override fun descargar(id: String) {
        val region = estado.value.porId(id)
        if (region?.disponible == false) return
        val instalada = region?.instalada == true
        if (instalada) actualizar(id) else instalar(id)
    }

    override fun descargarCapas(
        id: String,
        capas: CapasRegion,
    ) {
        val region = estado.value.porId(id)
        if (region == null || !region.disponible) return
        val faltaRelieve = capas.relieve && !region.relieveInstalado
        if (!region.instalada || region.actualizable || faltaRelieve) {
            instalarCapas(id, capas.relieve, region.instalada && region.actualizable)
        }
        val nivel = capas.satelite
        val zoom = nivel.zoomMaximo
        val instalado = region.sateliteInstalado.zoomMaximo ?: 0
        if (zoom != null && zoom > instalado) alcance.launch { pedirSatelite(id, nivel) }
    }

    override fun quitarCapa(
        id: String,
        capa: CapaRegion,
    ) {
        when (capa) {
            CapaRegion.DATOS -> borrar(id)
            CapaRegion.RELIEVE -> alcance.launch { quitarOpcionales(id) }
            CapaRegion.SATELITE -> alcance.launch { quitarSatelite(id) }
        }
    }

    override fun cancelarDescarga(id: String) {
        cancelarPacks()
        cancelarSatelite(id)
    }

    override fun borrar(id: String) {
        alcance.launch {
            quitar(id)
            quitarSatelite(id)
        }
    }

    override fun refrescarIndice() {
        alcance.launch { bajarIndice() }
    }

    internal companion object {
        private val ERRORES_DE_INDICE = setOf(ErrorRegiones.SIN_RED, ErrorRegiones.SIN_INDICE)

        /** La fracción de tierra de cada comunidad (rejilla sobre su contorno) no cambia: se calcula una sola vez. */
        private val fracciones = ConcurrentHashMap<Triple<String, Any, Int>, Double>()

        private fun fraccionTierra(region: Region): Double =
            fracciones.getOrPut(Triple(region.id, region.bbox, region.anillos.hashCode())) {
                EstimacionSatelite.fraccionTierra(region)
            }

        /** Bytes que faltan para [NivelSatelite.GENERAL] y [NivelSatelite.DETALLADO] teniendo ya [instalado]. */
        private fun bytesSatelite(
            region: Region,
            instalado: NivelSatelite,
        ): Map<NivelSatelite, Long> {
            val fraccion = fraccionTierra(region)
            return listOf(NivelSatelite.GENERAL, NivelSatelite.DETALLADO).associateWith {
                EstimacionSatelite.bytes(EstimacionSatelite.teselas(region, it, instalado, fraccion))
            }
        }

        private fun progresoCapas(
            descarga: DescargaRegion?,
            satelite: EstadoSateliteRegion?,
        ): ProgresoCapas {
            fun fraccion(capa: CapaRegion) =
                descarga?.capas?.firstOrNull { it.capa == capa }?.let {
                    it.hechos.toFloat() / it.totales.coerceAtLeast(1L)
                }
            val enCurso = satelite?.progreso
            return ProgresoCapas(
                datos = fraccion(CapaRegion.DATOS),
                relieve = fraccion(CapaRegion.RELIEVE),
                satelite = enCurso?.let { it.hechas.toFloat() / it.totales.coerceAtLeast(1) },
                sateliteEsperando = enCurso?.esperando == true,
            )
        }

        /**
         * El estado de `data` visto como lo pide la pantalla; las regiones que el índice no describe no salen.
         * [satelite] es el satélite bajado bajo demanda de cada comunidad y el espacio que queda para más.
         */
        fun aEstado(
            datos: EstadoRegiones,
            indice: IndiceRegiones?,
            satelite: EstadoSatelite = EstadoSatelite(),
        ): EstadoParaPantalla {
            val regiones =
                datos.disponibles.mapNotNull { disponible ->
                    val region = indice?.region(disponible.id) ?: return@mapNotNull null
                    val descarga = datos.descarga?.takeIf { it.id == disponible.id }
                    val delSatelite = satelite.porRegion[disponible.id]
                    val nivel = delSatelite?.nivel ?: NivelSatelite.NINGUNO
                    EstadoRegion(
                        id = disponible.id,
                        nombre = disponible.nombre,
                        bbox = region.bbox,
                        anillos = region.anillos,
                        bytes = disponible.bytesObligatorios,
                        bytesRelieve = disponible.bytesOpcionales,
                        instalada = disponible.instalacion != null,
                        actualizable = disponible.instalacion?.actualizable == true,
                        progreso = descarga?.let { it.hechos.toFloat() / it.totales.coerceAtLeast(1L) },
                        disponible = disponible.disponible,
                        relieveInstalado = disponible.instalacion?.relieveInstalado == true,
                        sateliteInstalado = nivel,
                        bytesSatelite = if (disponible.disponible) bytesSatelite(region, nivel) else emptyMap(),
                        bytesSateliteInstalado = delSatelite?.bytes ?: 0L,
                        capas = progresoCapas(descarga, delSatelite),
                    )
                }
            return EstadoParaPantalla(
                regiones = regiones,
                buscando = datos.buscandoIndice,
                errorIndice = !datos.hayIndice && datos.error in ERRORES_DE_INDICE,
                espacioSatelite = satelite.espacioDisponible,
            )
        }
    }
}
