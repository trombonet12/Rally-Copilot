package app.trombito.rallycopilot.data.rejilla

import android.util.Log
import app.trombito.rallycopilot.data.datosmapa.EsperaDatosSembrados
import app.trombito.rallycopilot.data.region.RegionActiva
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.motor.rejilla.CeldaRejilla
import app.trombito.rallycopilot.motor.rejilla.LectorRejilla
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.zip.GZIPInputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Celdas de `rejilla-mallorca.tsv.gz` ya leídas. Inmutable y compartido por quien lo pida. */
class DatosRejilla(
    val celdas: List<CeldaRejilla>,
) {
    /**
     * Huella de la versión del archivo: cambia si cambian las celdas o la huella de alguna (no depende de la fecha del
     * archivo). Sirve para recordar con qué rejilla se barrieron los viajes antiguos.
     */
    val version: String by lazy {
        val hash = celdas.fold(SEMILLA) { h, c -> (h * PRIMO + c.id.hashCode()) * PRIMO + c.huella.hashCode() }
        "${celdas.size}-${java.lang.Long.toHexString(hash)}"
    }

    private companion object {
        const val SEMILLA = 17L
        const val PRIMO = 1_000_003L
    }
}

/** Da las [DatosRejilla] de los datos instalados, o null si no hay rejilla (sin descargar o ilegible). */
interface FuenteRejilla {
    suspend fun datos(): DatosRejilla?
}

/**
 * Lectura en memoria de `filesDir/mapa/rejilla-mallorca.tsv.gz` (id `rejilla-mallorca` del manifest de datos). Carga
 * perezosa en [dispatcher] la primera vez que se pide y de nuevo si el archivo cambia (fecha o tamaño), p. ej. tras
 * actualizar los datos. Si falta o es ilegible devuelve null y no se reintenta hasta que el archivo cambie: sin rejilla
 * la app funciona igual. Antes de mirar el archivo espera a que termine la siembra de los datos del APK.
 */
@Singleton
class CargadorRejilla internal constructor(
    private val ubicacion: () -> File,
    private val dispatcher: CoroutineDispatcher,
    private val siembra: EsperaDatosSembrados = EsperaDatosSembrados.Ninguna,
) : FuenteRejilla {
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
    ) : this({ region.archivo("rejilla", "tsv.gz") }, dispatcher, siembra)

    private val archivo: File get() = ubicacion()

    private class Cargado(
        val modificado: Long,
        val tamano: Long,
        val datos: DatosRejilla?,
    )

    private val mutex = Mutex()
    private var cargado: Cargado? = null

    /** Veces que se ha leído el archivo de disco (para comprobar que se comparte la carga). */
    internal var lecturas: Int = 0
        private set

    override suspend fun datos(): DatosRejilla? {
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
                    actual.datos
                } else {
                    val datos = cargar()
                    cargado = Cargado(modificado, tamano, datos)
                    datos
                }
            }
        }
    }

    private fun cargar(): DatosRejilla? {
        lecturas++
        return try {
            val lectura =
                GZIPInputStream(archivo.inputStream().buffered()).bufferedReader(Charsets.UTF_8).use {
                    LectorRejilla.leer(it.lineSequence())
                }
            Log.i(ETIQUETA, "Rejilla cargada: ${lectura.celdas.size} celdas (descartadas: ${lectura.descartadas})")
            DatosRejilla(lectura.celdas)
        } catch (e: IOException) {
            Log.w(ETIQUETA, "Archivo de la rejilla ilegible: ${e.javaClass.simpleName}")
            null
        } catch (e: IllegalArgumentException) {
            Log.w(ETIQUETA, "Archivo de la rejilla no válido: ${e.message}")
            null
        }
    }

    private companion object {
        const val ETIQUETA = "CargadorRejilla"
    }
}
