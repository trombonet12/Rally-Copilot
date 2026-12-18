package app.trombito.rallycopilot.motor.repeticion

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RepartoTiempoTest {
    private val distancias = DoubleArray(401) { it * 5.0 }

    private fun reparto(
        duracion: Double = 50.0,
        peso: (Int) -> Double = { 1.0 },
    ) = RepartoTiempo.crear(distancias, DoubleArray(distancias.size) { peso(it) }, duracion)

    @Test
    fun `s de tau es estrictamente creciente`() {
        val r = reparto { if (it in 100..200) 20.0 else 1.0 }
        val s = (0..1_000).map { r.distanciaEn(it * 0.05) }
        assertTrue(s.zipWithNext().all { (a, b) -> b > a }, "s(tau) debe crecer siempre")
    }

    @Test
    fun `la duracion sale exacta y cubre toda la ruta`() {
        for (d in listOf(30.0, 49.0, 60.0, 120.0)) {
            val r = reparto(d) { 1.0 + it % 7 }
            assertEquals(0.0, r.distanciaEn(0.0), 1e-9)
            assertEquals(r.largoM, r.distanciaEn(d), 1e-9)
            assertEquals(d, r.tiempoEn(r.largoM), 1e-9)
            assertEquals(d, r.duracionS, 0.0)
        }
    }

    @Test
    fun `tiempoEn es la inversa de distanciaEn`() {
        val r = reparto { 1.0 + it % 5 }
        for (tau in listOf(0.0, 3.3, 12.5, 25.0, 49.9)) {
            assertEquals(tau, r.tiempoEn(r.distanciaEn(tau)), 1e-6)
        }
    }

    @Test
    fun `fuera de rango se acota`() {
        val r = reparto()
        assertEquals(0.0, r.distanciaEn(-5.0), 0.0)
        assertEquals(r.largoM, r.distanciaEn(500.0), 1e-9)
        assertEquals(0.0, r.tiempoEn(-1.0), 0.0)
        assertEquals(50.0, r.tiempoEn(1e9), 1e-9)
    }

    @Test
    fun `mas peso es mas tiempo de video por metro`() {
        val r = reparto { if (it in 100..200) 20.0 else 1.0 }
        val lento = r.tiempoEn(1_000.0) - r.tiempoEn(500.0)
        val rapido = r.tiempoEn(1_900.0) - r.tiempoEn(1_400.0)
        assertTrue(lento > 5 * rapido, "la zona pesada debe ir mucho mas despacio: $lento frente a $rapido")
    }

    @Test
    fun `entradas invalidas se rechazan`() {
        assertFailsWith<IllegalArgumentException> { reparto { 0.0 } }
        assertFailsWith<IllegalArgumentException> { reparto(0.0) }
        val igual = doubleArrayOf(0.0, 0.0)
        assertFailsWith<IllegalArgumentException> { RepartoTiempo.crear(igual, doubleArrayOf(1.0, 1.0), 5.0) }
        assertFailsWith<IllegalArgumentException> { RepartoTiempo.crear(doubleArrayOf(0.0), doubleArrayOf(1.0), 5.0) }
    }
}
