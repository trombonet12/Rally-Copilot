package app.trombito.rallycopilot.data.vias

import android.util.Log
import app.trombito.rallycopilot.data.datosmapa.EsperaDatosSembrados
import app.trombito.rallycopilot.data.region.RegionActiva
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.motor.alertas.CajaGeo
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
    /** Todas las vías de las regiones instaladas en memoria (la carga de siempre). */
    suspend fun datos(): DatosVias?

    /**
     * Las vías ya cargadas, sin tocar el disco ni cambiar de hilo (null si aún no se cargaron o no hay). Para el uso
     * por fijación; [datos] revalida el archivo y se llama al empezar una conducción (REN-16).
     */
    fun enMemoria(): DatosVias? = null

    /**
     * Las vías ya en memoria que sirven para [punto] (las de siempre con una región; con varias, la zona cargada si
     * [punto] sigue cerca de su centro), sin tocar el disco ni esperar al cerrojo de las cargas; null si no hay. Para
     * lo que es decoración y no debe quedarse parado detrás de una carga larga. Por defecto, [enMemoria].
     */
    fun enMemoriaCerca(punto: PuntoGeo): DatosVias? = enMemoria()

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

    /** True si hay vías de más de una región instalada (entonces conviene [datosCerca] y [datosRuta]). */
    fun variasRegiones(): Boolean = false

    /**
     * Las vías con las que seguir la vía actual en [punto]. Con una sola región, las de siempre ([enMemoria] o
     * [datos]); con varias, solo las de alrededor de [punto] ([datosCerca], reutilizadas mientras no se aleje).
     */
    suspend fun datosParaSeguir(punto: PuntoGeo): DatosVias? = enMemoria() ?: datos()

    /**
     * Las vías con las que trabajar sobre la ruta [puntos]. Con una sola región, todas ([datos], como siempre); con
     * varias, solo las que quedan a menos de [margenM] metros de la ruta ([datosRuta]).
     */
    suspend fun datosParaRuta(
        puntos: List<PuntoGeo>,
        margenM: Double,
    ): DatosVias? = if (variasRegiones()) datosRuta(puntos, margenM) else datos()
}

