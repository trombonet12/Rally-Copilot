package app.trombito.rallycopilot.data.repeticion

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.domain.repeticion.GaleriaVideos
import app.trombito.rallycopilot.domain.repeticion.VideoRepeticion
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

/**
 * [GaleriaVideos] con `MediaStore` (Android 10 o superior): el vídeo queda en Películas/Rally Copilot sin permisos de
 * almacenamiento. En Android 8 y 9 esa vía exige un permiso que la app no pide: devuelve false y la pantalla ofrece
 * Compartir.
 */
class GaleriaVideosMediaStore
    @Inject
    constructor(
        @ApplicationContext private val contexto: Context,
        @DispatcherIo private val dispatcher: CoroutineDispatcher,
    ) : GaleriaVideos {
        override val disponible: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

        override suspend fun guardar(video: VideoRepeticion): Boolean =
            withContext(dispatcher) {
                if (!disponible) return@withContext false
                try {
                    copiar(video)
                } catch (_: IOException) {
                    false
                } catch (_: SecurityException) {
                    false
                }
            }

        @RequiresApi(Build.VERSION_CODES.Q)
        private fun copiar(video: VideoRepeticion): Boolean {
            val origen = File(video.ruta)
            val resolver = contexto.contentResolver
            val valores =
                ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, video.nombreArchivo)
                    put(MediaStore.Video.Media.MIME_TYPE, TIPO_MP4)
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$CARPETA")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            val destino =
                if (origen.isFile) resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, valores) else null
            if (destino == null) return false
            val escrito =
                try {
                    val salida = resolver.openOutputStream(destino)
                    salida?.use { flujo -> origen.inputStream().use { it.copyTo(flujo) } }
                    salida != null
                } catch (e: IOException) {
                    resolver.delete(destino, null, null)
                    throw e
                }
            if (escrito) {
                val listo = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                resolver.update(destino, listo, null, null)
            } else {
                resolver.delete(destino, null, null)
            }
            return escrito
        }

        private companion object {
            const val TIPO_MP4 = "video/mp4"
            const val CARPETA = "Rally Copilot"
        }
    }
