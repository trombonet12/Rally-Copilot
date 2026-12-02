package app.trombito.rallycopilot.motor.rejilla

import app.trombito.rallycopilot.motor.tramos.MarcaTiempo
import app.trombito.rallycopilot.motor.tramos.Pasada
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PuestoProvisionalCeldaTest {
    /** Curva lineal de [largoM] metros que se hace en [totalMs]. */
    private fun curva(
        autor: String,
        totalMs: Long,
        largoM: Double = 2000.0,
    ) = CurvaRival(autor, Pasada("celda", listOf(MarcaTiempo(0.0, 0), MarcaTiempo(largoM, totalMs)), totalMs))

    private val rapido = curva("a".repeat(16), 80_000) // 40 ms/m
    private val lento = curva("b".repeat(16), 120_000) // 60 ms/m

    @Test
    fun `un rival mas rapido en ese punto me deja segundo y con la diferencia al lider`() {
        // A 500 m el rapido pasó a 20 s y el lento a 30 s; yo llevo 25 s.
        val puesto = PuestoProvisionalCelda.calcular(500.0, 25_000, listOf(rapido, lento))

        assertEquals(2, puesto?.puesto)
        assertEquals(3, puesto?.participantes)
        assertEquals(rapido.autor, puesto?.liderAutor)
        assertEquals(5_000L, puesto?.diferenciaLiderMs)
    }

    @Test
    fun `si voy mas rapido que todos soy primero y la diferencia es negativa`() {
        val puesto = PuestoProvisionalCelda.calcular(500.0, 15_000, listOf(rapido, lento))

        assertEquals(1, puesto?.puesto)
        assertEquals(-5_000L, puesto?.diferenciaLiderMs)
    }

    @Test
    fun `si voy mas lento que todos soy ultimo`() {
        val puesto = PuestoProvisionalCelda.calcular(1000.0, 70_000, listOf(rapido, lento))

        assertEquals(3, puesto?.puesto)
        assertEquals(3, puesto?.participantes)
        assertEquals(30_000L, puesto?.diferenciaLiderMs)
    }

    @Test
    fun `un empate de tiempo no cuenta como ir detras`() {
        val puesto = PuestoProvisionalCelda.calcular(500.0, 20_000, listOf(rapido))

        assertEquals(1, puesto?.puesto)
        assertEquals(0L, puesto?.diferenciaLiderMs)
    }

    @Test
    fun `sin rivales o muy cerca de la salida no hay puesto`() {
        assertNull(PuestoProvisionalCelda.calcular(500.0, 25_000, emptyList()))
        assertNull(PuestoProvisionalCelda.calcular(50.0, 2_500, listOf(rapido, lento)))
        assertNull(PuestoProvisionalCelda.calcular(Double.NaN, 2_500, listOf(rapido)))
    }

    @Test
    fun `una curva que no llega a esa distancia se acota a su final y un autor repetido cuenta una vez`() {
        val corta = curva("c".repeat(16), 30_000, largoM = 600.0)
        val puesto = PuestoProvisionalCelda.calcular(900.0, 40_000, listOf(corta, corta, lento))

        // La corta, acotada a sus 600 m, marca 30 s: me saca 10 s; el lento a 900 m va a 54 s.
        assertEquals(2, puesto?.puesto)
        assertEquals(3, puesto?.participantes)
        assertEquals(10_000L, puesto?.diferenciaLiderMs)
    }
}
