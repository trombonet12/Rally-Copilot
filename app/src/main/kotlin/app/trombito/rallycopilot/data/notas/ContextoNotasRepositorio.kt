package app.trombito.rallycopilot.data.notas

import android.util.Log
import app.trombito.rallycopilot.data.datosmapa.EsperaDatosSembrados
import app.trombito.rallycopilot.data.region.RegionActiva
import app.trombito.rallycopilot.data.vias.DatosVias
import app.trombito.rallycopilot.data.vias.FuenteVias
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.motor.notas.ContextoVias
import app.trombito.rallycopilot.motor.vias.DatosNotasVias
import app.trombito.rallycopilot.motor.vias.GrafoVias
import app.trombito.rallycopilot.motor.vias.IndiceVias
import app.trombito.rallycopilot.motor.vias.LectorViasNotas
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.zip.GZIPInputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Datos de las vías para generar notas: [indice] y [grafo] siempre; [contextoVias] solo si `vias-notas` está instalado
 * (sin él la hoja sale solo con curvas).
 */
class ContextoNotas(
    val indice: IndiceVias,
    val grafo: GrafoVias,
    val contextoVias: ContextoVias?,
)

/** Da el [ContextoNotas] de los datos instalados, o null si no hay vías. */
interface FuenteContextoNotas {
    suspend fun contexto(): ContextoNotas?
}

/**
 * Contexto de notas sobre las vías que da [fuente] (una única lectura compartida con el seguimiento de la vía actual)
 * y, si existe, `vias-notas-<región>.tsv.gz` (`vias-notas-mallorca.tsv.gz` en las releases anteriores), cargado
 * perezosamente en [dispatcher]. Si cambian las vías o el archivo de notas (fecha o tamaño; p. ej. al actualizar los
 * datos) se rehace en la siguiente petición. Un archivo de notas ilegible se trata como ausente y no se reintenta
 * hasta que cambie. Antes de abrir el archivo espera a que termine la siembra de los datos del APK.
 */
@Singleton
class ContextoNotasRepositorio internal constructor(
    private val fuente: FuenteVias,
    private val ubicacionNotas: () -> File,
    private val dispatcher: CoroutineDispatcher,
    private val siembra: EsperaDatosSembrados = EsperaDatosSembrados.Ninguna,
) : FuenteContextoNotas {
    internal constructor(
        fuente: FuenteVias,
        archivoNotas: File,
        dispatcher: CoroutineDispatcher,
        siembra: EsperaDatosSembrados = EsperaDatosSembrados.Ninguna,
    ) : this(fuente, { archivoNotas }, dispatcher, siembra)

    @Inject
    constructor(
        fuente: FuenteVias,
        region: RegionActiva,
        @DispatcherIo dispatcher: CoroutineDispatcher,
        siembra: EsperaDatosSembrados,
    ) : this(fuente, { region.archivo("vias-notas", "tsv.gz") }, dispatcher, siembra)

    private val archivoNotas: File get() = ubicacionNotas()

    private class Cargado(
        val vias: DatosVias,
        val notas: Pair<Long, Long>?,
        val contexto: ContextoNotas,
    )

    private val mutex = Mutex()
    private var cargado: Cargado? = null

    override suspend fun contexto(): ContextoNotas? {
        // La siembra puede traer el archivo de notas: se espera antes de mirarlo (suspende, no bloquea el hilo).
        siembra.esperar()
        return leerContexto()
    }

    private suspend fun leerContexto(): ContextoNotas? =
        mutex.withLock {
            val vias = fuente.datos()
            if (vias == null) {
                cargado = null
                return@withLock null
            }
            withContext(dispatcher) {
                val notas = archivoNotas.takeIf { it.isFile }?.let { it.lastModified() to it.length() }
                val actual = cargado
                if (actual != null && actual.vias === vias && actual.notas == notas) {
                    actual.contexto
                } else {
                    val contexto = cargar(vias)
                    cargado = Cargado(vias, notas, contexto)
                    contexto
                }
            }
        }

    private fun cargar(vias: DatosVias): ContextoNotas {
        val grafo = vias.grafo
        val datosNotas: DatosNotasVias? =
            archivoNotas.takeIf { it.isFile }?.let { archivo -> leer(archivo) { LectorViasNotas.leer(it) } }
        Log.i(ETIQUETA, "Contexto de notas: ${vias.vias.size} vías, datos de notas: ${datosNotas != null}")
        return ContextoNotas(vias.indice, grafo, datosNotas?.let { ContextoVias(vias.indice, grafo, it) })
    }

    private fun <T> leer(
        archivo: File,
        lector: (Sequence<String>) -> T,
    ): T? =
        try {
            GZIPInputStream(archivo.inputStream().buffered()).bufferedReader(Charsets.UTF_8).use {
                lector(it.lineSequence())
            }
        } catch (e: IOException) {
            Log.w(ETIQUETA, "Archivo ilegible (${archivo.name}): ${e.javaClass.simpleName}")
            null
        } catch (e: IllegalArgumentException) {
            Log.w(ETIQUETA, "Archivo no válido (${archivo.name}): ${e.message}")
            null
        }

    private companion object {
        const val ETIQUETA = "ContextoNotas"
    }
}
