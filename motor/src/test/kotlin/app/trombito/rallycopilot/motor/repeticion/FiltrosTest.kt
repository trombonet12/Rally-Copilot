package app.trombito.rallycopilot.motor.repeticion

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FiltrosTest {
    @Test
    fun `el gaussiano conserva una constante y una recta con extremos fijos`() {
        val recta = DoubleArray(100) { 2.0 * it + 5.0 }
        val suave = Filtros.gaussiano(recta, 4.0, extremosFijos = true)
        for (i in recta.indices) assertEquals(recta[i], suave[i], 1e-6)
        val constante = Filtros.gaussiano(DoubleArray(50) { 7.0 }, 3.0)
        assertTrue(constante.all { abs(it - 7.0) < 1e-9 })
    }

    @Test
    fun `el gaussiano suaviza un escalon sin desfase`() {
        val escalon = DoubleArray(101) { if (it < 50) 0.0 else 1.0 }
        val s = Filtros.gaussiano(escalon, 5.0)
        assertEquals(0.5, s[50], 0.06)
        assertEquals(1.0, s[75], 1e-3)
        assertTrue(s.toList().zipWithNext().all { (a, b) -> b >= a - 1e-12 })
    }

    @Test
    fun `sin sigma o con una muestra devuelve una copia`() {
        val x = doubleArrayOf(1.0, 2.0, 3.0)
        assertTrue(Filtros.gaussiano(x, 0.0).contentEquals(x))
        assertTrue(Filtros.gaussiano(doubleArrayOf(4.0), 3.0).contentEquals(doubleArrayOf(4.0)))
    }

    @Test
    fun `el maximo deslizante anticipa y mantiene`() {
        val x = DoubleArray(21) { if (it == 10) 9.0 else 1.0 }
        val m = Filtros.maximoDeslizante(x, 3)
        for (i in 7..13) assertEquals(9.0, m[i], 0.0)
        assertEquals(1.0, m[6], 0.0)
        assertEquals(1.0, m[14], 0.0)
    }

    @Test
    fun `la cota de Lipschitz nunca baja de la entrada y limita el paso`() {
        val x = DoubleArray(41) { if (it == 20) 30.0 else 5.0 }
        val y = Filtros.cotaLipschitz(x, 2.0)
        assertTrue(x.indices.all { y[it] >= x[it] })
        assertTrue(y.toList().zipWithNext().all { (a, b) -> abs(a - b) <= 2.0 + 1e-9 })
        assertEquals(30.0, y[20], 0.0)
        assertEquals(28.0, y[19], 1e-9)
        assertEquals(28.0, y[21], 1e-9)
    }

    @Test
    fun `limitarPaso acota la velocidad de cambio`() {
        val x = DoubleArray(20) { if (it < 5) 0.0 else 100.0 }
        val y = Filtros.limitarPaso(x, 10.0)
        assertTrue(y.toList().zipWithNext().all { (a, b) -> abs(b - a) <= 10.0 + 1e-9 })
        assertEquals(100.0, y.last(), 0.0)
    }

    @Test
    fun `la curva suave y la mezcla`() {
        assertEquals(0.0, Filtros.suave(-1.0), 0.0)
        assertEquals(1.0, Filtros.suave(2.0), 0.0)
        assertEquals(0.5, Filtros.suave(0.5), 1e-12)
        assertEquals(15.0, Filtros.mezcla(10.0, 20.0, 0.5), 1e-12)
    }
}
