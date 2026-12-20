package app.trombito.rallycopilot.motor.ruta

import org.junit.Assert.assertEquals
import org.junit.Test

class FactorPersonalTest {
    /** Un viaje por razón real/previsto; el primero es el más antiguo (inicio 1, 2, 3…). */
    private fun viajes(vararg razones: Double) =
        razones.mapIndexed { i, r -> ViajeHistorico(realS = r * 1000.0, previstoS = 1000.0, inicioMs = i + 1L) }

    @Test
    fun `sin historial o con menos de 3 viajes el factor es 1`() {
        assertEquals(1.0, PerfilRitmo.factorDesdeHistorico(emptyList()), 1e-9)
        assertEquals(1.0, PerfilRitmo.factorDesdeHistorico(viajes(1.3, 1.3)), 1e-9)
        assertEquals(1.0, PerfilRitmo().factorPersonal, 1e-9)
    }

    @Test
    fun `es la mediana de real entre previsto`() {
        assertEquals(1.2, PerfilRitmo.factorDesdeHistorico(viajes(1.3, 1.1, 1.2)), 1e-9)
        assertEquals(1.25, PerfilRitmo.factorDesdeHistorico(viajes(1.1, 1.2, 1.3, 1.4)), 1e-9)
    }

    @Test
    fun `solo cuentan los 10 viajes mas recientes`() {
        val antiguos = viajes(*DoubleArray(8) { 0.9 }) // inicios 1..8
        val recientes = (9L..18L).map { ViajeHistorico(1_300.0, 1_000.0, inicioMs = it) } // 10 viajes a 1,3
        assertEquals(1.3, PerfilRitmo.factorDesdeHistorico(antiguos + recientes), 1e-9)
        assertEquals(1.3, PerfilRitmo.factorDesdeHistorico((recientes + antiguos).shuffled()), 1e-9)
    }

    @Test
    fun `descarta paradas largas y bucles (mas del doble de lo previsto o menos de la mitad)`() {
        assertEquals(1.2, PerfilRitmo.factorDesdeHistorico(viajes(1.1, 1.2, 1.2, 1.3, 3.0, 0.3)), 1e-9)
        // Solo quedan 2 utilizables: sin historial suficiente.
        assertEquals(1.0, PerfilRitmo.factorDesdeHistorico(viajes(1.3, 1.3, 2.5, 2.5)), 1e-9)
    }

    @Test
    fun `se acota entre 0,8 y 1,5`() {
        assertEquals(0.8, PerfilRitmo.factorDesdeHistorico(viajes(0.6, 0.7, 0.75)), 1e-9)
        assertEquals(1.5, PerfilRitmo.factorDesdeHistorico(viajes(1.9, 1.8, 2.0)), 1e-9)
        assertEquals(0.9, PerfilRitmo.factorDesdeHistorico(viajes(0.85, 0.9, 0.95)), 1e-9)
    }

    @Test
    fun `ignora viajes sin previsto, con previsto cero o sin tiempo real`() {
        val validos = viajes(1.3, 1.3)
        val ruido = listOf(ViajeHistorico(900.0, null), ViajeHistorico(900.0, 0.0), ViajeHistorico(0.0, 900.0))
        assertEquals(1.0, PerfilRitmo.factorDesdeHistorico(validos + ruido), 1e-9)
        assertEquals(1.3, PerfilRitmo.factorDesdeHistorico(viajes(1.3, 1.3, 1.3) + ruido), 1e-9)
    }

    @Test
    fun `caso real del 19-12 (29 min previstos, 35,5 reales) sube un 22 por ciento`() {
        val real = ViajeHistorico(35.5 * 60, 29.0 * 60, inicioMs = 9)
        val casa = (1L..4L).map { ViajeHistorico(30.0 * 60 * 1.2, 30.0 * 60, inicioMs = it) }
        assertEquals(1.2, PerfilRitmo.factorDesdeHistorico(casa + real), 0.03)
    }
}
