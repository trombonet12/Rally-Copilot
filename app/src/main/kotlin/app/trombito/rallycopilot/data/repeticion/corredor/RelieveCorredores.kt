package app.trombito.rallycopilot.data.repeticion.corredor

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.precarga.Tesela
import app.trombito.rallycopilot.motor.region.IndiceRegiones
import app.trombito.rallycopilot.motor.region.Region
import app.trombito.rallycopilot.motor.teselas.CabeceraPmtiles
import app.trombito.rallycopilot.motor.teselas.CorredorTeselas
import app.trombito.rallycopilot.motor.teselas.FormaNivel
import app.trombito.rallycopilot.motor.teselas.FuenteBytes
import app.trombito.rallycopilot.motor.teselas.FuenteBytesArchivo
import app.trombito.rallycopilot.motor.teselas.LectorPmtiles
import app.trombito.rallycopilot.motor.teselas.NivelCorredor
import app.trombito.rallycopilot.motor.teselas.PmtilesException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.sinh

/** De dónde salen las teselas de relieve de una región: su [bbox], si es [remota] y cómo abrir su PMTiles. */
class FuenteRegion(
    val id: String,
    val bbox: Rectangulo,
    val remota: Boolean,
    val abrir: () -> FuenteBytes,
)

/** Lo que se construye para el relieve de una ruta: [teselas] (z9–13), [fuentes] por orden y el [archivo] final. */
class PlanRelieve(
    val teselas: List<Tesela>,
    val fuentes: List<FuenteRegion>,
    val archivo: File,
    val bbox: Rectangulo,
) {
    /** Bytes estimados de lo que hay que bajar (solo cuenta si alguna fuente es remota). */
    val bytesEstimados: Long get() = if (fuentes.any { it.remota }) teselas.size * BYTES_POR_TESELA else 0L

    companion object {
        /** Peso medio de una tesela Terrarium de 512 px (Mallorca: 48 MB para unas 400 teselas z9–13). */
        const val BYTES_POR_TESELA = 120_000L
    }
}

/**
 * El relieve (DEM Terrarium) de una ruta fuera de lo que ya hay instalado (docs/investigacion/repeticion-3d.md § 3.1):
 *
 * 1. Si un `relieve-*.pmtiles` instalado cubre toda la ruta (o es el de Mallorca y la ruta está en la isla), se usa
 *    tal cual ([instalado]).
 * 2. Si no, se construye un **corredor**: solo las teselas z9–z13 a ≤ 5–30 km de la ruta (unos 5–10 MB para 36 km),
 *    pedidas por rangos HTTP al PMTiles de la región en la release de datos ([FuenteBytesHttp] con su caché acotada, y
 *    los archivos partidos en `.partN` con [FuenteBytesPartes]) o leídas del archivo local si esa región sí está
 *    instalada, y guardadas como un PMTiles propio ([EscritorPmtilesCorredor]) en una caché con límite de
 *    [maxCorredores] archivos. Con él, el guion y el render funcionan sin red.
 *
 * Todo o nada: si la red falla a medias no se escribe nada y el generador avisa del fallo de descarga.
 */
