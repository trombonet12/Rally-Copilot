package app.trombito.rallycopilot.data.repeticion

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import app.trombito.rallycopilot.motor.repeticion.ZonaPrivada
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RutaAproximadaTest {
    private val ruta = List(201) { PuntoGeo(39.8 + it * 10.0 / 111_320.0, 2.8) } // 2 km al norte, un punto cada 10 m

    @Test
    fun `el recorte quita metros al principio y al final`() {
        val r = RutaAproximada.recortada(ruta, OpcionesRepeticion(recorteInicioM = 500.0, recorteFinM = 300.0))
        assertEquals(1_200.0, RutaAproximada.longitudM(r), 25.0)
    }

    @Test
    fun `una zona privada quita lo que cae dentro con su margen`() {
        val zona = ZonaPrivada(39.8 + 1_000.0 / 111_320.0, 2.8, 200.0)
        val r = RutaAproximada.recortada(ruta, OpcionesRepeticion(zonasPrivadas = listOf(zona)))
        assertTrue(r.none { PuntoGeo(zona.lat, zona.lon).distanciaA(it) < 200.0 })
        assertTrue(r.size < ruta.size)
    }

    @Test
    fun `recortar todo deja la ruta vacia`() {
        assertTrue(
            RutaAproximada
                .recortada(
                    ruta,
                    OpcionesRepeticion(recorteInicioM = 1_500.0, recorteFinM = 1_500.0),
                ).isEmpty(),
        )
    }

    @Test
    fun `la muestra espacia los puntos y conserva los extremos`() {
        val m = RutaAproximada.muestreada(ruta)
        assertEquals(ruta.first(), m.first())
        assertEquals(ruta.last(), m.last())
        assertTrue(m.size < ruta.size)
    }
}
