package app.trombito.rallycopilot.data.vias

import android.util.Log
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.motor.vias.LectorVias
import app.trombito.rallycopilot.motor.vias.Via
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.lang.ref.SoftReference
import java.util.zip.GZIPInputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Las vías con `ref` (carreteras numeradas) de un archivo `vias-<región>.tsv.gz`, sin rotondas ni enlaces: lo único que
 * necesitan los ejes de carretera para situar un punto kilométrico. Lee en streaming y solo guarda esas vías (una
 * fracción del archivo; las calles y pistas sin `ref` no se acumulan). El resultado se recuerda por archivo mientras
 * su fecha y tamaño no cambien, con referencia blanda: si el sistema necesita memoria se suelta y se relee.
 */
@Singleton
class CargadorViasConRef
    @Inject
    constructor(
        @DispatcherIo private val dispatcher: CoroutineDispatcher,
    ) {
        private class Cargado(
            val modificado: Long,
            val tamano: Long,
            val vias: SoftReference<List<Via>>,
        )

        private val mutex = Mutex()
        private val porArchivo = HashMap<String, Cargado>()

        /** Veces que se ha leído un archivo de disco (para comprobar la caché). */
        internal var lecturas: Int = 0
            private set

        /** Null si el archivo falta o es ilegible. */
        suspend fun de(archivo: File): List<Via>? =
            mutex.withLock {
                withContext(dispatcher) {
                    if (!archivo.isFile) return@withContext null
                    val previo = porArchivo[archivo.path]
                    val vigente =
                        previo?.takeIf { it.modificado == archivo.lastModified() && it.tamano == archivo.length() }
                    vigente?.vias?.get() ?: leer(archivo)
                }
            }

        private fun leer(archivo: File): List<Via>? {
            lecturas++
            return try {
                val vias = ArrayList<Via>()
                GZIPInputStream(archivo.inputStream().buffered()).bufferedReader(Charsets.UTF_8).use {
                    LectorVias.recorrer(it.lineSequence()) { _, via ->
                        if (via.ref != null && !via.esRotonda && !via.clase.endsWith("_link")) vias.add(via)
                    }
                }
                Log.i(ETIQUETA, "Vías con ref cargadas: ${vias.size}")
                porArchivo[archivo.path] = Cargado(archivo.lastModified(), archivo.length(), SoftReference(vias))
                vias
            } catch (e: IOException) {
                Log.w(ETIQUETA, "Archivo de vías ilegible: ${e.javaClass.simpleName}")
                null
            } catch (e: IllegalArgumentException) {
                Log.w(ETIQUETA, "Archivo de vías no válido: ${e.message}")
                null
            }
        }

        private companion object {
            const val ETIQUETA = "CargadorViasConRef"
        }
    }
