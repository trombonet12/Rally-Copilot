package app.trombito.rallycopilot.data.datosmapa

import java.io.File
import java.net.HttpURLConnection
import java.net.URL

const val URL_MANIFEST = "https://github.com/trombonet12/rally-copilot-data/releases/latest/download/manifest.json"
const val URL_MANIFEST_EXTRA =
    "https://github.com/trombonet12/rally-copilot-data/releases/latest/download/manifest-extra.json"

/** `regiones.json` (contrato de regiones v1): junto al `manifest.json` de siempre, en la misma release de datos. */
const val URL_REGIONES = "https://github.com/trombonet12/rally-copilot-data/releases/latest/download/regiones.json"

/** Carpeta de la release de datos: los archivos de una región se piden por su nombre detrás de esta URL. */
const val URL_ARCHIVOS_REGIONES = "https://github.com/trombonet12/rally-copilot-data/releases/latest/download/"

/**
 * Parámetros del paquete de datos. En producción los da `DatosMapaModule`; los tests cambian la URL del manifest, la
 * carpeta, el espacio libre y la forma de abrir conexiones (para apuntar a un servidor local).
 */
data class ConfigDatosMapa(
    val urlManifest: String,
    /** `filesDir/mapa/`: los datos instalados; las descargas en curso viven en `.nuevo/`. */
    val directorioMapa: File,
    /** Archivos opcionales (satélite z17) que las apps viejas no ven: si falta o falla, se sigue sin él. */
    val urlManifestExtra: String = URL_MANIFEST_EXTRA,
    val userAgent: String,
    val bytesLibres: () -> Long,
    val abrirConexion: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
    /** `regiones.json` con las regiones que se pueden descargar. */
    val urlRegiones: String = URL_REGIONES,
    /** Dónde se piden los archivos de las regiones (por nombre). */
    val urlArchivosRegiones: String = URL_ARCHIVOS_REGIONES,
) {
    val directorioNuevo: File get() = File(directorioMapa, NOMBRE_NUEVO)

    companion object {
        const val NOMBRE_NUEVO = ".nuevo"
    }
}
