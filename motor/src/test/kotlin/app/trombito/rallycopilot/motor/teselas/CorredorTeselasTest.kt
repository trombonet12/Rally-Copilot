package app.trombito.rallycopilot.motor.teselas

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.MercatorTesela
import app.trombito.rallycopilot.motor.precarga.Tesela
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max

class CorredorTeselasTest {
    /** Punto geográfico de una coordenada fraccionaria de tesela. */
    private fun punto(
        x: Double,
        y: Double,
        z: Int,
    ) = PuntoGeo(MercatorPruebas.lat(y, z), MercatorPruebas.lon(x, z))

    @Test
    fun `un punto en el centro de una tesela con radio de 0,6 teselas toma la cruz de 5`() {
        val z = 14
        val p = punto(8324.5, 6200.5, z)
        val radioM = 0.6 * MercatorTeselas.ladoTeselaM(p.lat, z)
        val seleccion = CorredorTeselas.seleccionar(listOf(p), listOf(NivelCorredor(z, radioM, 1_000)))
        val esperadas =
            setOf(
                Tesela(z, 8324, 6200),
                Tesela(z, 8323, 6200),
                Tesela(z, 8325, 6200),
                Tesela(z, 8324, 6199),
                Tesela(z, 8324, 6201),
            )
        assertEquals(esperadas, seleccion.teselas)
        assertEquals(mapOf(z to 5), seleccion.teselasPorZoom)
        assertEquals(5_000L, seleccion.bytesEstimados)
    }

    @Test
    fun `un punto con radio cero toma solo su tesela`() {
        val z = 16
        val p = punto(33_297.3, 25_100.8, z)
        val seleccion = CorredorTeselas.seleccionar(listOf(p), listOf(NivelCorredor(z, 0.0, 10)))
        assertEquals(setOf(Tesela(z, 33_297, 25_100)), seleccion.teselas)
    }

    @Test
    fun `una recta larga de este a oeste toma una fila de teselas sin huecos`() {
        val z = 14
        val ruta = listOf(punto(8300.5, 6200.5, z), punto(8324.5, 6200.5, z))
        val seleccion = CorredorTeselas.seleccionar(ruta, listOf(NivelCorredor(z, 1.0, 1)))
        assertEquals((8300..8324).map { Tesela(z, it, 6200) }.toSet(), seleccion.teselas)
    }

    @Test
    fun `una recta con un unico tramo muy largo no deja huecos en diagonal`() {
        val z = 12
        val ruta = listOf(punto(100.5, 200.5, z), punto(160.5, 230.5, z))
        val seleccion = CorredorTeselas.seleccionar(ruta, listOf(NivelCorredor(z, 1.0, 1)))
        // Cada columna cubierta por la recta debe tener al menos una tesela, y las vecinas deben ser contiguas.
        val porColumna = seleccion.teselas.groupBy { it.x }
        assertEquals((100..160).toList(), porColumna.keys.sorted())
        val pasos = (100..160).map { porColumna.getValue(it).map { t -> t.y }.sorted() }
        for ((a, b) in pasos.zipWithNext()) assertTrue("$a -> $b", b.first() <= a.last() + 1)
    }

    @Test
    fun `coincide con una busqueda densa por muestreo en una ruta con curvas`() {
        val z = 16
        val base = MercatorTeselas.x(2.9, z) to MercatorTeselas.y(39.6, z)
        val desplazamientos = listOf(0.3 to 0.2, 4.7 to 1.1, 6.2 to 5.4, 2.0 to 7.9)
        val vertices = desplazamientos.map { (dx, dy) -> base.first + dx to base.second + dy }
        val ruta = vertices.map { (x, y) -> punto(x, y, z) }
        val radioTeselas = 0.64
        val radioM = radioTeselas * MercatorTeselas.ladoTeselaM(ruta[0].lat, z)

        val seleccion = CorredorTeselas.seleccionar(ruta, listOf(NivelCorredor(z, radioM, 1))).teselas

        val paso = 0.02
        val muestras =
            vertices.zipWithNext().flatMap { (a, b) ->
                val n = max(1, ceil(hypot(b.first - a.first, b.second - a.second) / paso).toInt())
                (0..n).map { k ->
                    (a.first + (b.first - a.first) * k / n) to (a.second + (b.second - a.second) * k / n)
                }
            }

        fun densa(radio: Double): Set<Tesela> {
            val resultado = HashSet<Tesela>()
            val x0 = base.first.toInt() - 2
            val y0 = base.second.toInt() - 2
            for (tx in x0..x0 + 12) {
                for (ty in y0..y0 + 14) {
                    val cerca =
                        muestras.any { (px, py) ->
                            hypot(max(max(tx - px, px - (tx + 1)), 0.0), max(max(ty - py, py - (ty + 1)), 0.0)) <= radio
                        }
                    if (cerca) resultado += Tesela(z, tx, ty)
                }
            }
            return resultado
        }

        val minimo = densa(radioTeselas - 0.005)
        val maximo = densa(radioTeselas + paso)
        assertTrue("faltan: ${minimo - seleccion}", seleccion.containsAll(minimo))
        assertTrue("sobran: ${seleccion - maximo}", maximo.containsAll(seleccion))
        assertTrue("${seleccion.size} teselas", seleccion.size in 15..80)
    }

