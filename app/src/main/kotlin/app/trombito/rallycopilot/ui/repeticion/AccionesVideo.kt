package app.trombito.rallycopilot.ui.repeticion

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import app.trombito.rallycopilot.domain.repeticion.VideoRepeticion
import app.trombito.rallycopilot.ui.mistramos.autoridadCompartir
import java.io.File

/** Tipo de los vídeos de repetición. */
const val TIPO_VIDEO_MP4 = "video/mp4"

/** El `content://` del FileProvider (no exportado) del [video], que vive en `files/repeticion/`. */
internal fun uriDeVideo(
    contexto: Context,
    video: VideoRepeticion,
): Uri = FileProvider.getUriForFile(contexto, autoridadCompartir(contexto), File(video.ruta))

/** Abrir el vídeo con el reproductor del sistema, con permiso temporal de lectura. */
internal fun intentReproducir(uri: Uri): Intent =
    Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, TIPO_VIDEO_MP4)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

/** Enviar el vídeo por el menú Compartir de Android (`ACTION_SEND`), con permiso temporal de lectura. */
internal fun intentCompartirVideo(
    uri: Uri,
    nombreArchivo: String,
    titulo: String,
): Intent {
    val envio =
        Intent(Intent.ACTION_SEND)
            .setType(TIPO_VIDEO_MP4)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    envio.clipData = ClipData.newRawUri(nombreArchivo, uri)
    return Intent.createChooser(envio, titulo)
}

/** Reproduce el vídeo; false si no hay ninguna app que lo abra o el archivo ya no existe. */
fun reproducirVideo(
    contexto: Context,
    video: VideoRepeticion,
): Boolean =
    try {
        contexto.startActivity(intentReproducir(uriDeVideo(contexto, video)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }

/** Abre el menú Compartir con el vídeo; false si el archivo ya no existe. */
fun compartirVideo(
    contexto: Context,
    video: VideoRepeticion,
    titulo: String,
): Boolean =
    try {
        val envio = intentCompartirVideo(uriDeVideo(contexto, video), video.nombreArchivo, titulo)
        contexto.startActivity(envio.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }
