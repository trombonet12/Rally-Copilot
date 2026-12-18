package app.trombito.rallycopilot.data.alertas

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrazasRecientesRoomTest {
    /** Un punto cada ~1,1 m hacia el norte (0,00001°). */
    private fun densa(n: Int) = (0 until n).map { PuntoGeo(39.6 + it * 0.00001, 2.9) }

    @Test
    fun `aligerar deja un punto cada 30 m y conserva el primero y el ultimo`() {
        val puntos = densa(1_000)
        val ligera = TrazasRecientesRoom.aligerar(puntos)
        assertEquals(puntos.first(), ligera.first())
        assertEquals(puntos.last(), ligera.last())
        assertTrue("quedaron ${ligera.size}", ligera.size in 30..40)
        assertTrue(ligera.zipWithNext().dropLast(1).all { (a, b) -> a.distanciaA(b) >= TrazasRecientesRoom.PASO_M })
    }

    @Test
    fun `aligerar no toca una traza de menos de dos puntos`() {
        assertTrue(TrazasRecientesRoom.aligerar(emptyList()).isEmpty())
        assertEquals(densa(1), TrazasRecientesRoom.aligerar(densa(1)))
    }
}
