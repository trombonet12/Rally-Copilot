package app.trombito.rallycopilot.motor.teselas

import app.trombito.rallycopilot.motor.geo.FuenteAltura
import app.trombito.rallycopilot.motor.precarga.MercatorTesela
import kotlin.math.floor

/**
 * Altura del terreno a partir de teselas DEM en codificación Terrarium (`altura = R·256 + G + B/256 − 32768`).
 *
 * Cada tesela se decodifica a alturas **antes** de interpolar: la mezcla bilineal se hace sobre metros, nunca sobre los
 * bytes RGB (que darían alturas falsas). Los píxeles vecinos que caen en la tesela de al lado se leen de ella; si esa
 * tesela no está, se reparte el peso entre los vecinos disponibles.
 *
 * Las teselas decodificadas (4 bytes por píxel: una de 512 px pesa 1 MB) se guardan en una caché LRU acotada por
 * memoria a [capacidadCacheBytes]. El [proveedor] debe entregar las teselas **sin comprimir** (para un PMTiles con
 * teselas comprimidas, `LectorPmtiles.descomprimido()`). Las teselas ausentes también se cachean; si el proveedor
 * puede ir completándose (descargas), [olvidarAusentes] las vuelve a pedir.
 */
class MuestreadorTerrarium(
    private val proveedor: ProveedorTeselas,
    private val zoom: Int,
    private val decodificador: DecodificadorImagen,
    capacidadCacheBytes: Long = CAPACIDAD_CACHE_BYTES_POR_DEFECTO,
) : FuenteAltura {
    private val cache = CacheLru<Long, TeselaAlturas?>(capacidadCacheBytes) { it.peso() }

    init {
        require(zoom in 0..IdTesela.ZOOM_MAX) { "Zoom fuera de rango: $zoom" }
    }

    /** Teselas decodificadas (o ausentes) que hay ahora mismo en caché (para tests y diagnóstico). */
    val teselasEnCache: Int get() = cache.tamano

    /** Memoria estimada de la caché, en bytes. */
    val bytesEnCache: Long get() = cache.bytes

    /** Olvida las teselas que el proveedor dio por ausentes, para volver a pedirlas. */
    fun olvidarAusentes() = cache.eliminarSi { it == null }

    override fun altura(
        lat: Double,
        lon: Double,
    ): Double? {
        if (lat !in LATITUD_VALIDA || lon !in LONGITUD_VALIDA) return null
        val px = MercatorTeselas.x(lon, zoom)
        val py = MercatorTeselas.y(lat, zoom)
        val n = 1 shl zoom
        val centro = tesela(MercatorTesela.columna(lon, n), MercatorTesela.fila(lat, n))
        // Coordenadas de píxel globales; el píxel i está centrado en i + 0,5.
        return centro?.let { interpolar(px * it.lado - MEDIO_PIXEL, py * it.lado - MEDIO_PIXEL, it.lado) }
    }

    /** Mezcla bilineal de las alturas de los cuatro píxeles que rodean a ([u], [v]); ignora los que no tienen datos. */
    private fun interpolar(
        u: Double,
        v: Double,
        lado: Int,
    ): Double? {
        val x0 = floor(u).toLong()
        val y0 = floor(v).toLong()
        val fx = u - x0
        val fy = v - y0
        var suma = 0.0
        var pesos = 0.0
        for (dy in 0..1) {
            for (dx in 0..1) {
                val peso = (if (dx == 0) 1.0 - fx else fx) * (if (dy == 0) 1.0 - fy else fy)
                val h = if (peso > 0.0) alturaPixel(x0 + dx, y0 + dy, lado) else null
                if (h != null) {
                    suma += peso * h
                    pesos += peso
                }
            }
        }
        return if (pesos > 0.0) suma / pesos else null
    }

    /** Altura del píxel global ([gx], [gy]); la x da la vuelta al mundo y fuera de los polos no hay datos. */
    private fun alturaPixel(
        gx: Long,
        gy: Long,
        lado: Int,
    ): Double? {
        val mundo = (1L shl zoom) * lado
        val x = Math.floorMod(gx, mundo)
        val tesela = if (gy in 0 until mundo) tesela((x / lado).toInt(), (gy / lado).toInt()) else null
        return if (tesela != null && tesela.lado == lado) {
            tesela.alturas[((gy % lado) * lado + x % lado).toInt()].toDouble()
        } else {
            null
        }
    }

    private fun tesela(
        x: Int,
        y: Int,
    ): TeselaAlturas? = cache.obtenerO(clave(x, y)) { cargar(x, y) }

    private fun clave(
        x: Int,
        y: Int,
    ): Long = (x.toLong() shl BITS_COORDENADA) or y.toLong()

    private fun cargar(
        x: Int,
        y: Int,
    ): TeselaAlturas? {
        val imagen = proveedor.tesela(zoom, x, y)?.let(decodificador::decodificar)
        return imagen?.takeIf { it.ancho == it.alto }?.let { img ->
            TeselaAlturas(img.ancho, FloatArray(img.argb.size) { decodificarTerrarium(img.argb[it]).toFloat() })
        }
    }

    private fun TeselaAlturas?.peso(): Long =
        if (this == null) BYTES_BASE else alturas.size * BYTES_POR_ALTURA + BYTES_BASE

    /** Alturas en metros de una tesela cuadrada de [lado] píxeles. */
    private class TeselaAlturas(
        val lado: Int,
        val alturas: FloatArray,
    )

    companion object {
        /** 16 MB: 16 teselas de 512 px, de sobra para un vuelo (la localidad espacial es muy alta). */
        const val CAPACIDAD_CACHE_BYTES_POR_DEFECTO = 16L * 1024 * 1024
        private const val BYTES_BASE = 64L
        private const val BYTES_POR_ALTURA = 4L
        private const val MEDIO_PIXEL = 0.5
        private val LATITUD_VALIDA = -MercatorTeselas.LATITUD_MAX..MercatorTeselas.LATITUD_MAX
        private val LONGITUD_VALIDA = -180.0..180.0
        private const val BITS_COORDENADA = 32
        private const val DESPLAZAMIENTO_ROJO = 16
        private const val DESPLAZAMIENTO_VERDE = 8
        private const val MASCARA_CANAL = 0xFF
        private const val ESCALA_ROJO = 256.0
        private const val ESCALA_AZUL = 256.0
        private const val BASE_ALTURA = 32768.0

        /** Altura en metros de un píxel ARGB Terrarium: `R·256 + G + B/256 − 32768`. */
        fun decodificarTerrarium(argb: Int): Double {
            val r = (argb shr DESPLAZAMIENTO_ROJO) and MASCARA_CANAL
            val g = (argb shr DESPLAZAMIENTO_VERDE) and MASCARA_CANAL
            val b = argb and MASCARA_CANAL
            return r * ESCALA_ROJO + g + b / ESCALA_AZUL - BASE_ALTURA
        }
    }
}
