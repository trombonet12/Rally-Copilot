package app.trombito.rallycopilot.motor.teselas

import app.trombito.rallycopilot.motor.geo.FuenteAltura
import app.trombito.rallycopilot.motor.precarga.Tesela
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MuestreadorTerrariumTest {
    private val lado = 4

    /** Proveedor en memoria con contador de peticiones; las teselas son PNG reales de `lado` píxeles. */
    private class Proveedor(
        private val teselas: Map<Tesela, ByteArray>,
    ) : ProveedorTeselas {
        val peticiones = mutableListOf<Tesela>()

        override fun tesela(
            z: Int,
            x: Int,
            y: Int,
        ): ByteArray? {
            peticiones += Tesela(z, x, y)
            return teselas[Tesela(z, x, y)]
        }
    }

    /**
     * Mundo de 2 × 2 teselas a z1 (8 × 8 píxeles) donde el píxel global (gx, gy) vale `altura(gx, gy)`;
     * `soloTeselas` limita qué teselas existen.
     */
    private fun proveedorZ1(
        soloTeselas: Set<Tesela>? = null,
        altura: (Int, Int) -> Double,
    ): Proveedor {
        val mapa = HashMap<Tesela, ByteArray>()
        for (ty in 0..1) {
            for (tx in 0..1) {
                val id = Tesela(1, tx, ty)
                if (soloTeselas == null || id in soloTeselas) {
                    mapa[id] = ImagenesTest.pngTerrarium(lado) { px, py -> altura(tx * lado + px, ty * lado + py) }
                }
            }
        }
        return Proveedor(mapa)
    }

    private fun muestreador(
        proveedor: ProveedorTeselas,
        zoom: Int = 1,
        capacidadBytes: Long = MuestreadorTerrarium.CAPACIDAD_CACHE_BYTES_POR_DEFECTO,
    ) = MuestreadorTerrarium(proveedor, zoom, ImagenesTest.decodificadorIO, capacidadBytes)

    /** Latitud y longitud de la coordenada de píxel global continua ([u], [v]) a z1 (píxel i centrado en i + 0,5). */
    private fun latLon(
        u: Double,
        v: Double,
    ): Pair<Double, Double> {
        val mundo = 2.0 * lado
        return MercatorPruebas.lat((v + 0.5) / mundo * 2.0, 1) to MercatorPruebas.lon((u + 0.5) / mundo * 2.0, 1)
    }

    @Test
    fun `decodifica Terrarium con valores conocidos`() {
        fun h(
            r: Int,
            g: Int,
            b: Int,
        ) = MuestreadorTerrarium.decodificarTerrarium((r shl 16) or (g shl 8) or b)

        assertEquals(0.0, h(128, 0, 0), 0.0)
        assertEquals(-32768.0, h(0, 0, 0), 0.0)
        assertEquals(1.5, h(128, 1, 128), 0.0)
        assertEquals(255.0, h(128, 255, 0), 0.0)
        assertEquals(256.0, h(129, 0, 0), 0.0)
        assertEquals(0.25, h(128, 0, 64), 0.0)
        assertEquals(32767.99609375, h(255, 255, 255), 0.0)
        // El canal alfa no influye.
        val conAlfa = (0x7F shl 24) or (128 shl 16) or (1 shl 8) or 128
        assertEquals(1.5, MuestreadorTerrarium.decodificarTerrarium(conAlfa), 0.0)
    }

    @Test
    fun `el PNG de test da las alturas codificadas`() {
        val png = ImagenesTest.pngTerrarium(lado) { px, py -> 1000.0 + px * 0.25 - py * 2 }
        val imagen = ImagenesTest.decodificadorIO.decodificar(png)!!
        assertEquals(lado, imagen.ancho)
        val pixel = imagen.argb[2 * lado + 3]
        assertEquals(1000.0 + 3 * 0.25 - 2 * 2, MuestreadorTerrarium.decodificarTerrarium(pixel), 0.0)
    }

    @Test
    fun `en el centro de un pixel devuelve exactamente su altura`() {
        val m = muestreador(proveedorZ1 { gx, gy -> 100.0 + gx * 10 + gy * 3 })
        for (gy in 0 until 2 * lado) {
            for (gx in 0 until 2 * lado) {
                val (lat, lon) = latLon(gx.toDouble(), gy.toDouble())
                assertEquals("pixel $gx,$gy", 100.0 + gx * 10 + gy * 3, m.altura(lat, lon)!!, 1e-3)
            }
        }
    }

    @Test
    fun `interpola bilineal sobre alturas, tambien cruzando bordes de tesela`() {
        // Un plano inclinado se reproduce exactamente con interpolacion bilineal.
        val m = muestreador(proveedorZ1 { gx, gy -> 100.0 + gx * 10 + gy * 3 })
        val azar = Random(42)
        repeat(300) {
            val u = azar.nextDouble(0.0, 2.0 * lado - 1)
            val v = azar.nextDouble(0.0, 2.0 * lado - 1)
            val (lat, lon) = latLon(u, v)
            assertEquals("u=$u v=$v", 100.0 + u * 10 + v * 3, m.altura(lat, lon)!!, 1e-3)
        }
    }

    @Test
    fun `se interpolan alturas ya decodificadas, no bytes (255 m y 256 m dan 255,5 m)`() {
        // 255 m = (128, 255, 0) y 256 m = (129, 0, 0): mezclar los bytes y truncar daria ≈ 127 m.
        val m = muestreador(proveedorZ1 { gx, _ -> if (gx % 2 == 0) 255.0 else 256.0 })
        val (lat, lon) = latLon(0.5, 1.0) // entre los pixeles gx = 0 y gx = 1
        assertEquals(255.5, m.altura(lat, lon)!!, 1e-6)
        val (lat2, lon2) = latLon(2.25, 1.0) // entre gx = 2 (255 m) y gx = 3 (256 m), a un cuarto
        assertEquals(255.25, m.altura(lat2, lon2)!!, 1e-6)
    }

    @Test
    fun `en el borde entre dos teselas mezcla los pixeles de ambas`() {
        val m = muestreador(proveedorZ1 { gx, _ -> if (gx < lado) 100.0 else 200.0 })
        // lon = 0 es el borde entre las teselas x = 0 y x = 1: entre el pixel 3 (100 m) y el 4 (200 m).
        val (lat, _) = latLon(0.0, 2.0)
        assertEquals(150.0, m.altura(lat, 0.0)!!, 1e-6)
        val (_, lonCuarto) = latLon(3.25, 2.0)
        assertEquals(125.0, m.altura(lat, lonCuarto)!!, 1e-6)
    }

    @Test
    fun `si la tesela vecina falta usa solo los pixeles que hay`() {
        val soloIzquierda = setOf(Tesela(1, 0, 0), Tesela(1, 0, 1))
        val m = muestreador(proveedorZ1(soloIzquierda) { gx, _ -> 100.0 + gx })
        val (lat, lon) = latLon(3.4, 2.0)
        // Pixel 3 (103 m) con el 4 ausente: no se inventa nada.
        assertEquals(103.0, m.altura(lat, lon)!!, 1e-6)
    }

    @Test
    fun `si falta la tesela del punto devuelve null`() {
        val m = muestreador(proveedorZ1(setOf(Tesela(1, 0, 0))) { _, _ -> 10.0 })
        val (lat, lon) = latLon(6.0, 6.0)
        assertNull(m.altura(lat, lon))
        val (latOk, lonOk) = latLon(1.0, 1.0)
        assertNotNull(m.altura(latOk, lonOk))
    }

    @Test
    fun `la longitud da la vuelta al mundo`() {
        val m = muestreador(proveedorZ1 { gx, _ -> 100.0 + 10 * gx })
        // lon = -180: entre el pixel 7 (170 m, borde oeste de la tesela x=1) y el 0 (100 m).
        assertEquals(135.0, m.altura(0.0, -180.0)!!, 1e-6)
        assertEquals(135.0, m.altura(0.0, 180.0)!!, 1e-6)
    }

    @Test
    fun `en el borde norte del mapa usa solo la fila que existe`() {
        val m = muestreador(proveedorZ1 { gx, gy -> 100.0 + gx * 10 + gy * 3 })
        val (_, lon) = latLon(2.0, 0.0)
        assertEquals(120.0, m.altura(MercatorTeselas.LATITUD_MAX, lon)!!, 1e-3)
    }

    @Test
    fun `fuera de rango o con valores no numericos devuelve null`() {
        val m = muestreador(proveedorZ1 { _, _ -> 10.0 })
        assertNull(m.altura(86.0, 0.0))
        assertNull(m.altura(-86.0, 0.0))
        assertNull(m.altura(0.0, 181.0))
        assertNull(m.altura(0.0, -181.0))
        assertNull(m.altura(Double.NaN, 0.0))
        assertNull(m.altura(0.0, Double.NaN))
    }

    @Test
    fun `una tesela que no se decodifica o no es cuadrada no da altura`() {
        val corrupta = Proveedor(mapOf(Tesela(1, 0, 0) to byteArrayOf(1, 2, 3)))
        assertNull(muestreador(corrupta).altura(40.0, -90.0))

        val rectangular = DecodificadorImagen { ImagenPixeles(4, 2, IntArray(8)) }
        val m = MuestreadorTerrarium(Proveedor(mapOf(Tesela(1, 0, 0) to byteArrayOf(1))), 1, rectangular)
        assertNull(m.altura(40.0, -90.0))
    }

    @Test
    fun `las teselas decodificadas se cachean, tambien las ausentes`() {
        val proveedor = proveedorZ1(setOf(Tesela(1, 0, 0))) { _, _ -> 10.0 }
        val m = muestreador(proveedor)
        val (lat, lon) = latLon(1.0, 1.0)
        repeat(3) { assertEquals(10.0, m.altura(lat, lon)!!, 1e-6) }
        assertEquals(listOf(Tesela(1, 0, 0)), proveedor.peticiones)
        val (latAusente, lonAusente) = latLon(6.0, 6.0)
        repeat(3) { assertNull(m.altura(latAusente, lonAusente)) }
        assertEquals(2, proveedor.peticiones.size)
        assertEquals(2, m.teselasEnCache)
    }

    @Test
    fun `la cache es LRU y esta acotada`() {
        val proveedor = proveedorZ1 { _, _ -> 10.0 }
        val m = muestreador(proveedor, capacidadBytes = 1)
        val (latA, lonA) = latLon(1.0, 1.0) // tesela (0,0)
        val (latB, lonB) = latLon(6.0, 1.0) // tesela (1,0)
        m.altura(latA, lonA)
        m.altura(latB, lonB)
        m.altura(latA, lonA)
        assertEquals(3, proveedor.peticiones.size)
        assertEquals(1, m.teselasEnCache)
    }

    @Test
    fun `la cache se acota por memoria, no por numero de teselas`() {
        val proveedor = proveedorZ1 { _, _ -> 10.0 }
        // Una tesela de 4 x 4 pixeles pesa 4 * 16 + 64 = 128 bytes: caben dos en 300.
        val m = muestreador(proveedor, capacidadBytes = 300)
        for ((u, v) in listOf(1.0 to 1.0, 6.0 to 1.0, 1.0 to 6.0, 6.0 to 6.0)) {
            val (lat, lon) = latLon(u, v)
            m.altura(lat, lon)
        }
        assertEquals(2, m.teselasEnCache)
        assertEquals(256L, m.bytesEnCache)
        assertTrue(m.bytesEnCache <= 300)
    }

    @Test
    fun `una tesela de 512 pixeles pesa 1 MB y la cache por defecto guarda 16`() {
        assertEquals(16L * 1024 * 1024, MuestreadorTerrarium.CAPACIDAD_CACHE_BYTES_POR_DEFECTO)
        val png = ImagenesTest.pngTerrarium(512) { _, _ -> 100.0 }
        val m = MuestreadorTerrarium(ProveedorTeselas { _, _, _ -> png }, 5, ImagenesTest.decodificadorIO)
        for (x in 0 until 20) {
            val lon = MercatorPruebas.lon(x + 0.5, 5)
            assertEquals(100.0, m.altura(MercatorPruebas.lat(16.5, 5), lon)!!, 1e-6)
        }
        assertEquals(15, m.teselasEnCache)
    }

    @Test
    fun `olvidarAusentes vuelve a pedir las teselas que faltaban`() {
        var disponible = false
        val png = ImagenesTest.pngTerrarium(lado) { _, _ -> 77.0 }
        val proveedor = ProveedorTeselas { _, _, _ -> if (disponible) png else null }
        val m = MuestreadorTerrarium(proveedor, 1, ImagenesTest.decodificadorIO)
        val (lat, lon) = latLon(1.0, 1.0)
        assertNull(m.altura(lat, lon))
        disponible = true
        assertNull("sigue ausente en cache", m.altura(lat, lon))
        m.olvidarAusentes()
        assertEquals(77.0, m.altura(lat, lon)!!, 1e-6)
    }

    @Test
    fun `el muestreador es la FuenteAltura comun del motor`() {
        val fuente: FuenteAltura = muestreador(proveedorZ1 { _, _ -> 42.0 })
        val (lat, lon) = latLon(2.0, 2.0)
        assertEquals(42.0, fuente.altura(lat, lon)!!, 1e-6)
    }

    @Test
    fun `lee un PMTiles de relieve de principio a fin`() {
        val teselas =
            listOf(
                TeselaFixture(1, 0, 0, ImagenesTest.pngTerrarium(lado) { px, py -> 500.0 + px + py * 4 }),
                TeselaFixture(1, 1, 0, ImagenesTest.pngTerrarium(lado) { px, py -> 500.0 + (px + lado) + py * 4 }),
            )
        val pmtiles = LectorPmtiles(FuenteBytesMemoria(EscritorPmtiles.escribir(teselas, nivelesHoja = 1)))
        val m = MuestreadorTerrarium(pmtiles, 1, ImagenesTest.decodificadorIO)
        val (lat, lon) = latLon(3.5, 1.0) // entre las dos teselas: la fila 1 vale 504 + gx
        assertEquals(504.0 + 3.5, m.altura(lat, lon)!!, 1e-6)
    }
}
