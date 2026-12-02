package app.trombito.rallycopilot.data.region

import android.util.Log
import app.trombito.rallycopilot.motor.region.IndiceRegiones
import app.trombito.rallycopilot.motor.region.LectorRegiones
import app.trombito.rallycopilot.motor.region.RegionesInvalidas
import java.io.File
import java.io.IOException

/**
 * `regiones.json` instalado en disco (contrato de regiones v1). Si no existe (la release de datos aún no lo publica) o
 * no es válido, [indice] da null y la app sigue con `manifest.json` y los archivos `*-mallorca.*` como antes. Se
 * relee solo si cambia la fecha o el tamaño del archivo.
 */
class ManifestRegiones(
    private val archivo: File,
) {
    private class Cache(
        val modificado: Long,
        val tamano: Long,
        val indice: IndiceRegiones?,
    )

    @Volatile
    private var cache: Cache? = null

    /** El índice de regiones instalado; null si falta o es ilegible. */
    fun indice(): IndiceRegiones? =
        if (archivo.isFile) {
            indiceEnCache()
        } else {
            cache = null
            null
        }

    /** El índice leído, sin releer mientras el archivo no cambie de fecha ni de tamaño. */
    private fun indiceEnCache(): IndiceRegiones? {
        val modificado = archivo.lastModified()
        val tamano = archivo.length()
        val vigente = cache?.takeIf { it.modificado == modificado && it.tamano == tamano }
        return if (vigente != null) vigente.indice else leer().also { cache = Cache(modificado, tamano, it) }
    }

    private fun leer(): IndiceRegiones? =
        try {
            LectorRegiones.leer(archivo.readText(Charsets.UTF_8))
        } catch (e: RegionesInvalidas) {
            Log.w(ETIQUETA, "regiones.json no válido: ${e.message}")
            null
        } catch (e: IOException) {
            Log.w(ETIQUETA, "regiones.json ilegible: ${e.javaClass.simpleName}")
            null
        }

    companion object {
        const val NOMBRE = "regiones.json"
        private const val ETIQUETA = "ManifestRegiones"
    }
}