@Suppress("LongParameterList", "TooManyFunctions")
class RelieveCorredores(
    private val carpetaMapa: File,
    private val carpetaCache: File,
    private val indice: () -> IndiceRegiones?,
    private val abridor: AbridorRango,
    private val urlBase: String,
    private val red: EstadoRed,
    private val limiteRangosBytes: Long = LIMITE_RANGOS_BYTES,
    private val maxCorredores: Int = MAX_CORREDORES,
) {
    private val cacheRangos get() = CacheRangos(File(carpetaCache, "rangos"), limiteRangosBytes)

    /** Un relieve instalado que cubre toda la [ruta], o null. */
    fun instalado(ruta: List<PuntoGeo>): File? {
        if (ruta.isEmpty()) return null
        val candidatos =
            carpetaMapa.listFiles { f -> f.isFile && f.name.startsWith("relieve-") && f.name.endsWith(SUFIJO) }
        return candidatos.orEmpty().sortedBy { it.name }.firstOrNull { cubre(it, ruta) }
    }

    /** El corredor ya construido para [ruta], o null. Cuenta como uso (lo protege de la poda). */
    fun corredor(ruta: List<PuntoGeo>): File? {
        val plan = planificar(ruta) ?: return null
        return plan.archivo
            .takeIf { it.isFile && it.length() > 0 }
            ?.also { it.setLastModified(System.currentTimeMillis()) }
    }

    /** Lo que se construye para [ruta]; null si no hace falta (ya hay relieve) o no hay índice de regiones. */
    @Suppress("ReturnCount")
    fun planificar(ruta: List<PuntoGeo>): PlanRelieve? {
        if (ruta.size < 2 || instalado(ruta) != null) return null
        val regiones = regionesDe(ruta)
        if (regiones.isEmpty()) return null
        val teselas =
            CorredorTeselas.seleccionar(ruta, NIVELES).teselas.sortedWith(compareBy({ it.z }, { it.x }, { it.y }))
        val nombre = "relieve-corredor-${clave(teselas)}$SUFIJO"
        val destino = File(File(carpetaCache, "corredores"), nombre)
        return PlanRelieve(teselas, regiones.map(::fuenteDe), destino, cajaDe(ruta))
    }

    /**
     * Construye el corredor de [plan]. Con datos móviles pregunta antes ([permitirDatosMoviles]); sin red no hace
     * nada. [alProgreso] recibe (teselas hechas, totales). No lanza por la red: devuelve [ResultadoCorredor.Parcial].
     */
    @Suppress("ReturnCount")
    suspend fun construir(
        plan: PlanRelieve,
        permitirDatosMoviles: Boolean,
        alProgreso: suspend (hechas: Int, totales: Int) -> Unit,
    ): ResultadoCorredor {
        if (plan.archivo.isFile) return ResultadoCorredor.Completo(0, 0)
        if (plan.fuentes.any { it.remota }) {
            if (!red.hayRed()) return ResultadoCorredor.SinRed
            if (red.esMedida() && !permitirDatosMoviles) return ResultadoCorredor.Rechazado(plan.bytesEstimados)
        }
        return withContext(Dispatchers.IO) {
            val abiertas = ArrayList<Closeable>()
            try {
                val leidas = leerTeselas(plan, abiertas, alProgreso)
                if (leidas.isEmpty()) return@withContext ResultadoCorredor.Parcial("sin relieve en las regiones")
                EscritorPmtilesCorredor.escribir(plan.archivo, leidas, plan.bbox)
                podar(plan.archivo)
                ResultadoCorredor.Completo(leidas.size, plan.teselas.size - leidas.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                ResultadoCorredor.Parcial(e.message ?: e.javaClass.simpleName)
            } catch (e: PmtilesException) {
                ResultadoCorredor.Parcial(e.message ?: e.javaClass.simpleName)
            } finally {
                abiertas.forEach { runCatching { it.close() } }
            }
        }
    }

    private suspend fun leerTeselas(
        plan: PlanRelieve,
        abiertas: MutableList<Closeable>,
        alProgreso: suspend (Int, Int) -> Unit,
    ): Map<Tesela, ByteArray> {
        val lectores =
            plan.fuentes.map { f ->
                val fuente = f.abrir().also { if (it is Closeable) abiertas += it }
                f to LectorPmtiles(fuente)
            }
        val resultado = LinkedHashMap<Tesela, ByteArray>()
        for ((i, t) in plan.teselas.withIndex()) {
            currentCoroutineContext().ensureActive()
            val caja = cajaDe(t)
            lectores
                .filter { (fuente, _) -> fuente.bbox.cruza(caja) }
                .firstNotNullOfOrNull { (_, lector) -> lector.teselaDescomprimida(t.z, t.x, t.y) }
                ?.let { resultado[t] = it }
            alProgreso(i + 1, plan.teselas.size)
        }
        return resultado
    }

    private fun fuenteDe(region: Region): FuenteRegion {
        val archivo = checkNotNull(region.archivo(ID_RELIEVE)) { "Región sin relieve" }
        val local = File(carpetaMapa, archivo.nombre)
        if (local.isFile) {
            return FuenteRegion(region.id, region.bbox, remota = false) { FuenteBytesArchivo.abrir(local) }
        }
        return FuenteRegion(region.id, region.bbox, remota = true) {
            val cache = cacheRangos
            if (archivo.partes.isEmpty()) {
                FuenteBytesHttp(urlBase + archivo.nombre, abridor, cache)
            } else {
                FuenteBytesPartes(
                    archivo.partes.map { parte ->
                        FuenteBytesHttp(urlBase + parte.nombre, abridor, cache) as FuenteBytes to parte.bytes
                    },
                )
            }
        }
    }

    /** Las regiones con relieve cuyo recuadro roza la ruta, primero las que más puntos contienen. */
    private fun regionesDe(ruta: List<PuntoGeo>): List<Region> {
        val caja = cajaDe(ruta)
        val ancha =
            Rectangulo(
                caja.oeste - MARGEN_REGION,
                caja.sur - MARGEN_REGION,
                caja.este + MARGEN_REGION,
                caja.norte + MARGEN_REGION,
            )
        return indice()
            ?.regiones
            .orEmpty()
            .filter { it.disponible && it.archivo(ID_RELIEVE) != null && it.bbox.cruza(ancha) }
            .sortedByDescending { r -> ruta.count { r.contiene(it) } }
    }

    @Suppress("ReturnCount")
    private fun cubre(
        archivo: File,
        ruta: List<PuntoGeo>,
    ): Boolean {
        val cabecera =
            runCatching {
                FuenteBytesArchivo.abrir(archivo).use { CabeceraPmtiles.leer(it.leer(0, CabeceraPmtiles.TAMANO)) }
            }.getOrNull() ?: return false
        if (cabecera.zoomMax < ZOOM_DEM) return false
        val caja = Rectangulo(cabecera.minLon, cabecera.minLat, cabecera.maxLon, cabecera.maxLat)
        val enMallorca = ruta.all { Region.ES_IB_MALLORCA.bbox.contiene(it) }
        val mallorca = archivo.name == "relieve-mallorca.pmtiles" && enMallorca
        return mallorca || ruta.all { caja.contiene(it) }
    }

    private fun cajaDe(ruta: List<PuntoGeo>) =
        Rectangulo(ruta.minOf { it.lon }, ruta.minOf { it.lat }, ruta.maxOf { it.lon }, ruta.maxOf { it.lat })

    private fun Rectangulo.contiene(p: PuntoGeo) = p.lon in oeste..este && p.lat in sur..norte

    private fun Rectangulo.cruza(o: Rectangulo) = oeste <= o.este && o.oeste <= este && sur <= o.norte && o.sur <= norte

    /** Recuadro (lon/lat) de una tesela. */
    private fun cajaDe(t: Tesela): Rectangulo {
        val n = (1L shl t.z).toDouble()

        fun lon(x: Double) = x / n * GRADOS_VUELTA - GRADOS_MEDIA_VUELTA

        fun lat(y: Double) = Math.toDegrees(atan(sinh(PI * (1.0 - 2.0 * y / n))))

        return Rectangulo(lon(t.x.toDouble()), lat(t.y + 1.0), lon(t.x + 1.0), lat(t.y.toDouble()))
    }

    private fun clave(teselas: List<Tesela>): String {
        val resumen = MessageDigest.getInstance("SHA-256")
        teselas.forEach { resumen.update("${it.z}/${it.x}/${it.y};".toByteArray()) }
        return resumen.digest().take(HEX_BYTES).joinToString("") { "%02x".format(it) }
    }

    /** Deja como mucho [maxCorredores] corredores (los más usados), sin tocar [recien]. */
    private fun podar(recien: File) {
        val todos = recien.parentFile?.listFiles { f -> f.isFile && f.name.endsWith(SUFIJO) }.orEmpty()
        todos
            .filter { it != recien }
            .sortedByDescending { it.lastModified() }
            .drop(maxCorredores - 1)
            .forEach { it.delete() }
    }

    companion object {
        const val ID_RELIEVE = "relieve"
        const val MAX_CORREDORES = 6
        const val LIMITE_RANGOS_BYTES = 64L * 1024 * 1024
        private const val SUFIJO = ".pmtiles"
        private const val ZOOM_DEM = 13
        private const val MARGEN_REGION = 0.3
        private const val HEX_BYTES = 8
        private const val GRADOS_VUELTA = 360.0
        private const val GRADOS_MEDIA_VUELTA = 180.0

        /**
         * Pirámide del DEM que pide el render (raíz del árbol en z9, DEM hasta z13): fondo y horizonte con zoom bajo
         * y zona ancha, y lo cercano a la ruta con el z13 completo.
         */
        val NIVELES: List<NivelCorredor> =
            listOf(
                NivelCorredor(
                    zoom = 9,
                    radioM = 30_000.0,
                    bytesPorTesela = PlanRelieve.BYTES_POR_TESELA,
                    forma = FormaNivel.RECUADRO,
                ),
                NivelCorredor(zoom = 10, radioM = 30_000.0, bytesPorTesela = PlanRelieve.BYTES_POR_TESELA),
                NivelCorredor(zoom = 11, radioM = 15_000.0, bytesPorTesela = PlanRelieve.BYTES_POR_TESELA),
                NivelCorredor(zoom = 12, radioM = 8_000.0, bytesPorTesela = PlanRelieve.BYTES_POR_TESELA),
                NivelCorredor(zoom = 13, radioM = 5_000.0, bytesPorTesela = PlanRelieve.BYTES_POR_TESELA),
            )
    }
}
