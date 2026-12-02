package app.trombito.rallycopilot.data.vias

import android.util.Log
import app.trombito.rallycopilot.data.datosmapa.EsperaDatosSembrados
import app.trombito.rallycopilot.data.region.RegionActiva
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.vias.GrafoVias
import app.trombito.rallycopilot.motor.vias.IndiceVias
import app.trombito.rallycopilot.motor.vias.LectorVias
import app.trombito.rallycopilot.motor.vias.Via
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.zip.GZIPInputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.cos
import kotlin.math.floor

/**
 * Vías de `vias-<región>.tsv.gz` ya leídas, con su [indice] espacial y su [grafo] de nodos (se construye al crear los
 * datos, en el hilo de carga). Inmutable y compartido por quien lo pida.
 */
class DatosVias(
    val vias: List<Via>,
    val indice: IndiceVias,
    val grafo: GrafoVias = GrafoVias(vias),
)

/** Da las [DatosVias] de los datos instalados, o null si no hay vías (ausentes o ilegibles). */
interface FuenteVias {
    /** Todas las vías de la región activa en memoria (la carga de siempre). */
    suspend fun datos(): DatosVias?

    /**
     * Las vías ya cargadas, sin tocar el disco ni cambiar de hilo (null si aún no se cargaron o no hay). Para el uso
     * por fijación; [datos] revalida el archivo y se llama al empezar una conducción (REN-16).
     */
    fun enMemoria(): DatosVias? = null

    /**
     * Solo las vías a menos de [radioM] metros de [centro] (por lotes, con caché); sirve para una región grande sin
     * cargarla entera. Por defecto, todas ([datos]).
     */
    suspend fun datosCerca(
        centro: PuntoGeo,
        radioM: Double,
    ): DatosVias? = datos()

    /** Solo las vías a menos de [margenM] metros de la ruta [puntos]. Por defecto, todas ([datos]). */
    suspend fun datosRuta(
        puntos: List<PuntoGeo>,
        margenM: Double,
    ): DatosVias? = datos()
}

/**
 * Única lectura en memoria de `filesDir/mapa/vias-<región>.tsv.gz` (`vias-mallorca.tsv.gz` en las releases
 * anteriores, ver [RegionActiva]), compartida por el seguimiento de la vía actual y la generación de notas. Carga
 * perezosa en [dispatcher] la primera vez que se pide y de nuevo si el archivo cambia (fecha o tamaño), p. ej. tras
 * actualizar los datos. Si falta o es ilegible devuelve null y no se reintenta hasta que el archivo cambie. Antes de
 * mirar el archivo espera a que termine la siembra de los datos del APK.
 *
 * Además de [datos] (todo en RAM, como siempre), [datosCerca] y [datosRuta] cargan solo las vías de los lotes
 * (teselas de [TAMANO_LOTE_GRADOS]) que tocan la zona pedida: una pasada en streaming por el archivo para los lotes que
 * faltan, sin acumular el resto, y una caché LRU de [MAX_LOTES] lotes. Con los lotes que cubren toda la región el
 * resultado es el mismo que [datos] (mismas vías en el mismo orden del archivo).
 */
