package app.trombito.rallycopilot.motor.teselas

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile

/**
 * Acceso a bytes por desplazamiento y longitud. Es la única puerta del lector de PMTiles al archivo: hoy un
 * `RandomAccessFile`; más adelante, peticiones de rango HTTP con la misma interfaz.
 */
fun interface FuenteBytes {
    /** Lee hasta [largo] bytes desde [desde]. Si el origen acaba antes, devuelve menos bytes de los pedidos. */
    fun leer(
        desde: Long,
        largo: Int,
    ): ByteArray
}

/** [FuenteBytes] sobre un archivo local (`RandomAccessFile`, solo lectura). Seguro entre hilos. */
class FuenteBytesArchivo(
    private val archivo: RandomAccessFile,
) : FuenteBytes,
    Closeable {
    @Synchronized
    override fun leer(
        desde: Long,
        largo: Int,
    ): ByteArray {
        val restante = archivo.length() - desde
        if (desde < 0 || restante <= 0) return ByteArray(0)
        val pedido = minOf(largo.toLong(), restante).toInt()
        archivo.seek(desde)
        val buffer = ByteArray(pedido)
        var leidos = 0
        while (leidos < pedido) {
            val n = archivo.read(buffer, leidos, pedido - leidos)
            if (n < 0) break
            leidos += n
        }
        return if (leidos == pedido) buffer else buffer.copyOf(leidos)
    }

    override fun close() = archivo.close()

    companion object {
        fun abrir(ruta: File): FuenteBytesArchivo = FuenteBytesArchivo(RandomAccessFile(ruta, "r"))
    }
}

/** [FuenteBytes] sobre un `ByteArray` en memoria (tests y archivos pequeños). */
class FuenteBytesMemoria(
    private val datos: ByteArray,
) : FuenteBytes {
    override fun leer(
        desde: Long,
        largo: Int,
    ): ByteArray {
        if (desde < 0 || desde >= datos.size) return ByteArray(0)
        val inicio = desde.toInt()
        return datos.copyOfRange(inicio, minOf(datos.size, inicio + largo))
    }
}