    @Test
    fun `cada punto de la ruta tiene su tesela en todos los niveles de la piramide`() {
        val ruta =
            listOf(
                PuntoGeo(39.7100, 2.7800),
                PuntoGeo(39.7150, 2.8100),
                PuntoGeo(39.6900, 2.8500),
                PuntoGeo(39.6500, 2.8400),
                PuntoGeo(39.6400, 2.9000),
            )
        val seleccion = CorredorTeselas.seleccionar(ruta)
        for (nivel in CorredorTeselas.NIVELES_REPETICION) {
            for (p in ruta) {
                val tesela =
                    Tesela(
                        nivel.zoom,
                        MercatorTesela.columna(p.lon, 1 shl nivel.zoom),
                        MercatorTesela.fila(p.lat, 1 shl nivel.zoom),
                    )
                assertTrue("z${nivel.zoom} $p", tesela in seleccion.teselas)
            }
        }
    }

    @Test
    fun `la piramide por defecto de 36 km rectos da cifras coherentes con el documento`() {
        val lat = 39.6
        val grados36Km = 36_000.0 / (MercatorTeselas.CIRCUNFERENCIA_M / 360.0 * Math.cos(Math.toRadians(lat)))
        val ruta = listOf(PuntoGeo(lat, 2.50), PuntoGeo(lat, 2.50 + grados36Km))
        val seleccion = CorredorTeselas.seleccionar(ruta)
        val porZoom = seleccion.teselasPorZoom
        assertEquals(setOf(12, 14, 16, 18), porZoom.keys)
        assertTrue("z12 ${porZoom[12]}", porZoom.getValue(12) in 18..45)
        assertTrue("z14 ${porZoom[14]}", porZoom.getValue(14) in 250..420)
        assertTrue("z16 ${porZoom[16]}", porZoom.getValue(16) in 650..1_000)
        assertTrue("z18 ${porZoom[18]}", porZoom.getValue(18) in 2_000..2_900)
        val esperado = CorredorTeselas.NIVELES_REPETICION.sumOf { porZoom.getValue(it.zoom) * it.bytesPorTesela }
        assertEquals(esperado, seleccion.bytesEstimados)
        assertTrue("total ${seleccion.bytesEstimados}", seleccion.bytesEstimados in 40_000_000L..90_000_000L)
        assertTrue(seleccion.teselas.all { it.x >= 0 && it.y >= 0 })
    }

    @Test
    fun `los radios de la piramide son los del documento (z12 recuadro, z14 10 km, z16 2 km, z18 400 m)`() {
        val niveles = CorredorTeselas.NIVELES_REPETICION.associateBy { it.zoom }
        assertEquals(FormaNivel.RECUADRO, niveles.getValue(12).forma)
        assertEquals(10_000.0, niveles.getValue(14).radioM, 0.0)
        assertEquals(2_000.0, niveles.getValue(16).radioM, 0.0)
        assertEquals(400.0, niveles.getValue(18).radioM, 0.0)
        assertEquals(FormaNivel.CORREDOR, niveles.getValue(14).forma)
    }

