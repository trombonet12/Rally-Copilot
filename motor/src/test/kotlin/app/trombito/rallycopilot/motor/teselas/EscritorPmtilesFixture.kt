package app.trombito.rallycopilot.motor.teselas

import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPOutputStream
import javax.imageio.ImageIO
import kotlin.math.roundToInt

/** [datos] sirve a las teselas desde [idInicial] hasta `idInicial + corrida − 1` (corrida de contenido repetido). */
internal class TeselaFixture(
    val idInicial: Long,
    val corrida: Long,
    val datos: ByteArray,
) {
    constructor(z: Int, x: Int, y: Int, datos: ByteArray) : this(IdTesela.deZxy(z, x, y), 1, datos)
}

/** Escritor mínimo de PMTiles v3, determinista, solo para generar fixtures de test (spec v3, apéndice A.1). */
internal object EscritorPmtiles {
    private class Entrada(
        val id: Long,
        val desplazamiento: Long,
        val largo: Int,
        val corrida: Long,
    )

    /**
     * @param teselas ordenadas por id. Dos teselas con contenido idéntico comparten bytes en la sección de datos.
     * @param nivelesHoja 0 = solo directorio raíz; 1 = raíz con hojas; 2 = raíz, hojas intermedias y hojas.
     */
    @Suppress("LongParameterList")
    fun escribir(
        teselas: List<TeselaFixture>,
        nivelesHoja: Int = 0,
        compresionInterna: Int = 2,
        compresionTesela: Int = 1,
        tipoTesela: Int = 2,
        zoomMin: Int = 0,
        zoomMax: Int = 2,
        metadatos: String = "{}",
    ): ByteArray {
        val datos = ByteArrayOutputStream()
        val yaEscritos = HashMap<List<Byte>, Long>()
        val entradas =
            teselas.map { t ->
                val clave = t.datos.toList()
                val desplazamiento =
                    yaEscritos.getOrPut(clave) {
                        datos.size().toLong().also { datos.write(t.datos) }
                    }
                Entrada(t.idInicial, desplazamiento, t.datos.size, t.corrida)
            }
        val hojas = ByteArrayOutputStream()
        val raiz = directorio(entradas, nivelesHoja, compresionInterna, hojas)
        val meta = metadatos.toByteArray(Charsets.UTF_8)
        val desplazamientoRaiz = 127L
        val desplazamientoMeta = desplazamientoRaiz + raiz.size
        val desplazamientoHojas = desplazamientoMeta + meta.size
        val desplazamientoDatos = desplazamientoHojas + hojas.size()

        val cabecera = ByteBuffer.allocate(127).order(ByteOrder.LITTLE_ENDIAN)
        cabecera.put("PMTiles".toByteArray(Charsets.US_ASCII))
        cabecera.put(3)
        cabecera.putLong(desplazamientoRaiz).putLong(raiz.size.toLong())
        cabecera.putLong(desplazamientoMeta).putLong(meta.size.toLong())
        cabecera.putLong(desplazamientoHojas).putLong(hojas.size().toLong())
        cabecera.putLong(desplazamientoDatos).putLong(datos.size().toLong())
        cabecera.putLong(teselas.sumOf { it.corrida }).putLong(entradas.size.toLong()).putLong(yaEscritos.size.toLong())
        cabecera.put(1) // agrupado
        cabecera.put(compresionInterna.toByte())
        cabecera.put(compresionTesela.toByte())
        cabecera.put(tipoTesela.toByte())
        cabecera.put(zoomMin.toByte())
        cabecera.put(zoomMax.toByte())
        // minLon, minLat, maxLon, maxLat
        doubleArrayOf(2.3, 39.2, 3.5, 39.97).forEach { cabecera.putInt((it * 1e7).roundToInt()) }
        cabecera.put(1) // zoom del centro
        doubleArrayOf(2.9, 39.6).forEach { cabecera.putInt((it * 1e7).roundToInt()) }

        val salida = ByteArrayOutputStream()
        salida.write(cabecera.array())
        salida.write(raiz)
        salida.write(meta)
        salida.write(hojas.toByteArray())
        salida.write(datos.toByteArray())
        return salida.toByteArray()
    }

    private fun directorio(
        entradas: List<Entrada>,
        niveles: Int,
        compresion: Int,
        hojas: ByteArrayOutputStream,
    ): ByteArray {
        if (niveles == 0) return empaquetar(codificar(entradas), compresion)
        val grupos = entradas.chunked((entradas.size + 1) / 2)
        val entradasHoja =
            grupos.map { grupo ->
                val bytes = directorio(grupo, niveles - 1, compresion, hojas)
                Entrada(grupo.first().id, hojas.size().toLong(), bytes.size, 0).also { hojas.write(bytes) }
            }
        return empaquetar(codificar(entradasHoja), compresion)
    }

    private fun codificar(entradas: List<Entrada>): ByteArray {
        val salida = ByteArrayOutputStream()
        varint(salida, entradas.size.toLong())
        var anterior = 0L
        for (e in entradas) {
            varint(salida, e.id - anterior)
            anterior = e.id
        }
        entradas.forEach { varint(salida, it.corrida) }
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
        while (v >= 0x80) {
            salida.write(((v and 0x7F) or 0x80).toInt())
            v = v shr 7
        }
        salida.write(v.toInt())
    }

    private fun empaquetar(
        bytes: ByteArray,
        compresion: Int,
    ): ByteArray = if (compresion == 2) gzip(bytes) else bytes

    fun gzip(bytes: ByteArray): ByteArray {
        val salida = ByteArrayOutputStream()
        GZIPOutputStream(salida).use { it.write(bytes) }
        return salida.toByteArray()
    }
}

/** PNG Terrarium y decodificador de test (javax.imageio). */
internal object ImagenesTest {
    /** Codifica una altura como píxel RGB Terrarium (la altura debe ser múltiplo de 1/256 m para ser exacta). */
    fun rgbTerrarium(altura: Double): Int {
        val v = ((altura + 32768.0) * 256.0).roundToInt()
        val r = (v shr 16) and 0xFF
        val g = (v shr 8) and 0xFF
        val b = v and 0xFF
        return (r shl 16) or (g shl 8) or b
    }

    /** PNG cuadrado de [lado] píxeles; el píxel (px, py) vale `altura(px, py)` metros. */
    fun pngTerrarium(
        lado: Int,
        altura: (Int, Int) -> Double,
    ): ByteArray {
        val imagen = BufferedImage(lado, lado, BufferedImage.TYPE_INT_RGB)
        for (py in 0 until lado) {
            for (px in 0 until lado) imagen.setRGB(px, py, rgbTerrarium(altura(px, py)))
        }
        val salida = ByteArrayOutputStream()
        check(ImageIO.write(imagen, "png", salida))
        return salida.toByteArray()
    }

    val decodificadorIO =
        DecodificadorImagen { bytes ->
            ImageIO.read(ByteArrayInputStream(bytes))?.let { img ->
                val pixeles = IntArray(img.width * img.height) { img.getRGB(it % img.width, it / img.width) }
                ImagenPixeles(img.width, img.height, pixeles)
            }
        }
}
