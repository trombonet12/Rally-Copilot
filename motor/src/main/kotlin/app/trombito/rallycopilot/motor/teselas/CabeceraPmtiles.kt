package app.trombito.rallycopilot.motor.teselas

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Compresión declarada en la cabecera de PMTiles (spec v3, § 3.3). */
enum class CompresionPmtiles(
    val codigo: Int,
) {
    DESCONOCIDA(0),
    NINGUNA(1),
    GZIP(2),
    BROTLI(3),
    ZSTD(4),
    ;

    companion object {
        fun deCodigo(codigo: Int): CompresionPmtiles = entries.firstOrNull { it.codigo == codigo } ?: DESCONOCIDA
    }
}

/** Error al leer un archivo PMTiles (formato inválido, compresión no soportada o datos truncados). */
class PmtilesException(
    mensaje: String,
    causa: Throwable? = null,
) : RuntimeException(mensaje, causa)

/** Lanza [PmtilesException] con el mensaje de [mensaje] si no se cumple [condicion]. */
internal inline fun exigirPmtiles(
    condicion: Boolean,
    mensaje: () -> String,
) {
    if (!condicion) throw PmtilesException(mensaje())
}

/** Cabecera de 127 bytes de un archivo PMTiles v3. Los desplazamientos son respecto al inicio del archivo. */
data class CabeceraPmtiles(
    val version: Int,
    val desplazamientoRaiz: Long,
    val largoRaiz: Long,
    val desplazamientoMetadatos: Long,
    val largoMetadatos: Long,
    val desplazamientoHojas: Long,
    val largoHojas: Long,
    val desplazamientoDatos: Long,
    val largoDatos: Long,
    val teselasDireccionadas: Long,
    val entradasDeTesela: Long,
    val contenidosDeTesela: Long,
    val agrupado: Boolean,
    val compresionInterna: CompresionPmtiles,
    val compresionTesela: CompresionPmtiles,
    val tipoTesela: Int,
    val zoomMin: Int,
    val zoomMax: Int,
    val minLon: Double,
    val minLat: Double,
    val maxLon: Double,
    val maxLat: Double,
    val zoomCentro: Int,
    val centroLon: Double,
    val centroLat: Double,
) {
    companion object {
        const val TAMANO = 127
        const val TIPO_PNG = 2

        private const val MAGICO = "PMTiles"
        private const val VERSION_SOPORTADA = 3
        private const val ESCALA_POSICION = 10_000_000.0
        private const val MASCARA_BYTE = 0xFF

        // Posiciones de cada campo en la cabecera (spec v3, § 3.1).
        private const val POS_VERSION = 7
        private const val POS_RAIZ = 8
        private const val POS_LARGO_RAIZ = 16
        private const val POS_METADATOS = 24
        private const val POS_LARGO_METADATOS = 32
        private const val POS_HOJAS = 40
        private const val POS_LARGO_HOJAS = 48
        private const val POS_DATOS = 56
        private const val POS_LARGO_DATOS = 64
        private const val POS_DIRECCIONADAS = 72
        private const val POS_ENTRADAS = 80
        private const val POS_CONTENIDOS = 88
        private const val POS_AGRUPADO = 96
        private const val POS_COMPRESION_INTERNA = 97
        private const val POS_COMPRESION_TESELA = 98
        private const val POS_TIPO = 99
        private const val POS_ZOOM_MIN = 100
        private const val POS_ZOOM_MAX = 101
        private const val POS_MIN_LON = 102
        private const val POS_MIN_LAT = 106
        private const val POS_MAX_LON = 110
        private const val POS_MAX_LAT = 114
        private const val POS_ZOOM_CENTRO = 118
        private const val POS_CENTRO_LON = 119
        private const val POS_CENTRO_LAT = 123

        private fun validar(bytes: ByteArray) {
            exigirPmtiles(bytes.size >= TAMANO) { "Cabecera truncada: ${bytes.size} de $TAMANO bytes" }
            exigirPmtiles(String(bytes, 0, MAGICO.length, Charsets.US_ASCII) == MAGICO) {
                "No es un archivo PMTiles (número mágico incorrecto)"
            }
        }

        fun leer(bytes: ByteArray): CabeceraPmtiles {
            validar(bytes)
            val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val version = b.get(POS_VERSION).toInt()
            exigirPmtiles(version == VERSION_SOPORTADA) { "Versión de PMTiles no soportada: $version" }

            fun u8(pos: Int) = b.get(pos).toInt() and MASCARA_BYTE

            fun posicion(pos: Int) = b.getInt(pos) / ESCALA_POSICION
            return CabeceraPmtiles(
                version = version,
                desplazamientoRaiz = b.getLong(POS_RAIZ),
                largoRaiz = b.getLong(POS_LARGO_RAIZ),
                desplazamientoMetadatos = b.getLong(POS_METADATOS),
                largoMetadatos = b.getLong(POS_LARGO_METADATOS),
                desplazamientoHojas = b.getLong(POS_HOJAS),
                largoHojas = b.getLong(POS_LARGO_HOJAS),
                desplazamientoDatos = b.getLong(POS_DATOS),
                largoDatos = b.getLong(POS_LARGO_DATOS),
                teselasDireccionadas = b.getLong(POS_DIRECCIONADAS),
                entradasDeTesela = b.getLong(POS_ENTRADAS),
                contenidosDeTesela = b.getLong(POS_CONTENIDOS),
                agrupado = u8(POS_AGRUPADO) == 1,
                compresionInterna = CompresionPmtiles.deCodigo(u8(POS_COMPRESION_INTERNA)),
                compresionTesela = CompresionPmtiles.deCodigo(u8(POS_COMPRESION_TESELA)),
                tipoTesela = u8(POS_TIPO),
                zoomMin = u8(POS_ZOOM_MIN),
                zoomMax = u8(POS_ZOOM_MAX),
                minLon = posicion(POS_MIN_LON),
                minLat = posicion(POS_MIN_LAT),
                maxLon = posicion(POS_MAX_LON),
                maxLat = posicion(POS_MAX_LAT),
                zoomCentro = u8(POS_ZOOM_CENTRO),
                centroLon = posicion(POS_CENTRO_LON),
                centroLat = posicion(POS_CENTRO_LAT),
            )
        }
    }
}