    @Test
    fun `un nivel recuadro cubre toda la caja de la ruta mas el margen, aunque la ruta sea diagonal`() {
        val z = 12
        val ruta = listOf(punto(100.5, 200.5, z), punto(104.5, 203.5, z))
        val radioM = 0.1 * MercatorTeselas.ladoTeselaM(ruta[0].lat, z)
        val recuadro = NivelCorredor(z, radioM, 1, FormaNivel.RECUADRO)
        val seleccion = CorredorTeselas.seleccionar(ruta, listOf(recuadro)).teselas
        assertEquals((100..104).flatMap { x -> (200..203).map { y -> Tesela(z, x, y) } }.toSet(), seleccion)
        val corredor = CorredorTeselas.seleccionar(ruta, listOf(recuadro.copy(forma = FormaNivel.CORREDOR))).teselas
        assertTrue(corredor.size < seleccion.size)
        assertTrue(seleccion.containsAll(corredor))
    }

    @Test
    fun `un radio mayor da un superconjunto`() {
        val ruta = listOf(PuntoGeo(39.70, 2.80), PuntoGeo(39.65, 2.90))
        val estrecho = CorredorTeselas.seleccionar(ruta, listOf(NivelCorredor(16, 300.0, 1))).teselas
        val ancho = CorredorTeselas.seleccionar(ruta, listOf(NivelCorredor(16, 900.0, 1))).teselas
        assertTrue(ancho.containsAll(estrecho))
        assertTrue(ancho.size > estrecho.size)
    }

    @Test
    fun `faltantes descuenta lo que ya se tiene y recalcula los bytes`() {
        val z = 14
        val p = punto(8324.5, 6200.5, z)
        val radioM = 0.6 * MercatorTeselas.ladoTeselaM(p.lat, z)
        val niveles = listOf(NivelCorredor(z, radioM, 1_000), NivelCorredor(12, radioM, 4))
        val seleccion = CorredorTeselas.seleccionar(listOf(p), niveles)
        val faltan = seleccion.faltantes { it.z == z && it.x == 8324 }
        assertEquals(seleccion.teselas.size - 3, faltan.teselas.size)
        assertEquals(2L * 1_000 + 4L * faltan.teselasPorZoom.getValue(12), faltan.bytesEstimados)
        assertEquals(0L, seleccion.faltantes { true }.bytesEstimados)
        assertEquals(seleccion.bytesEstimados, seleccion.faltantes { false }.bytesEstimados)
    }

    @Test
    fun `una ruta vacia no necesita teselas`() {
        val seleccion = CorredorTeselas.seleccionar(emptyList())
        assertTrue(seleccion.teselas.isEmpty())
        assertEquals(0L, seleccion.bytesEstimados)
    }

    @Test
    fun `cerca del antimeridiano y de los polos no se salen del rango del zoom`() {
        val z = 10
        val ruta = listOf(PuntoGeo(0.0, -179.999), PuntoGeo(84.9, 179.999))
        val seleccion = CorredorTeselas.seleccionar(ruta, listOf(NivelCorredor(z, 50_000.0, 1)))
        val n = 1 shl z
        assertTrue(seleccion.teselas.all { it.x in 0 until n && it.y in 0 until n })
    }

    @Test
    fun `los niveles invalidos se rechazan`() {
        assertThrows(IllegalArgumentException::class.java) { NivelCorredor(27, 1.0, 1) }
        assertThrows(IllegalArgumentException::class.java) { NivelCorredor(10, -1.0, 1) }
        assertThrows(IllegalArgumentException::class.java) { NivelCorredor(10, 1.0, -1) }
    }

    @Test
    fun `los destacados piden z19 a 300 m de cada punto, todo a esa distancia y nada fuera`() {
        val p = PuntoGeo(39.80, 2.75)
        val seleccion = CorredorTeselas.seleccionarDestacados(listOf(p))
        assertTrue(seleccion.teselas.isNotEmpty())
        assertEquals(setOf(19), seleccion.teselasPorZoom.keys)
        val lado = MercatorTeselas.ladoTeselaM(p.lat, 19)
        val cx = MercatorTeselas.x(p.lon, 19)
        val cy = MercatorTeselas.y(p.lat, 19)
        for (t in seleccion.teselas) {
            val dx = max(max(t.x - cx, cx - (t.x + 1)), 0.0)
            val dy = max(max(t.y - cy, cy - (t.y + 1)), 0.0)
            assertTrue("tesela fuera del circulo: $t", hypot(dx, dy) * lado <= CorredorTeselas.RADIO_DESTACADO_M + 1e-6)
        }
        assertTrue(CorredorTeselas.seleccionarDestacados(emptyList()).teselas.isEmpty())
        assertTrue(seleccion.bytesEstimados > 0)
    }
}
