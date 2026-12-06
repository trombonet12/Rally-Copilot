package app.trombito.rallycopilot.data.region

import app.trombito.rallycopilot.di.ApplicationScope
import app.trombito.rallycopilot.domain.region.EstadoRegion
import app.trombito.rallycopilot.domain.region.GestorRegiones
import app.trombito.rallycopilot.motor.region.IndiceRegiones
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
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
 * [borrar] la quita. Las dos órdenes van en segundo plano: el resultado llega por [estado].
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
) : GestorRegiones {
    @Inject
    constructor(
        gestor: GestorDeDatos,
        activa: RegionActiva,
        @ApplicationScope alcance: CoroutineScope,
    ) : this(
        gestor.estado,
        activa::indice,
        alcance,
        { gestor.descargar(it) },
        { gestor.actualizar(it) },
        { gestor.borrar(it) },
        { gestor.refrescarIndice() },
    )

    override val estado: StateFlow<EstadoParaPantalla> =
        estadoDatos
            .map { aEstado(it, indice()) }
            .stateIn(alcance, SharingStarted.Eagerly, aEstado(estadoDatos.value, indice()))

    override fun descargar(id: String) {
        val region = estado.value.porId(id)
        if (region?.disponible == false) return
        val instalada = region?.instalada == true
        if (instalada) actualizar(id) else instalar(id)
    }

    override fun borrar(id: String) {
        alcance.launch { quitar(id) }
    }

    override fun refrescarIndice() {
        alcance.launch { bajarIndice() }
    }

    internal companion object {
        private val ERRORES_DE_INDICE = setOf(ErrorRegiones.SIN_RED, ErrorRegiones.SIN_INDICE)

        /** El estado de `data` visto como lo pide la pantalla; las regiones que el índice no describe no salen. */
        fun aEstado(
            datos: EstadoRegiones,
            indice: IndiceRegiones?,
        ): EstadoParaPantalla {
            val regiones =
                datos.disponibles.mapNotNull { disponible ->
                    val region = indice?.region(disponible.id) ?: return@mapNotNull null
                    val descarga = datos.descarga?.takeIf { it.id == disponible.id }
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
                    )
                }
            return EstadoParaPantalla(
                regiones = regiones,
                buscando = datos.buscandoIndice,
                errorIndice = !datos.hayIndice && datos.error in ERRORES_DE_INDICE,
            )
        }
    }
}
