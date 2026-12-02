package app.trombito.rallycopilot.data.alertas

import app.trombito.rallycopilot.data.region.SeguimientoRegiones
import app.trombito.rallycopilot.data.vias.CargadorVias
import app.trombito.rallycopilot.data.vias.DatosVias
import app.trombito.rallycopilot.data.vias.FuenteVias
import app.trombito.rallycopilot.di.DispatcherDefault
import app.trombito.rallycopilot.domain.alertas.ProveedorRadaresMapa
import app.trombito.rallycopilot.domain.alertas.RadaresEnMapa
import app.trombito.rallycopilot.domain.alertas.TramoEnMapa
import app.trombito.rallycopilot.motor.alertas.Radar
import app.trombito.rallycopilot.motor.alertas.TipoRadar
import app.trombito.rallycopilot.motor.alertas.TrazadoTramoRadar
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Radares de los datos más los trazados de sus tramos para el mapa. Cada tramo (entrada y salida con el mismo
 * `tramo_id`) se traza sobre las vías con [TrazadoTramoRadar] si hay datos de vías, y si no (o no encaja) en recta.
 * Los tramos del otro sentido (mismos extremos intercambiados) se dibujan una sola vez. Se calcula una vez y se
 * comparte mientras no cambien los radares ni las vías.
 *
 * Con una sola región se usan todas las vías, como siempre. Con varias, solo las de la zona: el corredor de la ruta
 * guiada ([ruta]) o, en libre, los alrededores de la última posición ([posicion]); sin ninguna de las dos, los tramos
 * salen en recta.
 */
@Singleton
class RadaresParaMapa internal constructor(
    private val radares: FuenteRadares,
    private val vias: FuenteVias,
    private val dispatcher: CoroutineDispatcher,
    private val ruta: () -> List<PuntoGeo>?,
    private val posicion: () -> PuntoGeo?,
) : ProveedorRadaresMapa {
    @Inject
    constructor(
        radares: FuenteRadares,
        vias: FuenteVias,
        @DispatcherDefault dispatcher: CoroutineDispatcher,
        seguimiento: SeguimientoRegiones,
    ) : this(radares, vias, dispatcher, seguimiento::rutaActual, seguimiento::ultimaPosicion)

    private val mutex = Mutex()
    private var base: Triple<List<Radar>, DatosVias?, RadaresEnMapa>? = null

    override suspend fun radaresEnMapa(): RadaresEnMapa {
        val lista = radares.radares()
        val datos = viasDeLaZona()
        return mutex.withLock {
            base?.takeIf { it.first === lista && it.second === datos }?.third
                ?: withContext(dispatcher) { RadaresEnMapa(lista, tramosDe(lista, datos)) }.also {
                    base = Triple(lista, datos, it)
                }
        }
    }

    /** Todas las vías con una región; con varias, las de la ruta o la posición (null si no hay ninguna). */
    private suspend fun viasDeLaZona(): DatosVias? {
        if (!vias.variasRegiones()) return vias.datos()
        val enRuta = ruta()
        val enPosicion = posicion()
        return when {
            enRuta != null -> vias.datosRuta(enRuta, MARGEN_RUTA_M)
            enPosicion != null -> vias.datosCerca(enPosicion, CargadorVias.RADIO_SEGUIR_M)
            else -> null
        }
    }

    private fun tramosDe(
        lista: List<Radar>,
        datos: DatosVias?,
    ): List<TramoEnMapa> {
        val fines = lista.filter { it.tipo == TipoRadar.TRAMO_FIN }.associateBy { it.tramoId }
        val vistos = HashSet<Set<String>>()
        return lista
            .filter { it.tipo == TipoRadar.TRAMO_INICIO }
            .mapNotNull { inicio ->
                val id = inicio.tramoId
                val fin = id?.let { fines[it] }
                val extremos = setOf(clave(inicio.punto), clave(fin?.punto))
                if (id == null || fin == null || !vistos.add(extremos)) {
                    null
                } else {
                    val trazado =
                        datos?.let { TrazadoTramoRadar.de(inicio.punto, fin.punto, it.indice, it.grafo) }
                            ?: listOf(inicio.punto, fin.punto)
                    TramoEnMapa(id, inicio.limiteKmh ?: fin.limiteKmh, trazado)
                }
            }
    }

    private fun clave(punto: PuntoGeo?): String =
        punto?.let { "%.5f,%.5f".format(java.util.Locale.ROOT, it.lat, it.lon) } ?: "-"

    private companion object {
        /** Margen alrededor de la ruta guiada con el que se piden las vías para trazar los tramos. */
        const val MARGEN_RUTA_M = 500.0
    }
}
