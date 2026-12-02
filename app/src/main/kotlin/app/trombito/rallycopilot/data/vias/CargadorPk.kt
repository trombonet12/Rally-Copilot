package app.trombito.rallycopilot.data.vias

import android.util.Log
import app.trombito.rallycopilot.data.datosmapa.EsperaDatosSembrados
import app.trombito.rallycopilot.data.region.RegionActiva
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.domain.vias.ProveedorPuntoKilometrico
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.region.Region
import app.trombito.rallycopilot.motor.vias.HitoKm
import app.trombito.rallycopilot.motor.vias.IndicePuntosKm
import app.trombito.rallycopilot.motor.vias.LectorPk
import app.trombito.rallycopilot.motor.vias.PuntoKilometrico
import app.trombito.rallycopilot.motor.vias.ResultadoPk
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lee `filesDir/mapa/pk-<región>.tsv` (id `pk` del manifest, opcional; `pk-mallorca.tsv` en las releases anteriores,
 * ver [RegionActiva]) una sola vez y lo comparte; lo vuelve a leer si el archivo cambia (fecha o tamaño; p. ej. tras
 * actualizar los datos). Falta o ilegible = sin punto kilométrico, sin error, y no se reintenta hasta que cambie. Antes
 * de mirar el archivo espera a que termine la siembra de los datos del APK.
 *
 * [indice] es el de la región activa; [indiceDe] junta los de varias regiones (una ruta que las cruza), cada uno con su
 * propio archivo y su propia caché.
 */
@Singleton
class CargadorPk internal constructor(
    private val ubicacion: () -> File,
    private val archivoDe: (Region) -> File,
    private val dispatcher: CoroutineDispatcher,
    private val siembra: EsperaDatosSembrados = EsperaDatosSembrados.Ninguna,
) : ProveedorPuntoKilometrico {
    internal constructor(
        ubicacion: () -> File,
        dispatcher: CoroutineDispatcher,
        siembra: EsperaDatosSembrados = EsperaDatosSembrados.Ninguna,
    ) : this(ubicacion, { ubicacion() }, dispatcher, siembra)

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
    ) : this({ region.archivo("pk", "tsv") }, { region.archivo(it, "pk", "tsv") }, dispatcher, siembra)

    private val archivo: File get() = ubicacion()

    private class Cargado(
        val modificado: Long,
        val tamano: Long,
        val indice: IndicePuntosKm?,
    )

    private val mutex = Mutex()
    private var cargado: Cargado? = null

    /** Veces que se ha leído el archivo de disco (para comprobar que se comparte la carga). */
    internal var lecturas: Int = 0
        private set

    override suspend fun puntoKilometrico(
        ref: String?,
        posicion: PuntoGeo,
    ): PuntoKilometrico? = indice()?.buscar(ref, posicion)

    /** El índice de hitos ya cargado (lo comparte con [puntoKilometrico]); null si no hay archivo o es ilegible. */
    suspend fun indice(): IndicePuntosKm? {
        siembra.esperar()
        return mutex.withLock {
            withContext(dispatcher) {
                if (!archivo.isFile) {
                    cargado = null
                    return@withContext null
                }
                val modificado = archivo.lastModified()
                val tamano = archivo.length()
                val actual = cargado
                if (actual != null && actual.modificado == modificado && actual.tamano == tamano) {
                    actual.indice
                } else {
                    leer().also { cargado = Cargado(modificado, tamano, it) }
                }
            }
        }
    }

    /** Un archivo de hitos de una región en un instante, con lo que salió de leerlo. */
    private class HitosDeArchivo(
        val modificado: Long,
        val tamano: Long,
        val hitos: List<HitoKm>?,
    )

    /** El índice ya juntado de una lista de archivos (cada uno con la firma con que se leyó). */
    private class Junto(
        val firma: List<Triple<String, Long, Long>>,
        val indice: IndicePuntosKm?,
    )

    private val porArchivo = HashMap<String, HitosDeArchivo>()
    private var junto: Junto? = null

    /**
     * El índice de hitos de las [regiones] juntas (cada una de su archivo `pk`); null si ninguna tiene. Lo usa una ruta
     * que atraviesa varias regiones (o una que no es la activa). Sin regiones, el de la región activa ([indice]).
     */
    suspend fun indiceDe(regiones: List<Region>): IndicePuntosKm? {
        if (regiones.isEmpty()) return indice()
        siembra.esperar()
        return mutex.withLock {
            withContext(dispatcher) {
                val archivos = regiones.map(archivoDe).distinct().filter { it.isFile }
                val firma = archivos.map { Triple(it.path, it.lastModified(), it.length()) }
                val previo = junto
                if (previo != null && previo.firma == firma) {
                    previo.indice
                } else {
                    val hitos = archivos.flatMap { hitosDe(it) }
                    val indice = if (archivos.isEmpty()) null else IndicePuntosKm(hitos)
                    indice.also { junto = Junto(firma, it) }
                }
            }
        }
    }

    private fun hitosDe(archivo: File): List<HitoKm> {
        val previo = porArchivo[archivo.path]
        if (previo != null && previo.modificado == archivo.lastModified() && previo.tamano == archivo.length()) {
            return previo.hitos.orEmpty()
        }
        val leidos = leerHitos(archivo)?.hitos
        porArchivo[archivo.path] = HitosDeArchivo(archivo.lastModified(), archivo.length(), leidos)
        return leidos.orEmpty()
    }

    private fun leer(): IndicePuntosKm? = leerHitos(archivo)?.let { IndicePuntosKm(it.hitos) }

    private fun leerHitos(archivo: File): ResultadoPk? {
        lecturas++
        return try {
            val lectura = archivo.bufferedReader(Charsets.UTF_8).use { LectorPk.leer(it.lineSequence()) }
            Log.i(ETIQUETA, "Hitos kilométricos cargados: ${lectura.hitos.size} (descartados: ${lectura.descartadas})")
            lectura
        } catch (e: IOException) {
            Log.w(ETIQUETA, "Archivo de hitos kilométricos ilegible: ${e.javaClass.simpleName}")
            null
        } catch (e: IllegalArgumentException) {
            Log.w(ETIQUETA, "Archivo de hitos kilométricos no válido: ${e.message}")
            null
        }
    }

    private companion object {
        const val ETIQUETA = "CargadorPk"
    }
}
