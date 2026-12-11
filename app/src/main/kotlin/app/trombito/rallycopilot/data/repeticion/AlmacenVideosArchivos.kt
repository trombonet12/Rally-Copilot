package app.trombito.rallycopilot.data.repeticion

import android.content.Context
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.domain.repeticion.AlmacenVideosRepeticion
import app.trombito.rallycopilot.domain.repeticion.VideoRepeticion
import app.trombito.rallycopilot.domain.repeticion.formatoYFechaDeNombre
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/**
 * [AlmacenVideosRepeticion] en `files/repeticion/<idRecorrido>/`. Solo reconoce los archivos con el nombre
 * `repeticion_<vertical|horizontal>_<epochMs>.mp4`; los temporales del generador no salen en la lista.
 */
class AlmacenVideosArchivos
    @Inject
    constructor(
        @ApplicationContext private val contexto: Context,
        @DispatcherIo private val dispatcher: CoroutineDispatcher,
    ) : AlmacenVideosRepeticion {
        private fun carpeta(idRecorrido: Long) = File(File(contexto.filesDir, CARPETA), idRecorrido.toString())

        override fun directorioDe(idRecorrido: Long): String = carpeta(idRecorrido).also { it.mkdirs() }.absolutePath

        override suspend fun listar(idRecorrido: Long): List<VideoRepeticion> =
            withContext(dispatcher) {
                carpeta(idRecorrido)
                    .listFiles()
                    .orEmpty()
                    .mapNotNull { archivo ->
                        val (formato, fecha) = formatoYFechaDeNombre(archivo.name) ?: return@mapNotNull null
                        VideoRepeticion(
                            ruta = archivo.absolutePath,
                            formato = formato,
                            creadoMs = fecha ?: archivo.lastModified(),
                            tamanoBytes = archivo.length(),
                        )
                    }.sortedByDescending { it.creadoMs }
            }

        override suspend fun borrar(video: VideoRepeticion): Boolean =
            withContext(dispatcher) {
                val archivo = File(video.ruta)
                // Solo se borra dentro de la carpeta de repeticiones: nunca una ruta que venga de fuera.
                val raiz = File(contexto.filesDir, CARPETA).canonicalPath + File.separator
                archivo.canonicalPath.startsWith(raiz) && archivo.delete()
            }

        override suspend fun limpiarTemporales(idRecorrido: Long): Int =
            withContext(dispatcher) {
                carpeta(idRecorrido)
                    .listFiles()
                    .orEmpty()
                    .filter { it.isFile && formatoYFechaDeNombre(it.name) == null }
                    .count { it.delete() }
            }

        private companion object {
            const val CARPETA = "repeticion"
        }
    }
