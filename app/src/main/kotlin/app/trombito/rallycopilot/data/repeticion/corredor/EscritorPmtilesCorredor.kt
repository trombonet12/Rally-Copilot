package app.trombito.rallycopilot.data.repeticion.corredor

import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.precarga.Tesela
import app.trombito.rallycopilot.motor.teselas.IdTesela
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Escribe un PMTiles v3 mínimo con solo las teselas de un corredor (PNG Terrarium, sin compresión de directorios ni
 * de teselas, un único directorio raíz). Es el relieve a medida de un vídeo fuera de las regiones instaladas: el
 * guion y el render lo abren como cualquier otro `relieve-*.pmtiles` con el mismo `LectorPmtiles`, sin red. Se escribe
 * en un temporal y se renombra al terminar, así que nunca queda un archivo a medias.
 */
object EscritorPmtilesCorredor {
    private const val CABECERA = 127
    private const val TIPO_PNG = 2
    private const val SIN_COMPRESION = 1
    private const val ESCALA_POSICION = 1e7
    private const val MASCARA = 0x7F
    private const val CONTINUACION = 0x80

    private class Entrada(
        val id: Long,
        val desplazamiento: Long,
        val largo: Int,
    )

    /** Escribe [destino] con [teselas] (no vacías); [bbox] es el recuadro que declara la cabecera. */
    fun escribir(
        destino: File,
        teselas: Map<Tesela, ByteArray>,
        bbox: Rectangulo,
    ) {
        require(teselas.isNotEmpty()) { "Un corredor sin teselas no es un archivo" }
        val ordenadas = teselas.entries.map { IdTesela.deZxy(it.key.z, it.key.x, it.key.y) to it }.sortedBy { it.first }
        val datos = ByteArrayOutputStream()
        val entradas =
            ordenadas.map { (id, e) ->
                Entrada(id, datos.size().toLong(), e.value.size).also { datos.write(e.value) }
            }
        val raiz = codificar(entradas)
        val meta = "{}".toByteArray(Charsets.UTF_8)
        val zooms = teselas.keys.map { it.z }
        val cabecera = ByteBuffer.allocate(CABECERA).order(ByteOrder.LITTLE_ENDIAN)
        cabecera.put("PMTiles".toByteArray(Charsets.US_ASCII))
        cabecera.put(3)
        val desplazamientoMeta = CABECERA + raiz.size.toLong()
        val desplazamientoDatos = desplazamientoMeta + meta.size
        cabecera.putLong(CABECERA.toLong()).putLong(raiz.size.toLong())
        cabecera.putLong(desplazamientoMeta).putLong(meta.size.toLong())
        cabecera.putLong(desplazamientoDatos).putLong(0L) // sin hojas
        cabecera.putLong(desplazamientoDatos).putLong(datos.size().toLong())
        cabecera.putLong(entradas.size.toLong()).putLong(entradas.size.toLong()).putLong(entradas.size.toLong())
        cabecera.put(1) // agrupado
        cabecera.put(SIN_COMPRESION.toByte()).put(SIN_COMPRESION.toByte()).put(TIPO_PNG.toByte())
        cabecera.put(zooms.min().toByte()).put(zooms.max().toByte())
        doubleArrayOf(bbox.oeste, bbox.sur, bbox.este, bbox.norte).forEach {
            cabecera.putInt((it * ESCALA_POSICION).roundToInt())
        }
        cabecera.put(zooms.min().toByte())
        cabecera.putInt(((bbox.oeste + bbox.este) / 2 * ESCALA_POSICION).roundToInt())
        cabecera.putInt(((bbox.sur + bbox.norte) / 2 * ESCALA_POSICION).roundToInt())

        destino.parentFile?.mkdirs()
        val temporal = File(destino.parentFile, destino.name + ".tmp")
        try {
            temporal.outputStream().buffered().use {
                it.write(cabecera.array())
                it.write(raiz)
                it.write(meta)
                it.write(datos.toByteArray())
            }
            if (!temporal.renameTo(destino)) {
                destino.delete()
                if (!temporal.renameTo(destino)) throw IOException("No se pudo renombrar $temporal")
            }
        } finally {
            temporal.delete()
        }
    }

    private fun codificar(entradas: List<Entrada>): ByteArray {
        val salida = ByteArrayOutputStream()
        varint(salida, entradas.size.toLong())
        var anterior = 0L
        for (e in entradas) {
            varint(salida, e.id - anterior)
            anterior = e.id
        }
        entradas.forEach { varint(salida, 1L) } // corridas de 1
        entradas.forEach { varint(salida, it.largo.toLong()) }
        var siguiente = 0L
        entradas.forEachIndexed { i, e ->
            varint(salida, if (i > 0 && e.desplazamiento == siguiente) 0 else e.desplazamiento + 1)
            siguiente = e.desplazamiento + e.largo
        }
        return salida.toByteArray()
    }

    private fun varint(
        salida: ByteArrayOutputStream,
        valor: Long,
    ) {
        var v = valor
        while (v >= CONTINUACION) {
            salida.write(((v and MASCARA.toLong()) or CONTINUACION.toLong()).toInt())
            v = v shr 7
        }
        salida.write(v.toInt())
    }
}
