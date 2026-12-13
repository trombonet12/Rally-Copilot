package app.trombito.rallycopilot.data.repeticion.corredor

import app.trombito.rallycopilot.motor.teselas.FuenteBytes
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Respuesta a una petición de rango: el código HTTP y los bytes recibidos (vacíos salvo 206). */
class RespuestaRango(
    val codigo: Int,
    val bytes: ByteArray,
)

/** Pide el rango `[desde, desde + largo)` de [url]. Bloqueante; lanza [IOException] si la red falla. */
fun interface AbridorRango {
    fun pedir(
        url: String,
        desde: Long,
        largo: Int,
    ): RespuestaRango
}

/**
 * [AbridorRango] sobre `HttpURLConnection`: `Range: bytes=a-b`, `Accept-Encoding: identity`, User-Agent propio, solo
 * https hacia los hosts de [hostPermitido] (GitHub y su CDN) y hasta [MAX_REDIRECCIONES] redirecciones: los assets de
 * las releases responden 302 a `release-assets.githubusercontent.com`, que sí sirve rangos (206 con `Content-Range`).
 */
class AbridorRangoHttp(
    private val userAgent: String,
    private val hostPermitido: (String) -> Boolean = ::esHostDeReleases,
    private val timeoutMs: Int = TIMEOUT_MS,
    /** Solo las pruebas con un servidor local lo desactivan. */
    private val exigirHttps: Boolean = true,
    private val abrirConexion: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) : AbridorRango {
    override fun pedir(
        url: String,
        desde: Long,
        largo: Int,
    ): RespuestaRango {
        var actual = URL(url)
        repeat(MAX_REDIRECCIONES + 1) {
            exigirPermitido(actual)
            val con = abrirConexion(actual)
            try {
                con.instanceFollowRedirects = false
                con.connectTimeout = timeoutMs
                con.readTimeout = timeoutMs
                con.setRequestProperty("User-Agent", userAgent)
                con.setRequestProperty("Accept-Encoding", "identity")
                con.setRequestProperty("Range", "bytes=$desde-${desde + largo - 1}")
                val codigo = con.responseCode
                if (codigo in REDIRECCIONES) {
                    val destino = con.getHeaderField("Location") ?: throw IOException("Redirección sin Location")
                    actual = URL(actual, destino)
                } else if (codigo == HTTP_PARCIAL) {
                    return RespuestaRango(codigo, con.inputStream.use { it.readBytes() })
                } else {
                    return RespuestaRango(codigo, ByteArray(0))
                }
            } finally {
                con.disconnect()
            }
        }
        throw IOException("Demasiadas redirecciones")
    }

    private fun exigirPermitido(url: URL) {
        if ((exigirHttps && url.protocol != "https") || !hostPermitido(url.host.lowercase())) {
            throw IOException("Destino no permitido: ${url.protocol}://${url.host}")
        }
    }

    companion object {
        const val MAX_REDIRECCIONES = 5
        const val HTTP_PARCIAL = 206
        private const val TIMEOUT_MS = 20_000
        private val REDIRECCIONES = setOf(301, 302, 303, 307, 308)
    }
}

/** GitHub y sus dos CDN de releases (no el contenido de usuarios). */
fun esHostDeReleases(host: String): Boolean =
    host == "github.com" ||
        host == "objects.githubusercontent.com" ||
        host == "release-assets.githubusercontent.com"

/**
 * [FuenteBytes] de un archivo remoto (un PMTiles de la release de datos) por peticiones de rango HTTP: el
 * [app.trombito.rallycopilot.motor.teselas.LectorPmtiles] solo pide la cabecera, los directorios del camino y la
 * tesela, así que un corredor de relieve cuesta unos MB en vez de los cientos del archivo entero.
 *
 * Cada lectura `(desde, largo)` se guarda en [cache] (acotada, ver [CacheRangos]): lo ya pedido no vuelve a la red, y
 * un render con el corredor ya descargado funciona sin conexión. Reintenta [reintentos] veces ante fallos de red o
 * 5xx; un 416 (más allá del final) o un 404 dan lo que la interfaz pide para «el origen acaba antes»: menos bytes
 * (404: error, porque el archivo no existe). Seguro entre hilos.
 */
