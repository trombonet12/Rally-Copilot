package app.trombito.rallycopilot.data.region

import android.util.Log
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Un archivo instalado de una región: lo que se bajó (nombre, tamaño y SHA-256 del archivo ya reensamblado). */
@Serializable
data class ArchivoRegistrado(
    val id: String,
    val nombre: String,
    val bytes: Long,
    val sha256: String,
)

/** Una región (o el pack base) instalada por el gestor, con sus archivos y cuándo se instaló. */
@Serializable
data class RegionRegistrada(
    val archivos: List<ArchivoRegistrado>,
    val instaladaEn: Long,
) {
    val bytes: Long get() = archivos.sumOf { it.bytes }

    /** Versión corta (8 hex) derivada de los SHA-256 de sus archivos: cambia cuando cambia cualquiera. */
    val version: String get() = versionDe(archivos.map { it.sha256 })
}

@Serializable
private data class RegistroDto(
    val v: Int = 1,
    val regiones: Map<String, RegionRegistrada> = emptyMap(),
)

/** Versión corta de un conjunto de SHA-256 (independiente del orden). */
internal fun versionDe(sha256: List<String>): String {
    val resumen = sha256.sorted().joinToString("")
    return resumen
        .hashCode()
        .toUInt()
        .toString(HEX)
        .padStart(LARGO_VERSION, '0')
}

private const val HEX = 16
private const val LARGO_VERSION = 8

/**
 * Qué regiones ha instalado el gestor (`filesDir/mapa/regiones-instaladas.json`): id de región (o [ID_BASE]) y sus
 * archivos. Se escribe de forma atómica y se relee solo si cambia la fecha o el tamaño. Un archivo ausente o
 * ilegible es un registro vacío (la app sigue con los datos de siempre).
 */
class RegistroRegiones(
    private val archivo: File,
) {
    private class Cache(
        val modificado: Long,
        val tamano: Long,
        val regiones: Map<String, RegionRegistrada>,
    )

    @Volatile
    private var cache: Cache? = null

    fun leer(): Map<String, RegionRegistrada> =
        if (archivo.isFile) {
            leerEnCache()
        } else {
            cache = null
            emptyMap()
        }

    /** El registro leído, sin releer mientras el archivo no cambie de fecha ni de tamaño. */
    private fun leerEnCache(): Map<String, RegionRegistrada> {
        val modificado = archivo.lastModified()
        val tamano = archivo.length()
        val vigente = cache?.takeIf { it.modificado == modificado && it.tamano == tamano }
        return vigente?.regiones ?: descodificar().also { cache = Cache(modificado, tamano, it) }
    }

    /** Escribe [regiones] de forma atómica (temporal + renombrado). */
    @Synchronized
    fun guardar(regiones: Map<String, RegionRegistrada>) {
        archivo.parentFile?.mkdirs()
        val temporal = File(archivo.parentFile, "${archivo.name}.tmp")
        temporal.writeText(FORMATO.encodeToString(RegistroDto.serializer(), RegistroDto(regiones = regiones)))
        Files.move(temporal.toPath(), archivo.toPath(), StandardCopyOption.REPLACE_EXISTING)
        cache = null
    }

    private fun descodificar(): Map<String, RegionRegistrada> =
        try {
            FORMATO.decodeFromString(RegistroDto.serializer(), archivo.readText(Charsets.UTF_8)).regiones
        } catch (e: SerializationException) {
            Log.w(ETIQUETA, "Registro de regiones no válido: ${e.message}")
            emptyMap()
        } catch (e: IllegalArgumentException) {
            Log.w(ETIQUETA, "Registro de regiones no válido: ${e.message}")
            emptyMap()
        } catch (e: IOException) {
            Log.w(ETIQUETA, "Registro de regiones ilegible: ${e.javaClass.simpleName}")
            emptyMap()
        }

    companion object {
        const val NOMBRE = "regiones-instaladas.json"

        /** Id con el que el pack base nacional consta en el registro. */
        const val ID_BASE = "es-base"
        private const val ETIQUETA = "RegistroRegiones"
        private val FORMATO = Json { ignoreUnknownKeys = true }
    }
}