/** El archivo de vías de una región instalada y su recuadro (null: sin límites, siempre cuenta). */
class ViasDeRegion(
    val archivo: File,
    val caja: CajaGeo?,
) {
    /** True si algún punto de [puntos], ensanchado [radioM] metros, cae en el recuadro de la región. */
    internal fun toca(
        puntos: List<PuntoGeo>,
        radioM: Double,
    ): Boolean {
        val c = caja ?: return true
        val dLat = radioM / METROS_POR_GRADO
        return puntos.any { p ->
            val dLon = radioM / (METROS_POR_GRADO * cos(Math.toRadians(p.lat.coerceIn(-LAT_MAX, LAT_MAX))))
            p.lat in (c.latMin - dLat)..(c.latMax + dLat) && p.lon in (c.lonMin - dLon)..(c.lonMax + dLon)
        }
    }

    private companion object {
        const val METROS_POR_GRADO = 111_320.0
        const val LAT_MAX = 85.0
    }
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
 *
 * Con varias regiones instaladas hay un archivo por región: [datos] los junta todos (en el orden de las regiones) y
 * los lotes solo miran los archivos cuyo recuadro toca la zona pedida.
 */
@Singleton
@Suppress("TooManyFunctions", "LargeClass") // cargas (todo y por lotes) con sus pasos de lectura, caché y expulsión
class CargadorVias internal constructor(
    private val ubicaciones: () -> List<ViasDeRegion>,
    private val dispatcher: CoroutineDispatcher,
    private val siembra: EsperaDatosSembrados,
    /** Milisegundos monótonos; solo lo cambian las pruebas. */
    private val reloj: () -> Long,
    /** Diagnóstico de las cargas (regiones, vías, lotes y esperas): sin coordenadas. */
    private val registro: RegistroDiagnostico = RegistroDiagnostico.Nulo,
) : FuenteVias {
    internal constructor(
        ubicacion: () -> File,
        dispatcher: CoroutineDispatcher,
        siembra: EsperaDatosSembrados = EsperaDatosSembrados.Ninguna,
    ) : this({ listOf(ViasDeRegion(ubicacion(), null)) }, dispatcher, siembra, RELOJ_SISTEMA)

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
        registro: RegistroDiagnostico = RegistroDiagnostico.Nulo,
    ) : this({ viasInstaladas(region) }, dispatcher, siembra, RELOJ_SISTEMA, registro)

    /** Un archivo en un instante: si cambia su fecha o su tamaño, lo cargado de él ya no vale. */
    private data class Firma(
        val ruta: String,
        val modificado: Long,
        val tamano: Long,
    )

    private class Cargado(
        val firma: List<Firma>,
        val datos: DatosVias?,
    )

    /** Una vía con su archivo y su posición en él, para recomponer el orden original al juntar lotes. */
    private class ViaOrdenada(
        val fichero: Int,
        val orden: Int,
        val via: Via,
    )

    private data class ClaveCache(
        val ruta: String,
        val clave: Long,
    )

    private class Consulta(
        val firma: List<Firma>,
        val claves: Set<Long>,
        val datos: DatosVias,
    )

    /** Lo último que se cargó para una posición, para seguir la vía sin repetir la consulta en cada fijación. */
    private class Zona(
        val centro: PuntoGeo,
        val datos: DatosVias,
    )

    private val mutex = Mutex()

    @Volatile
    private var cargado: Cargado? = null
    private val firmasDeLotes = HashMap<String, Firma>()
    private val lotes = LinkedHashMap<ClaveCache, List<ViaOrdenada>>(0, LOAD_FACTOR, true)
    private var ultimaConsulta: Consulta? = null

    @Volatile
    private var zona: Zona? = null

    @Volatile
    private var variasEn = SIN_COMPROBAR

    @Volatile
    private var varias = false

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

    override fun enMemoriaCerca(punto: PuntoGeo): DatosVias? =
        if (variasRegiones()) {
            zona?.takeIf { it.centro.distanciaA(punto) <= RADIO_REUTILIZAR_M }?.datos
        } else {
            enMemoria()
        }

    override fun variasRegiones(): Boolean {
        val ahora = reloj()
        if (variasEn == SIN_COMPROBAR || ahora - variasEn >= PLAZO_COMPROBAR_MS) {
            varias = ubicaciones().count { it.archivo.isFile } > 1
            variasEn = ahora
        }
        return varias
    }

    override suspend fun datosParaSeguir(punto: PuntoGeo): DatosVias? {
        if (!variasRegiones()) return enMemoria() ?: datos()
        val cerca = zona?.takeIf { it.centro.distanciaA(punto) <= RADIO_REUTILIZAR_M }
        return cerca?.datos ?: datosCerca(punto, RADIO_SEGUIR_M)
    }

    override suspend fun datosCerca(
        centro: PuntoGeo,
        radioM: Double,
    ): DatosVias? =
        datosDe(listOf(centro), radioM).also { datos ->
            // Solo la consulta de seguir la vía (radio grande) fija la zona reutilizable: otra con un radio menor
            // (p. ej. «vía por delante») no debe borrarla, o la siguiente fijación reconstruiría el grafo bajo el
            // cerrojo.
            if (radioM >= RADIO_SEGUIR_M) zona = datos?.let { Zona(centro, it) }
        }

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
        val pedidoMs = reloj()
        return mutex.withLock {
            val esperaMs = reloj() - pedidoMs
            // Quien espera aquí (p. ej. el seguimiento de la vía de cada fijación) se queda parado: se anota si es
            // largo.
            if (esperaMs >= ESPERA_LARGA_MS) registro.aviso(ETIQUETA_REGISTRO, "vias espera_cerrojo_ms=$esperaMs")
            withContext(dispatcher) { leerLotes(puntos, radioM, claves) }
        }
    }

    private fun firmaDe(archivo: File) = Firma(archivo.path, archivo.lastModified(), archivo.length())

    private suspend fun leerDatos(): DatosVias? =
        mutex.withLock {
            withContext(dispatcher) {
                val archivos = ubicaciones().map { it.archivo }.filter { it.isFile }
                if (archivos.isEmpty()) {
                    cargado = null
                    return@withContext null
                }
                val firma = archivos.map(::firmaDe)
                val actual = cargado
                if (actual != null && actual.firma == firma) {
                    actual.datos
                } else {
                    val datos = cargarTodos(archivos)
                    cargado = Cargado(firma, datos)
                    datos
                }
            }
        }

    /** Las vías de todos los [archivos] (los ilegibles se saltan); null si no se pudo leer ninguno. */
    private fun cargarTodos(archivos: List<File>): DatosVias? {
        val inicioMs = reloj()
        val leidas = archivos.mapNotNull { cargar(it) }
        if (leidas.isEmpty()) return null
        val vias = leidas.singleOrNull() ?: leidas.flatten()
        return DatosVias(vias, IndiceVias(vias)).also {
            registro.info(
                ETIQUETA_REGISTRO,
                "vias carga_completa regiones=${leidas.size} vias=${vias.size} ms=${reloj() - inicioMs}",
            )
        }
    }

    private fun cargar(archivo: File): List<Via>? {
        lecturas++
        return try {
            val lectura =
                GZIPInputStream(archivo.inputStream().buffered()).bufferedReader(Charsets.UTF_8).use {
                    LectorVias.leer(it.lineSequence())
                }
            Log.i(ETIQUETA, "Vías cargadas: ${lectura.vias.size} (descartadas: ${lectura.descartadas})")
            lectura.vias
        } catch (e: IOException) {
            Log.w(ETIQUETA, "Archivo de vías ilegible: ${e.javaClass.simpleName}")
            null
        } catch (e: IllegalArgumentException) {
            Log.w(ETIQUETA, "Archivo de vías no válido: ${e.message}")
            null
        }
    }

    /** Llamar con el cerrojo tomado y en el hilo de [dispatcher]. */
    private fun leerLotes(
        puntos: List<PuntoGeo>,
        radioM: Double,
        claves: Set<Long>,
    ): DatosVias? {
        val existentes = ubicaciones().withIndex().filter { it.value.archivo.isFile }
        if (existentes.isEmpty()) {
            firmasDeLotes.clear()
            lotes.clear()
            ultimaConsulta = null
            return null
        }
        val elegidos = existentes.filter { it.value.toca(puntos, radioM) }
        val firma = elegidos.map { firmaDe(it.value.archivo) }
        firma.forEach(::validarCache)
        val completos =
            elegidos.withIndex().all { (i, f) ->
                val faltan = claves.filter { ClaveCache(firma[i].ruta, it) !in lotes }.toSet()
                faltan.isEmpty() || cargarLotes(f.value.archivo, faltan)
            }
        return if (completos) datosDeLotes(elegidos.map { it.index }, firma, claves) else null
    }

    /** Si el archivo cambió desde la última vez, se olvidan sus lotes. */
    private fun validarCache(firma: Firma) {
        if (firmasDeLotes[firma.ruta] == firma) return
        lotes.keys.removeAll { it.ruta == firma.ruta }
        firmasDeLotes[firma.ruta] = firma
        ultimaConsulta = null
        zona = null
    }

    private fun datosDeLotes(
        indices: List<Int>,
        firma: List<Firma>,
        claves: Set<Long>,
    ): DatosVias {
        val enUso = firma.flatMap { f -> claves.map { ClaveCache(f.ruta, it) } }.toSet()
        enUso.forEach { lotes[it] } // marca el uso para el LRU
        val previa = ultimaConsulta
        if (previa != null && previa.firma == firma && previa.claves == claves) return previa.datos
        val entradas = ArrayList<ViaOrdenada>()
        firma.forEachIndexed { i, f ->
            for (clave in claves) {
                lotes.getValue(ClaveCache(f.ruta, clave)).mapTo(entradas) { ViaOrdenada(indices[i], it.orden, it.via) }
            }
        }
        val inicioMs = reloj()
        val datos = juntar(entradas)
        registro.info(
            ETIQUETA_REGISTRO,
            "vias carga_zona regiones=${firma.size} lotes=${claves.size} vias=${datos.vias.size} " +
                "ms=${reloj() - inicioMs}",
        )
        ultimaConsulta = Consulta(firma, claves, datos)
        expulsarSobrantes(enUso)
        return datos
    }

    /** Una pasada por el archivo que guarda cada vía en los lotes de [faltan] que su recuadro toca. */
    private fun cargarLotes(
        archivo: File,
        faltan: Set<Long>,
    ): Boolean {
        lecturasDeLotes++
        val nuevos = HashMap<Long, MutableList<ViaOrdenada>>()
        faltan.forEach { nuevos[it] = ArrayList() }
        return try {
            GZIPInputStream(archivo.inputStream().buffered()).bufferedReader(Charsets.UTF_8).use { lector ->
                LectorVias.recorrer(lector.lineSequence()) { orden, via ->
                    for (clave in ClaveLote.deVia(via)) nuevos[clave]?.add(ViaOrdenada(0, orden, via))
                }
            }
            nuevos.forEach { (clave, vias) -> lotes[ClaveCache(archivo.path, clave)] = vias }
            Log.i(ETIQUETA, "Lotes de vías cargados: ${faltan.size} (en caché: ${lotes.size})")
            true
        } catch (e: IOException) {
            Log.w(ETIQUETA, "Archivo de vías ilegible: ${e.javaClass.simpleName}")
            false
        } catch (e: IllegalArgumentException) {
            Log.w(ETIQUETA, "Archivo de vías no válido: ${e.message}")
            false
        }
    }

    /**
     * Las vías de [entradas] sin repetir (una vía larga está en varios lotes), en el orden de las regiones y, dentro de
     * cada una, el del archivo.
     */
    private fun juntar(entradas: List<ViaOrdenada>): DatosVias {
        val vias =
            entradas
                .distinctBy { it.fichero to it.orden }
                .sortedWith(compareBy({ it.fichero }, { it.orden }))
                .map { it.via }
        return DatosVias(vias, IndiceVias(vias))
    }

    private fun expulsarSobrantes(enUso: Set<ClaveCache>) {
        val iterador = lotes.entries.iterator()
        while (lotes.size > MAX_LOTES && iterador.hasNext()) {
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
        private const val ETIQUETA_REGISTRO = "Vias"
        private const val ESPERA_LARGA_MS = 300L
        private const val LOAD_FACTOR = 0.75f

        /** Lado de un lote, en grados (≈ 11 km de norte a sur). */
        const val TAMANO_LOTE_GRADOS = 0.1

        /** Lotes que se conservan en caché (≈ una provincia pequeña entera). */
        const val MAX_LOTES = 48

        /** Radio de las vías que se cargan alrededor de la posición con varias regiones instaladas. */
        const val RADIO_SEGUIR_M = 4_000.0

        /** Mientras la posición siga a menos de esto del centro de lo cargado, no se vuelve a consultar. */
        private const val RADIO_REUTILIZAR_M = 2_000.0

        /** Cada cuánto se mira si hay más de una región instalada (un par de archivos pequeños). */
        private const val PLAZO_COMPROBAR_MS = 5_000L
        private const val SIN_COMPROBAR = Long.MIN_VALUE
        private val RELOJ_SISTEMA: () -> Long = { System.nanoTime() / NS_POR_MS }
        private const val NS_POR_MS = 1_000_000L

        /**
         * Los archivos de vías de las regiones instaladas: con una sola (o ninguna) el de siempre, sin recuadro; con
         * varias, uno por región con su recuadro para no abrir los que no tocan la zona.
         */
        private fun viasInstaladas(region: RegionActiva): List<ViasDeRegion> {
            val instaladas = region.instaladas()
            return if (instaladas.size <= 1) {
                listOf(ViasDeRegion(region.archivo("vias", "tsv.gz"), null))
            } else {
                instaladas.map { ViasDeRegion(region.archivo(it, "vias", "tsv.gz"), it.cajaGeo()) }
            }
        }
    }
}
