package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.PosicionFantasma
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La velocidad de un fantasma sale de los metros que avanza su pasada entre dos muestras y el tiempo que pasa. */
class EstimadorVelocidadFantasmaTest {
    private val estimador = EstimadorVelocidadFantasma()

    @Test
    fun `la primera muestra no da velocidad y la segunda si`() {
        assertNull(estimador.registrar("RECORD", 1_000.0, 0L))
        // 10 m en 1 s = 36 km/h.
        assertEquals(36.0, estimador.registrar("RECORD", 1_010.0, 1_000L)!!, 1e-9)
    }

    @Test
    fun `la velocidad se suaviza a medias con la anterior`() {
        estimador.registrar("RECORD", 0.0, 0L)
        assertEquals(36.0, estimador.registrar("RECORD", 10.0, 1_000L)!!, 1e-9)
        // Ahora 20 m en 1 s (72 km/h): la mitad del camino entre 36 y 72.
        assertEquals(54.0, estimador.registrar("RECORD", 30.0, 2_000L)!!, 1e-9)
    }

    @Test
    fun `cada fantasma lleva su propia cuenta`() {
        estimador.registrar("RECORD", 0.0, 0L)
        estimador.registrar("MEDIA", 0.0, 0L)
        assertEquals(36.0, estimador.registrar("RECORD", 10.0, 1_000L)!!, 1e-9)
        assertEquals(18.0, estimador.registrar("MEDIA", 5.0, 1_000L)!!, 1e-9)
    }

    @Test
    fun `dos llamadas casi a la vez no son una muestra nueva`() {
        estimador.registrar("RECORD", 0.0, 0L)
        val primera = estimador.registrar("RECORD", 10.0, 1_000L)
        // Un cambio de bocadillo vuelve a llamar con la misma posición al instante: conserva la velocidad.
        assertEquals(primera, estimador.registrar("RECORD", 10.0, 1_100L))
        assertEquals(primera, estimador.registrar("RECORD", 10.0, 1_399L))
    }

    @Test
    fun `un retroceso o un hueco largo reinician la estimacion`() {
        estimador.registrar("RECORD", 100.0, 0L)
        estimador.registrar("RECORD", 110.0, 1_000L)
        // Otra pasada o un salto atrás en el tramo: no hay velocidad hasta la siguiente muestra.
        assertNull(estimador.registrar("RECORD", 20.0, 2_000L))
        assertNotNull(estimador.registrar("RECORD", 30.0, 3_000L))
        // Más de 5 s sin muestras (la app estuvo en segundo plano): también reinicia.
        assertNull(estimador.registrar("RECORD", 40.0, 9_000L))
    }

    @Test
    fun `un fantasma parado da cero y los que desaparecen se olvidan`() {
        estimador.registrar("RECORD", 50.0, 0L)
        assertEquals(0.0, estimador.registrar("RECORD", 50.0, 1_000L)!!, 1e-9)
        estimador.conservar(emptySet())
        assertNull(estimador.registrar("RECORD", 60.0, 2_000L))
        estimador.reiniciar()
        assertTrue(estimador.registrar("RECORD", 70.0, 3_000L) == null)
    }

    // --- VelocidadesFantasmas: una muestra solo cuando avanzan los fantasmas -------------------------------------

    private fun record(distanciaM: Double) =
        FantasmaEnCurso(TipoFantasma.RECORD, PosicionFantasma(PuntoGeo(39.7, 2.9), 90.0, distanciaM))

    @Test
    fun `la misma lista de fantasmas no es una muestra nueva y la velocidad no parpadea`() {
        var ahora = 0L
        val velocidades = VelocidadesFantasmas { ahora }
        val clave = claveFantasma(record(0.0))
        assertNull(velocidades.de(listOf(record(0.0)))[clave])
        ahora = 1_000L
        assertEquals(36.0, velocidades.de(listOf(record(10.0)))[clave]!!, 1e-9)
        // Cambia solo el jugador (otra fijación, 1,2 s después): los fantasmas son los mismos, misma velocidad.
        ahora = 2_200L
        assertEquals(36.0, velocidades.de(listOf(record(10.0)))[clave]!!, 1e-9)
        ahora = 2_900L
        assertEquals(36.0, velocidades.de(listOf(record(10.0)))[clave]!!, 1e-9)
    }
}