@Singleton
@Suppress("TooManyFunctions") // dos cargas (todo y por lotes) con sus pasos de lectura, caché y expulsión
class CargadorVias internal constructor(
    private val ubicacion: () -> File,
    private val dispatcher: CoroutineDispatcher,
    private val siembra: EsperaDatosSembrados = EsperaDatosSembrados.Ninguna,
) : FuenteVias {
    internal constructor(
        archivo: File,
        dispatcher: CoroutineDispatcher,
        siembra: EsperaDatosSembrados = EsperaDatosSembrados.Ninguna,
    ) : this({ archivo }, dispatcher, siembra)

    @Inject
    constructor(
        region: RegionActiva,
        @DispatcherIo dispatcher: CoroutineDispatcher,
        siembra: EsperaDatosSembrados,
    ) : this({ region.archivo("vias", "tsv.gz") }, dispatcher, siembra)

    private val archivo: File get() = ubicacion()

    private class Cargado(
        val modificado: Long,
        val tamano: Long,
        val datos: DatosVias?,
    )

    /** Una vía con su posición en el archivo, para recomponer el orden original al juntar lotes. */
    private class ViaOrdenada(
        val orden: Int,
        val via: Via,
    )

    private class Lotes(
        val modificado: Long,
        val tamano: Long,
        val porClave: LinkedHashMap<Long, List<ViaOrdenada>> = LinkedHashMap(0, LOAD_FACTOR, true),
        var ultimoConjunto: Set<Long> = emptySet(),
        var ultimosDatos: DatosVias? = null,
    )

    private val mutex = Mutex()

    @Volatile
    private var cargado: Cargado? = null
    private var lotes: Lotes? = null

    /** Veces que se ha leído el archivo de disco (para comprobar que se comparte la carga). */
    internal var lecturas: Int = 0
        private set

    /** Pasadas en streaming para cargar lotes (para comprobar que la caché evita releer). */
    internal var lecturasDeLotes: Int = 0
        private set

    override suspend fun datos(): DatosVias? {
        siembra.esperar()
        return leerDatos()
    }

    override fun enMemoria(): DatosVias? = cargado?.datos

    override suspend fun datosCerca(
        centro: PuntoGeo,
        radioM: Double,
    ): DatosVias? = datosDe(listOf(centro), radioM)

    override suspend fun datosRuta(
        puntos: List<PuntoGeo>,
        margenM: Double,
    ): DatosVias? = datosDe(puntos, margenM)

    private suspend fun datosDe(
        puntos: List<PuntoGeo>,
        radioM: Double,
    ): DatosVias? {
        siembra.esperar()
        val claves = ClaveLote.cubriendo(puntos, radioM)
        return mutex.withLock { withContext(dispatcher) { leerLotes(claves) } }
    }

    private suspend fun leerDatos(): DatosVias? =
        mutex.withLock {
            withContext(dispatcher) {
                val archivo = archivo
                if (!archivo.isFile) {
                    cargado = null
                    return@withContext null
                }
                val modificado = archivo.lastModified()
                val tamano = archivo.length()
                val actual = cargado
                if (actual != null && actual.modificado == modificado && actual.tamano == tamano) {
                    actual.datos
                } else {
                    val datos = cargar(archivo)
                    cargado = Cargado(modificado, tamano, datos)
                    datos
                }
            }
        }

    private fun cargar(archivo: File): DatosVias? {
        lecturas++
        return try {
            val lectura =
                GZIPInputStream(archivo.inputStream().buffered()).bufferedReader(Charsets.UTF_8).use {
                    LectorVias.leer(it.lineSequence())
                }
            Log.i(ETIQUETA, "Vías cargadas: ${lectura.vias.size} (descartadas: ${lectura.descartadas})")
            DatosVias(lectura.vias, IndiceVias(lectura.vias))
        } catch (e: IOException) {
            Log.w(ETIQUETA, "Archivo de vías ilegible: ${e.javaClass.simpleName}")
            null
        } catch (e: IllegalArgumentException) {
            Log.w(ETIQUETA, "Archivo de vías no válido: ${e.message}")
            null
        }
    }

    /** Llamar con el cerrojo tomado y en el hilo de [dispatcher]. */
    private fun leerLotes(claves: Set<Long>): DatosVias? {
        val archivo = archivo
        val actuales = lotesVigentes(archivo) ?: return null
        val faltan = claves.filter { it !in actuales.porClave }.toSet()
        val listos = faltan.isEmpty() || cargarLotes(archivo, faltan, actuales)
        return if (listos) datosDeLotes(actuales, claves) else null
    }

    /** Los lotes en caché si el archivo es el mismo; unos nuevos (vacíos) si cambió; null si no hay archivo. */
    private fun lotesVigentes(archivo: File): Lotes? {
        if (!archivo.isFile) {
            lotes = null
            return null
        }
        val modificado = archivo.lastModified()
        val tamano = archivo.length()
        return (lotes?.takeIf { it.modificado == modificado && it.tamano == tamano } ?: Lotes(modificado, tamano))
            .also { lotes = it }
    }

    private fun datosDeLotes(
        actuales: Lotes,
        claves: Set<Long>,
    ): DatosVias {
        claves.forEach { actuales.porClave[it] } // marca el uso para el LRU
        val previos = actuales.ultimosDatos
        if (previos != null && actuales.ultimoConjunto == claves) return previos
        val datos = juntar(claves.flatMap { actuales.porClave.getValue(it) })
        actuales.ultimoConjunto = claves
        actuales.ultimosDatos = datos
        expulsarSobrantes(actuales, claves)
        return datos
    }

    /** Una pasada por el archivo que guarda cada vía en los lotes de [faltan] que su recuadro toca. */
    private fun cargarLotes(
        archivo: File,
        faltan: Set<Long>,
        destino: Lotes,
    ): Boolean {
        lecturasDeLotes++
        val nuevos = HashMap<Long, MutableList<ViaOrdenada>>()
        faltan.forEach { nuevos[it] = ArrayList() }
        return try {
            GZIPInputStream(archivo.inputStream().buffered()).bufferedReader(Charsets.UTF_8).use { lector ->
                LectorVias.recorrer(lector.lineSequence()) { orden, via ->
                    for (clave in ClaveLote.deVia(via)) nuevos[clave]?.add(ViaOrdenada(orden, via))
                }
            }
            nuevos.forEach { (clave, vias) -> destino.porClave[clave] = vias }
            Log.i(ETIQUETA, "Lotes de vías cargados: ${faltan.size} (en caché: ${destino.porClave.size})")
            true
        } catch (e: IOException) {
            Log.w(ETIQUETA, "Archivo de vías ilegible: ${e.javaClass.simpleName}")
            false
        } catch (e: IllegalArgumentException) {
            Log.w(ETIQUETA, "Archivo de vías no válido: ${e.message}")
            false
        }
    }

    /** Las vías de [entradas] sin repetir (una vía larga está en varios lotes), en el orden del archivo. */
    private fun juntar(entradas: List<ViaOrdenada>): DatosVias {
        val vias = entradas.distinctBy { it.orden }.sortedBy { it.orden }.map { it.via }
        return DatosVias(vias, IndiceVias(vias))
    }

    private fun expulsarSobrantes(
        actuales: Lotes,
        enUso: Set<Long>,
    ) {
        val iterador = actuales.porClave.entries.iterator()
        while (actuales.porClave.size > MAX_LOTES && iterador.hasNext()) {
            if (iterador.next().key !in enUso) iterador.remove()
        }
    }

    /** Lotes: teselas de [TAMANO_LOTE_GRADOS] grados (≈ 11 km de alto) identificadas por su fila y columna. */
    internal object ClaveLote {
        private const val BITS = 32
        private const val MASCARA = 0xFFFFFFFFL
        private const val METROS_POR_GRADO = 111_320.0
        private const val LAT_MAX_COS = 85.0

        private fun fila(lat: Double) = floor((lat + 90.0) / TAMANO_LOTE_GRADOS).toLong()

        private fun columna(lon: Double) = floor((lon + 180.0) / TAMANO_LOTE_GRADOS).toLong()

        private fun clave(
            fila: Long,
            columna: Long,
        ) = (fila shl BITS) or (columna and MASCARA)

        /** Los lotes que toca el recuadro de cada punto de [puntos] ensanchado [radioM] metros. */
        fun cubriendo(
            puntos: List<PuntoGeo>,
            radioM: Double,
        ): Set<Long> {
            val claves = LinkedHashSet<Long>()
            for (p in puntos) {
                val dLat = radioM / METROS_POR_GRADO
                val cosLat = cos(Math.toRadians(p.lat.coerceIn(-LAT_MAX_COS, LAT_MAX_COS)))
                val dLon = radioM / (METROS_POR_GRADO * cosLat)
                anadir(claves, p.lat - dLat, p.lon - dLon, p.lat + dLat, p.lon + dLon)
            }
            return claves
        }

        /** Los lotes que toca el recuadro de la vía [via]. */
        fun deVia(via: Via): List<Long> {
            var sur = Double.POSITIVE_INFINITY
            var norte = Double.NEGATIVE_INFINITY
            var oeste = Double.POSITIVE_INFINITY
            var este = Double.NEGATIVE_INFINITY
            for (p in via.puntos) {
                if (p.lat < sur) sur = p.lat
                if (p.lat > norte) norte = p.lat
                if (p.lon < oeste) oeste = p.lon
                if (p.lon > este) este = p.lon
            }
            val claves = ArrayList<Long>()
            for (f in fila(sur)..fila(norte)) for (c in columna(oeste)..columna(este)) claves.add(clave(f, c))
            return claves
        }

        private fun anadir(
            claves: MutableSet<Long>,
            sur: Double,
            oeste: Double,
            norte: Double,
            este: Double,
        ) {
            for (f in fila(sur)..fila(norte)) for (c in columna(oeste)..columna(este)) claves.add(clave(f, c))
        }
    }

    companion object {
        private const val ETIQUETA = "CargadorVias"
        private const val LOAD_FACTOR = 0.75f

        /** Lado de un lote, en grados (≈ 11 km de norte a sur). */
        const val TAMANO_LOTE_GRADOS = 0.1

        /** Lotes que se conservan en caché (≈ una provincia pequeña entera). */
        const val MAX_LOTES = 48
    }
}
