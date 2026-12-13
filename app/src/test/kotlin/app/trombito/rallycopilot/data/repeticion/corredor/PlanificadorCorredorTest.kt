package app.trombito.rallycopilot.data.repeticion.corredor

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanificadorCorredorTest {
    private val ruta = listOf(PuntoGeo(39.77, 2.70), PuntoGeo(39.78, 2.72), PuntoGeo(39.80, 2.75))

    @Test
    fun `con paquete de satelite solo hace falta el detalle z18`() {
        val plan = PlanificadorCorredor.planificar(ruta, hayPaqueteSatelite = true) { false }
        assertFalse(plan.vacio)
        assertEquals(setOf(18), plan.faltantes.map { it.z }.toSet())
    }

    @Test
    fun `sin paquete se pide la piramide de cuatro niveles`() {
        val plan = PlanificadorCorredor.planificar(ruta, hayPaqueteSatelite = false) { false }
        assertEquals(setOf(12, 14, 16, 18), plan.faltantes.map { it.z }.toSet())
        assertTrue(plan.bytesEstimados > 0)
    }

    @Test
    fun `lo ya resuelto no se vuelve a pedir`() {
        val todo = PlanificadorCorredor.planificar(ruta, hayPaqueteSatelite = false) { false }
        val resueltas = todo.faltantes.toSet()
        val resto = PlanificadorCorredor.planificar(ruta, hayPaqueteSatelite = false) { it in resueltas }
        assertTrue(resto.vacio)
        assertEquals(0L, resto.bytesEstimados)
    }

    @Test
    fun `el plan sale ordenado por zoom`() {
        val plan = PlanificadorCorredor.planificar(ruta, hayPaqueteSatelite = false) { false }
        assertEquals(plan.faltantes.map { it.z }.sorted(), plan.faltantes.map { it.z })
    }

    @Test
    fun `los momentos destacados piden z19 en circulos de 300 m y el resto no cambia`() {
        val destacados = listOf(PuntoGeo(39.78, 2.72), PuntoGeo(39.80, 2.75))
        val sin = PlanificadorCorredor.planificar(ruta, hayPaqueteSatelite = true) { false }
        val con = PlanificadorCorredor.planificar(ruta, hayPaqueteSatelite = true, destacados = destacados) { false }
        assertEquals(setOf(18, 19), con.faltantes.map { it.z }.toSet())
        assertEquals(sin.faltantes.size, con.faltantes.count { it.z == 18 })
        val z19 = con.faltantes.count { it.z == 19 }
        assertTrue("z19: $z19", z19 in 100..400)
        assertEquals(z19, con.porZoom[19])
        assertTrue(con.bytesEstimados > sin.bytesEstimados)
        assertEquals(con.faltantes.map { it.z }.sorted(), con.faltantes.map { it.z })
        val resueltas = con.faltantes.toSet()
        assertTrue(PlanificadorCorredor.planificar(ruta, true, destacados) { it in resueltas }.vacio)
    }
}
