package app.trombito.rallycopilot.ui.comunidad

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.trombito.rallycopilot.data.comunidad.ProveedorInvitacionEntrante
import app.trombito.rallycopilot.ui.mistramos.uriParaCompartir
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/** Tipo del archivo `.rcgrupo` (JSON propio de la app) al compartirlo: el propio, para no confundirlo con un GPX. */
const val TIPO_RCGRUPO = ProveedorInvitacionEntrante.MIME_GRUPO

/** Tipo con el que se pide elegir el archivo `.rcgrupo` recibido (el sistema no conoce la extensión). */
val TIPOS_RCGRUPO = arrayOf(TIPO_RCGRUPO, "application/octet-stream", "application/json", "text/plain", "*/*")

/** Un paquete de grupo pesa mucho menos de esto; algo mayor no es un `.rcgrupo` y no se lee. */
const val MAX_BYTES_PAQUETE = 16 * 1024 * 1024

private const val SUBCARPETA = "grupos"
private const val BUFFER = 8 * 1024

/**
 * Escribe el [contenido] como [nombreArchivo] en `cache/grupos/` (carpeta servida por el FileProvider no exportado),
 * borrando antes lo que se compartió la vez anterior; null si no se pudo escribir. Hay que llamarlo fuera del hilo
 * principal: un grupo grande son megas.
 */
internal fun escribirPaqueteParaCompartir(
    contexto: Context,
    nombreArchivo: String,
    contenido: String,
): File? =
    try {
        val carpeta = File(contexto.cacheDir, SUBCARPETA)
        carpeta.mkdirs()
        carpeta.listFiles()?.forEach { it.delete() }
        File(carpeta, nombreArchivo).also { it.writeText(contenido, Charsets.UTF_8) }
    } catch (_: IOException) {
        null
    }

/** El envío del [archivo] por el menú Compartir, con permiso temporal de lectura para la app elegida. */
internal fun intentCompartirPaquete(
    contexto: Context,
    archivo: File,
    titulo: String,
): Intent {
    val uri = uriParaCompartir(contexto, archivo)
    val envio =
        Intent(Intent.ACTION_SEND)
            .setType(TIPO_RCGRUPO)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, archivo.name)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    envio.clipData = ClipData.newRawUri(archivo.name, uri)
    return Intent.createChooser(envio, titulo)
}

/** El envío del [texto] (el mensaje con el enlace de invitación) por el menú Compartir. */
internal fun intentCompartirTexto(
    texto: String,
    titulo: String,
): Intent =
    Intent.createChooser(
        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto),
        titulo,
    )

/**
 * El texto del archivo elegido con el selector del sistema; null si no se puede abrir, no se puede leer o pasa de
 * [maximo] bytes. Hay que llamarlo fuera del hilo principal.
 */
internal fun leerPaquete(
    contexto: Context,
    uri: Uri,
    maximo: Int = MAX_BYTES_PAQUETE,
): String? =
    try {
        contexto.contentResolver.openInputStream(uri)?.use { entrada ->
            val salida = ByteArrayOutputStream()
            val buffer = ByteArray(BUFFER)
            var total = 0
            var leidos = entrada.read(buffer)
            while (leidos >= 0 && total <= maximo) {
                total += leidos
                salida.write(buffer, 0, leidos)
                leidos = entrada.read(buffer)
            }
            if (total > maximo) null else salida.toString(Charsets.UTF_8.name())
        }
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }
