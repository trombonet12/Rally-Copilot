package app.trombito.rallycopilot.domain.repeticion

import app.trombito.rallycopilot.motor.repeticion.FormatoRender

/** Un MP4 ya generado: [ruta] absoluta, [formato], cuándo se creó ([creadoMs], epoch) y su tamaño. */
data class VideoRepeticion(
    val ruta: String,
    val formato: FormatoRender,
    val creadoMs: Long,
    val tamanoBytes: Long,
) {
    /** Nombre del archivo, sin carpeta. */
    val nombreArchivo: String get() = ruta.substringAfterLast('/').substringAfterLast('\\')
}

/**
 * Los vídeos generados de cada viaje, en `files/repeticion/<idRecorrido>/` (no van a la copia automática ni salen de
 * la app hasta que el usuario los comparte o los guarda en la galería).
 */
interface AlmacenVideosRepeticion {
    /** Carpeta (ruta absoluta, creada si no existía) donde el generador escribe los MP4 del recorrido. */
    fun directorioDe(idRecorrido: Long): String

    /** Los vídeos del recorrido, del más reciente al más antiguo. */
    suspend fun listar(idRecorrido: Long): List<VideoRepeticion>

    /** Borra el vídeo; false si no se pudo. */
    suspend fun borrar(video: VideoRepeticion): Boolean

    /**
     * Borra del recorrido lo que no es un vídeo terminado (temporales que dejó un proceso muerto a medias) y devuelve
     * cuántos archivos quitó. No toca los vídeos. Hay que llamarlo cuando no se esté generando nada.
     */
    suspend fun limpiarTemporales(idRecorrido: Long): Int = 0
}

/** Copia un vídeo a la galería del móvil (carpeta Películas/Rally Copilot) sin pedir permisos nuevos. */
fun interface GaleriaVideos {
    /** false si este Android no deja guardar en la galería (la pantalla esconde el botón y deja Compartir). */
    val disponible: Boolean get() = true

    /** true si quedó guardado; false si no se pudo (p. ej. Android anterior a 10, donde se usa Compartir). */
    suspend fun guardar(video: VideoRepeticion): Boolean
}

/** Convierte el nombre `repeticion_<vertical|horizontal>_<epochMs>.mp4` en su formato y su fecha. */
internal fun formatoYFechaDeNombre(nombre: String): Pair<FormatoRender, Long?>? {
    val partes = nombre.removeSuffix(SUFIJO_MP4).split('_')
    val conforme = nombre.endsWith(SUFIJO_MP4) && partes.size == PARTES_NOMBRE && partes[0] == PREFIJO
    val formato =
        when {
            !conforme -> null
            partes[1] == "vertical" -> FormatoRender.VERTICAL_9_16
            partes[1] == "horizontal" -> FormatoRender.HORIZONTAL_16_9
            else -> null
        }
    return formato?.let { it to partes[2].toLongOrNull() }
}

private const val SUFIJO_MP4 = ".mp4"
private const val PREFIJO = "repeticion"
private const val PARTES_NOMBRE = 3
