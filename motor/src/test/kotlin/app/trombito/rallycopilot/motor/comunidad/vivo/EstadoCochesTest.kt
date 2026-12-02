package app.trombito.rallycopilot.motor.comunidad.vivo

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EstadoCochesTest {
    private val reloj = RelojFalso()
    private val t0 = RelojFalso.T0

    private fun estado(
        lider: String? = null,
        ruta: String? = null,
    ) = EstadoCoches(reloj::invoke, lider, ruta)

    private fun EstadoCoches.coche(autor: String): CocheMostrado = coches().single { it.autor == autor }

    @Test
    fun `con datos de menos de 6 segundos se muestra la posicion real`() {
        val e = estado()
        e.recibir(pos("a", t0, kmh = 72, rumbo = 90, lat = 39.61, lon = 2.91))
        reloj.avanzar(5_999)
        val c = e.coche("a")
        assertFalse(c.estimada)
        assertFalse(c.congelada)
        assertEquals(5_999L, c.edadMs)
        assertEquals(PuntoGeo(39.61, 2.91), c.posicion)
        assertEquals(90, c.rumboGrados)
    }

    @Test
    fun `a los 6 segundos pasa a estimada avanzando a su ultima velocidad sobre su rumbo`() {
        val e = estado()
        e.recibir(pos("a", t0, kmh = 72, rumbo = 90, lat = 39.6, lon = 2.9))
        reloj.avanzar(10_000)
        val c = e.coche("a")
        assertTrue(c.estimada)
        assertFalse(c.congelada)
        assertEquals(200.0, PuntoGeo(39.6, 2.9).distanciaA(c.posicion), 1.0)
        assertEquals(39.6, c.posicion.lat, 1e-6)
        assertTrue(c.posicion.lon > 2.9)
        assertEquals(90, c.rumboGrados)
    }

    @Test
    fun `justo a los 6000 ms ya es estimada y parada se queda donde estaba`() {
        val e = estado()
        e.recibir(pos("a", t0, kmh = 0, rumbo = 45, lat = 39.6, lon = 2.9))
        reloj.avanzar(EstadoCoches.FRESCO_MS)
        val c = e.coche("a")
        assertTrue(c.estimada)
        assertEquals(PuntoGeo(39.6, 2.9), c.posicion)
    }

    @Test
    fun `con progreso y ruta la estimacion avanza por la ruta y toma su rumbo`() {
        val e = estado(ruta = RUTA_NORTE)
        e.recibir(pos("a", t0, kmh = 72, rumbo = 90, progresoM = 1_000, lat = latEnRuta(1_000.0)))
        reloj.avanzar(10_000)
        val c = e.coche("a")
        assertTrue(c.estimada)
        assertEquals(1_200.0, c.progresoM!!, 1e-6)
        assertEquals(latEnRuta(1_200.0), c.posicion.lat, 1e-7)
        assertEquals(2.9, c.posicion.lon, 1e-7)
        assertEquals(0, c.rumboGrados)
    }

    @Test
    fun `la estimacion sobre la ruta no pasa del final`() {
        val e = estado(ruta = RUTA_NORTE)
        e.recibir(pos("a", t0, kmh = 72, progresoM = 11_000, lat = latEnRuta(11_000.0)))
        reloj.avanzar(10_000)
        val c = e.coche("a")
        assertEquals(LONGITUD_RUTA_NORTE_M, c.progresoM!!, 1e-6)
        assertEquals(39.7, c.posicion.lat, 1e-6)
    }

    @Test
    fun `una ruta ilegible se ignora y se estima por el rumbo`() {
        val e = estado(ruta = "!!!")
        e.recibir(pos("a", t0, kmh = 72, rumbo = 90, progresoM = 1_000))
        reloj.avanzar(10_000)
        val c = e.coche("a")
        assertTrue(c.estimada)
        assertEquals(200.0, PuntoGeo(39.6, 2.9).distanciaA(c.posicion), 1.0)
    }

    @Test
    fun `pasados 60 segundos se congela fija en el ultimo dato real`() {
        val e = estado(ruta = RUTA_NORTE)
        e.recibir(pos("a", t0, kmh = 72, rumbo = 0, progresoM = 1_000, lat = latEnRuta(1_000.0)))
        reloj.avanzar(EstadoCoches.CONGELADO_MS)
        assertTrue(e.coche("a").estimada)
        reloj.avanzar(1)
        val c = e.coche("a")
        assertTrue(c.congelada)
        assertFalse(c.estimada)
        assertEquals(PuntoGeo(latEnRuta(1_000.0), 2.9), c.posicion)
        assertEquals(1_000.0, c.progresoM!!, 0.0)
        assertEquals(60_001L, c.edadMs)
    }

    @Test
    fun `la edad se mide con la hora de recepcion local, no con la del emisor`() {
        val e = estado()
        // el emisor tiene el reloj una hora adelantado
        e.recibir(pos("a", t0 + 3_600_000, kmh = 0))
        reloj.avanzar(2_000)
        assertFalse(e.coche("a").estimada)
        assertEquals(2_000L, e.coche("a").edadMs)
    }

    @Test
    fun `se ignoran los repetidos y los datos mas viejos`() {
        val e = estado()
        assertTrue(e.recibir(pos("a", t0 + 1_000, lat = 39.61)))
        assertFalse(e.recibir(pos("a", t0 + 1_000, lat = 39.62)))
        assertFalse(e.recibir(pos("a", t0 + 500, lat = 39.63)))
        assertEquals(39.61, e.coche("a").posicion.lat, 0.0)
        assertTrue(e.recibir(pos("a", t0 + 2_000, lat = 39.64)))
        assertEquals(39.64, e.coche("a").posicion.lat, 0.0)
    }

    @Test
    fun `la fila se ordena por progreso sobre la ruta`() {
        val e = estado()
        e.recibir(pos("a", t0, progresoM = 1_000))
        e.recibir(pos("b", t0, progresoM = 2_000))
        e.recibir(pos("c", t0, progresoM = 500))
        val coches = e.coches()
        assertEquals(listOf("b", "a", "c"), coches.map { it.autor })
        assertEquals(listOf(1, 2, 3), coches.map { it.orden })
        assertNull(coches[0].intervaloMs)
    }

    @Test
    fun `el orden usa el progreso mostrado, tambien el estimado`() {
        val e = estado(ruta = RUTA_NORTE)
        e.recibir(pos("b", t0, kmh = 72, progresoM = 900))
        reloj.avanzar(10_000)
        e.recibir(pos("a", t0 + 10_000, kmh = 72, progresoM = 1_000))
        val coches = e.coches()
        assertEquals(listOf("b", "a"), coches.map { it.autor })
        assertEquals(1_100.0, coches[0].progresoM!!, 1e-6)
    }

    @Test
    fun `el intervalo es la diferencia de progreso entre la velocidad media reciente del de detras`() {
        val e = estado()
        e.recibir(pos("a", t0, kmh = 72, progresoM = 1_000))
        e.recibir(pos("b", t0, kmh = 36, progresoM = 780))
        reloj.avanzar(1_000)
        e.recibir(pos("a", t0 + 1_000, kmh = 72, progresoM = 1_000))
        e.recibir(pos("b", t0 + 1_000, kmh = 108, progresoM = 800))
        // 200 m a 72 km/h (media de 36 y 108) = 10 s
        assertEquals(10_000L, e.coche("b").intervaloMs)
        assertNull(e.coche("a").intervaloMs)
    }

    @Test
    fun `el intervalo de cada coche es respecto al que tiene justo delante`() {
        val e = estado()
        e.recibir(pos("a", t0, kmh = 72, progresoM = 1_000))
        e.recibir(pos("b", t0, kmh = 72, progresoM = 800))
        e.recibir(pos("c", t0, kmh = 36, progresoM = 750))
        assertEquals(10_000L, e.coche("b").intervaloMs)
        assertEquals(5_000L, e.coche("c").intervaloMs)
    }

    @Test
    fun `con tiempos de paso en la misma celda el intervalo sale de las horas de entrada`() {
        val e = estado()
        e.recibir(pos("a", t0, kmh = 72, progresoM = 1_000, celda = CeldaParcial("c1", 10_000)))
        e.recibir(pos("b", t0 + 4_000, kmh = 0, progresoM = 800, celda = CeldaParcial("c1", 5_000)))
        // a entró en t0-10 s, b en t0-1 s: 9 s de diferencia, aunque b vaya parado
        assertEquals(9_000L, e.coche("b").intervaloMs)
    }

    @Test
    fun `con celdas distintas o sin tiempos de paso vuelve a la velocidad`() {
        val e = estado()
        e.recibir(pos("a", t0, kmh = 72, progresoM = 1_000, celda = CeldaParcial("c1", 10_000)))
        e.recibir(pos("b", t0, kmh = 72, progresoM = 800, celda = CeldaParcial("c2", 5_000)))
        assertEquals(10_000L, e.coche("b").intervaloMs)
    }

    @Test
    fun `si los tiempos de paso salen negativos se usa la velocidad`() {
        val e = estado()
        e.recibir(pos("a", t0, kmh = 72, progresoM = 1_000, celda = CeldaParcial("c1", 1_000)))
        e.recibir(pos("b", t0, kmh = 72, progresoM = 800, celda = CeldaParcial("c1", 5_000)))
        assertEquals(10_000L, e.coche("b").intervaloMs)
    }

    @Test
    fun `sin intervalo si el de detras va casi parado`() {
        val e = estado()
        e.recibir(pos("a", t0, kmh = 72, progresoM = 1_000))
        e.recibir(pos("b", t0, kmh = 0, progresoM = 800))
        assertNull(e.coche("b").intervaloMs)
        assertEquals(2, e.coche("b").orden)
    }

    @Test
    fun `sin intervalo si alguno de los dos esta congelado`() {
        val e = estado()
        e.recibir(pos("b", t0, kmh = 72, progresoM = 2_000))
        reloj.avanzar(70_000)
        val ahora = t0 + 70_000
        e.recibir(pos("a", ahora, kmh = 72, progresoM = 3_000))
        e.recibir(pos("c", ahora, kmh = 72, progresoM = 1_000))
        assertTrue(e.coche("b").congelada)
        assertNull(e.coche("b").intervaloMs)
        assertNull(e.coche("c").intervaloMs)
        assertEquals(listOf(1, 2, 3), e.coches().map { it.orden })
    }

    @Test
    fun `sin progreso ni orden manual no hay fila ni intervalos`() {
        val e = estado()
        e.recibir(pos("b", t0))
        e.recibir(pos("a", t0))
        val coches = e.coches()
        assertEquals(listOf("a", "b"), coches.map { it.autor })
        assertTrue(coches.all { it.orden == null && it.intervaloMs == null })
    }

    @Test
    fun `en sesion libre manda el orden manual y los no listados van detras`() {
        val e = estado()
        listOf("a", "b", "c", "d").forEach { e.recibir(pos(it, t0)) }
        e.fijarOrden(listOf("c", "fantasma", "a"))
        val coches = e.coches()
        assertEquals(listOf("c", "a", "b", "d"), coches.map { it.autor })
        assertEquals(listOf(1, 2, 3, 4), coches.map { it.orden })
        assertTrue(coches.all { it.intervaloMs == null })
    }

    @Test
    fun `con progreso el orden manual no cuenta`() {
        val e = estado()
        e.recibir(pos("a", t0, progresoM = 100))
        e.recibir(pos("b", t0, progresoM = 200))
        e.fijarOrden(listOf("a", "b"))
        assertEquals(listOf("b", "a"), e.coches().map { it.autor })
    }

    @Test
    fun `el retraso al lider usa la velocidad del coche`() {
        val e = estado(lider = "a")
        e.recibir(pos("a", t0, kmh = 72, progresoM = 10_000))
        e.recibir(pos("b", t0, kmh = 36, progresoM = 4_000))
        assertEquals(600_000L, e.coche("b").retrasoAlLiderMs)
        assertNull(e.coche("a").retrasoAlLiderMs)
    }

    @Test
    fun `parado el coche, el retraso al lider usa la velocidad del lider`() {
        val e = estado(lider = "a")
        e.recibir(pos("a", t0, kmh = 72, progresoM = 10_000))
        e.recibir(pos("b", t0, kmh = 0, progresoM = 4_000))
        assertEquals(300_000L, e.coche("b").retrasoAlLiderMs)
        assertNull(e.coche("b").intervaloMs)
    }

    @Test
    fun `sin velocidad de ninguno no hay retraso`() {
        val e = estado(lider = "a")
        e.recibir(pos("a", t0, kmh = 0, progresoM = 10_000))
        e.recibir(pos("b", t0, kmh = 0, progresoM = 4_000))
        assertNull(e.coche("b").retrasoAlLiderMs)
    }

    @Test
    fun `quitar a un coche lo saca de la fila`() {
        val e = estado()
        e.recibir(pos("a", t0, progresoM = 100))
        e.recibir(pos("b", t0, progresoM = 200))
        e.quitar("b")
        assertEquals(listOf("a"), e.coches().map { it.autor })
        assertEquals(1, e.coche("a").orden)
    }
}
