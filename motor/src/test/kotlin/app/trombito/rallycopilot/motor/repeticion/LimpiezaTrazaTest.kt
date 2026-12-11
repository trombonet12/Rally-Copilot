package app.trombito.rallycopilot.motor.repeticion

import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LimpiezaTrazaTest {
    private val viaje = viajeSerpenteante()
    private val puntos = viaje.datos.puntos
    private val largo = largoOriginalM(puntos)

    private fun limpiar(opciones: OpcionesRepeticion = OpcionesRepeticion()) =
        LimpiezaTraza.limpiar(puntos, opciones)?.ruta

    @Test
    fun `sin recorte la ruta cubre toda la traza original`() {
        val r = assertNotNull(limpiar())
        assertTrue(r.largoM in largo * 0.9..largo * 1.001, "largo ${r.largoM} frente a $largo")
        assertEquals(puntos.first().tiempoMs.toDouble(), r.tiempoMs.first(), 1.0)
        assertEquals(puntos.last().tiempoMs.toDouble(), r.tiempoMs.last(), 1.0)
    }

    @Test
    fun `el remuestreo es uniforme a unos 5 m`() {
        val r = assertNotNull(limpiar())
        assertEquals(PASO_RUTA_M, r.pasoM, 0.3)
        val pasos = (1 until r.n).map { hypot(r.x[it] - r.x[it - 1], r.y[it] - r.y[it - 1]) }
        assertTrue(pasos.all { it in 3.0..6.0 }, "pasos fuera de rango: ${pasos.minOrNull()}..${pasos.maxOrNull()}")
        assertTrue(
            r.s
                .toList()
                .zipWithNext()
                .all { (a, b) -> b > a },
        )
    }

    @Test
    fun `las paradas no dejan muestras y el tiempo avanza de golpe`() {
        val r = assertNotNull(limpiar())
        val saltos = (1 until r.n).map { r.tiempoMs[it] - r.tiempoMs[it - 1] }
        assertTrue(
            r.tiempoMs
                .toList()
                .zipWithNext()
                .all { (a, b) -> b >= a },
        )
        assertTrue(saltos.max() > 5_000.0, "la parada de 30 s debe verse como un salto de reloj")
    }

    @Test
    fun `el recorte de inicio y fin se cumple`() {
        val recorte = OpcionesRepeticion(recorteInicioM = 800.0, recorteFinM = 1_200.0)
        val r = assertNotNull(limpiar(recorte))
        val esperado = largo - 800.0 - 1_200.0
        assertTrue(r.largoM in esperado * 0.9..esperado * 1.01, "largo ${r.largoM}, esperado ~$esperado")
        val proy = r.proyeccion
        val arcos = arcosOriginales(proy)
        val inicio = arcos[indiceMasCercano(proy, r.x.first(), r.y.first())]
        val fin = arcos[indiceMasCercano(proy, r.x.last(), r.y.last())]
        assertTrue(inicio >= 800.0 - 20.0, "el inicio queda a $inicio m de la salida")
        assertTrue(fin <= largo - 1_200.0 + 20.0, "el final queda a ${largo - fin} m de la meta")
    }

    private fun arcosOriginales(proy: ProyeccionPlana): List<Double> {
        val arcos = mutableListOf(0.0)
        for (i in 1 until puntos.size) {
            val dx = proy.xDeLon(puntos[i].lon) - proy.xDeLon(puntos[i - 1].lon)
            val dy = proy.yDeLat(puntos[i].lat) - proy.yDeLat(puntos[i - 1].lat)
            arcos += arcos.last() + hypot(dx, dy)
        }
        return arcos
    }

    private fun indiceMasCercano(
        proy: ProyeccionPlana,
        x: Double,
        y: Double,
    ): Int = puntos.indices.minBy { hypot(proy.xDeLon(puntos[it].lon) - x, proy.yDeLat(puntos[it].lat) - y) }

    @Test
    fun `una zona privada quita sus puntos y se queda el trozo mas largo`() {
        val centro = puntos[puntos.size * 2 / 10]
        val zona = ZonaPrivada(centro.lat, centro.lon, 300.0)
        val r = assertNotNull(limpiar(OpcionesRepeticion(zonasPrivadas = listOf(zona))))
        val proy = r.proyeccion
        val cx = proy.xDeLon(centro.lon)
        val cy = proy.yDeLat(centro.lat)
        val minima = (0 until r.n).minOf { hypot(r.x[it] - cx, r.y[it] - cy) }
        assertTrue(minima >= 300.0, "la ruta se acerca a ${minima.toInt()} m del centro de la zona")
        assertTrue(r.largoM < largo * 0.9)
    }

    @Test
    fun `sin traza utilizable no hay ruta`() {
        assertNull(LimpiezaTraza.limpiar(emptyList(), OpcionesRepeticion()))
        assertNull(LimpiezaTraza.limpiar(puntos.take(1), OpcionesRepeticion()))
        assertNull(limpiar(OpcionesRepeticion(recorteInicioM = largo)))
        assertNull(limpiar(OpcionesRepeticion(recorteInicioM = largo / 2, recorteFinM = largo / 2)))
        val c = puntos[puntos.size / 2]
        assertNull(limpiar(OpcionesRepeticion(zonasPrivadas = listOf(ZonaPrivada(c.lat, c.lon, 100_000.0)))))
        val quieto = List(20) { PuntoViaje(39.8, 2.85, it * 1_000L, 0.0) }
        assertNull(LimpiezaTraza.limpiar(quieto, OpcionesRepeticion()))
    }

    @Test
    fun `los puntos desordenados o con coordenadas invalidas no rompen la limpieza`() {
        val mezclado = puntos.reversed() + PuntoViaje(95.0, 2.0, 5L, 1.0) + PuntoViaje(39.8, 200.0, 6L, 1.0)
        val r = assertNotNull(LimpiezaTraza.limpiar(mezclado, OpcionesRepeticion())).ruta
        assertTrue(
            r.tiempoMs
                .toList()
                .zipWithNext()
                .all { (a, b) -> b >= a },
        )
        assertEquals(assertNotNull(limpiar()).largoM, r.largoM, 1e-6)
    }

    @Test
    fun `la ruta empieza donde empieza la traza`() {
        val r = assertNotNull(limpiar())
        val inicio = r.proyeccion.aPunto(r.x.first(), r.y.first())
        assertTrue(abs(inicio.lat - puntos.first().lat) < 1e-3)
        assertTrue(PuntoGeo(inicio.lat, inicio.lon).distanciaA(PuntoGeo(puntos.first().lat, puntos.first().lon)) < 20.0)
    }
}
