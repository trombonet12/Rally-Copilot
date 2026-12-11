package app.trombito.rallycopilot.motor.teselas

import java.io.ByteArrayInputStream
import java.io.IOException
import java.util.zip.GZIPInputStream

/**
 * Entrada de un directorio de PMTiles. Si [corrida] es 0 apunta a un directorio hoja; si no, a [corrida] teselas
 * consecutivas con el mismo contenido. [desplazamiento] es relativo a la sección de datos o a la de hojas.
 */
internal class EntradaDirectorio(
    val idTesela: Long,
    val desplazamiento: Long,
    val largo: Int,
    val corrida: Long,
)

internal object DirectorioPmtiles {
    private const val BITS_VARINT = 7
    private const val MASCARA_VARINT = 0x7F
    private const val BIT_CONTINUA = 0x80
    private const val MASCARA_BYTE = 0xFF
    private const val BYTES_VARINT_MAX = 10

    /** Descomprime según la compresión interna de la cabecera (solo ninguna y gzip). */
    fun descomprimir(
        bytes: ByteArray,
        compresion: CompresionPmtiles,
    ): ByteArray =
        when (compresion) {
            CompresionPmtiles.NINGUNA -> bytes
            CompresionPmtiles.GZIP -> gunzip(bytes)
            else -> throw PmtilesException("Compresión no soportada: $compresion")
        }

    fun gunzip(bytes: ByteArray): ByteArray =
        try {
            GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
        } catch (e: IOException) {
            throw PmtilesException("Datos gzip corruptos: ${e.message}", e)
        }

    /** Decodifica un directorio ya descomprimido (spec v3, § 4.2 y 4.3). */
    fun decodificar(bytes: ByteArray): List<EntradaDirectorio> {
        val lector = LectorVarint(bytes)
        val entradas = lector.siguiente()
        // Cada entrada ocupa al menos 4 bytes (un varint por columna): una cuenta mayor es un directorio corrupto.
        exigirPmtiles(entradas in 1..bytes.size) { "Número de entradas inválido: $entradas" }
        val n = entradas.toInt()
        val ids = LongArray(n)
        var ultimo = 0L
        for (i in 0 until n) {
            ultimo += lector.siguiente()
            ids[i] = ultimo
        }
        val corridas = LongArray(n) { lector.siguiente() }
        val largos = LongArray(n) { lector.siguiente() }
        val desplazamientos = LongArray(n)
        for (i in 0 until n) {
            val valor = lector.siguiente()
            exigirPmtiles(valor != 0L || i > 0) { "La primera entrada no puede heredar el desplazamiento" }
            desplazamientos[i] = if (valor == 0L) desplazamientos[i - 1] + largos[i - 1] else valor - 1
        }
        return List(n) { i ->
            exigirPmtiles(largos[i] in 1..Int.MAX_VALUE) { "Largo de entrada inválido: ${largos[i]}" }
            EntradaDirectorio(ids[i], desplazamientos[i], largos[i].toInt(), corridas[i])
        }
    }

    /**
     * Busca [id] en un directorio ordenado: la entrada exacta, la corrida que lo contiene o, si lo precede una entrada
     * de directorio hoja, esa hoja. `null` si no está.
     */
    fun buscar(
        entradas: List<EntradaDirectorio>,
        id: Long,
    ): EntradaDirectorio? {
        var bajo = 0
        var alto = entradas.size - 1
        while (bajo <= alto) {
            val medio = (bajo + alto) ushr 1
            val cmp = id.compareTo(entradas[medio].idTesela)
            when {
                cmp > 0 -> bajo = medio + 1
                cmp < 0 -> alto = medio - 1
                else -> return entradas[medio]
            }
        }
        val previa = entradas.getOrNull(alto)
        return previa?.takeIf { it.corrida == 0L || id - it.idTesela < it.corrida }
    }

    private class LectorVarint(
        private val bytes: ByteArray,
    ) {
        private var posicion = 0

        fun siguiente(): Long {
            var resultado = 0L
            var desplazamiento = 0
            for (i in 0 until BYTES_VARINT_MAX) {
                if (posicion >= bytes.size) throw PmtilesException("Directorio truncado")
                val b = bytes[posicion++].toInt() and MASCARA_BYTE
                resultado = resultado or ((b and MASCARA_VARINT).toLong() shl desplazamiento)
                if (b and BIT_CONTINUA == 0) return resultado
                desplazamiento += BITS_VARINT
            }
            throw PmtilesException("Entero variable demasiado largo")
        }
    }
}