@Suppress("ReturnCount", "ThrowsCount")
class FuenteBytesHttp(
    private val url: String,
    private val abridor: AbridorRango,
    private val cache: CacheRangos,
    private val reintentos: Int = REINTENTOS,
) : FuenteBytes {
    @Synchronized
    override fun leer(
        desde: Long,
        largo: Int,
    ): ByteArray {
        if (desde < 0 || largo <= 0) return ByteArray(0)
        cache.obtener(url, desde, largo)?.let { return it }
        val bytes = pedirConReintentos(desde, largo)
        if (bytes.size == largo) cache.guardar(url, desde, largo, bytes)
        return bytes
    }

    private fun pedirConReintentos(
        desde: Long,
        largo: Int,
    ): ByteArray {
        var ultimo: IOException? = null
        repeat(reintentos + 1) {
            try {
                val r = abridor.pedir(url, desde, largo)
                when {
                    r.codigo == AbridorRangoHttp.HTTP_PARCIAL -> return r.bytes
                    r.codigo == HTTP_FUERA_DE_RANGO -> return ByteArray(0)
                    r.codigo >= HTTP_ERROR_SERVIDOR -> ultimo = IOException("HTTP ${r.codigo} en $url")
                    else -> throw RespuestaInutilException("HTTP ${r.codigo} en $url (¿el servidor no admite rangos?)")
                }
            } catch (e: RespuestaInutilException) {
                throw e
            } catch (e: IOException) {
                ultimo = e
            }
        }
        throw ultimo ?: IOException("Sin respuesta de $url")
    }

    private companion object {
        const val REINTENTOS = 2
        const val HTTP_FUERA_DE_RANGO = 416
        const val HTTP_ERROR_SERVIDOR = 500
    }
}

/** El servidor respondió algo que reintentar no arregla (404, o 200 sin rangos). */
class RespuestaInutilException(
    mensaje: String,
) : IOException(mensaje)

/**
 * Caché en disco de rangos ya pedidos, acotada a [limiteBytes]: un archivo por `(url, desde, largo)` en [carpeta]
 * y, al pasarse del límite, se borran los menos recientes (por fecha de último uso). No guarda nada si un solo rango
 * ya supera el límite. Seguro entre hilos.
 */
class CacheRangos(
    private val carpeta: File,
    private val limiteBytes: Long,
) {
    @Synchronized
    fun obtener(
        url: String,
        desde: Long,
        largo: Int,
    ): ByteArray? {
        val f = archivo(url, desde, largo)
        if (!f.isFile || f.length() != largo.toLong()) return null
        return runCatching { f.readBytes() }.getOrNull()?.also { f.setLastModified(System.currentTimeMillis()) }
    }

    @Synchronized
    fun guardar(
        url: String,
        desde: Long,
        largo: Int,
        bytes: ByteArray,
    ) {
        if (bytes.size > limiteBytes) return
        carpeta.mkdirs()
        val destino = archivo(url, desde, largo)
        val temporal = File(carpeta, destino.name + ".tmp")
        try {
            temporal.writeBytes(bytes)
            if (!temporal.renameTo(destino)) {
                destino.delete()
                if (!temporal.renameTo(destino)) temporal.delete()
            }
        } catch (_: IOException) {
            temporal.delete()
            return
        }
        recortar()
    }

    /** Bytes que ocupa la caché ahora. */
    @Synchronized
    fun bytes(): Long = archivos().sumOf { it.length() }

    private fun recortar() {
        var total = bytes()
        if (total <= limiteBytes) return
        for (f in archivos().sortedBy { it.lastModified() }) {
            if (total <= limiteBytes) break
            total -= f.length()
            f.delete()
        }
    }

    private fun archivos(): List<File> =
        carpeta.listFiles { f -> f.isFile && f.name.endsWith(SUFIJO) }.orEmpty().toList()

    private fun archivo(
        url: String,
        desde: Long,
        largo: Int,
    ) = File(carpeta, "${url.hashCode().toUInt().toString(HEX)}-$desde-$largo$SUFIJO")

    private companion object {
        const val SUFIJO = ".rng"
        const val HEX = 16
    }
}

/**
 * [FuenteBytes] de un archivo partido en trozos consecutivos (`<nombre>.part1…N` de la release de datos, para lo que
 * pasa de 2 GiB): cada lectura se reparte entre los trozos que toca, de modo que el lector ve un solo archivo.
 * [partes] son las fuentes de cada trozo con su tamaño, en orden.
 */
@Suppress("ReturnCount")
class FuenteBytesPartes(
    private val partes: List<Pair<FuenteBytes, Long>>,
) : FuenteBytes {
    override fun leer(
        desde: Long,
        largo: Int,
    ): ByteArray {
        if (desde < 0 || largo <= 0) return ByteArray(0)
        val salida = ByteArrayOutputStream(largo)
        var inicioParte = 0L
        var posicion = desde
        var restante = largo
        for ((fuente, tamano) in partes) {
            val finParte = inicioParte + tamano
            if (posicion < finParte && restante > 0) {
                val dentro = (posicion - inicioParte)
                val n = minOf(restante.toLong(), finParte - posicion).toInt()
                val trozo = fuente.leer(dentro, n)
                salida.write(trozo)
                if (trozo.size < n) return salida.toByteArray()
                posicion += n
                restante -= n
            }
            inicioParte = finParte
        }
        return salida.toByteArray()
    }
}
