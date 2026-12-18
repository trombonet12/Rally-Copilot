package app.trombito.rallycopilot.motor.fuerzas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculadorFuerzasTest {
    // Sin suavizado para comprobar la física; el suavizado se prueba aparte.
    private val calculador = CalculadorFuerzas(suavizado = 1.0)

    private fun CalculadorFuerzas.dos(
        v0: Double,
        v1: Double,
        rumbo0: Double? = 90.0,
        rumbo1: Double? = 90.0,
        dtMs: Long = 1_000,
    ): MuestraG? {
        actualizar(10_000, v0, rumbo0)
        return actualizar(10_000 + dtMs, v1, rumbo1)
    }

    @Test
    fun `la primera fijacion solo da referencia`() {
        assertNull(calculador.actualizar(0, 20.0, 90.0))
    }

    @Test
    fun `frenar da longitudinal negativa`() {
        val m = checkNotNull(calculador.dos(20.0, 15.0))

        assertEquals(-5.0 / 9.81, m.longitudinalG.toDouble(), 1e-4)
        assertEquals(0.0, m.lateralG.toDouble(), 1e-6)
        assertEquals(11_000L, m.tiempoMs)
    }

    @Test
    fun `acelerar da longitudinal positiva`() {
        val m = checkNotNull(calculador.dos(10.0, 12.0, dtMs = 2_000))

        assertEquals(1.0 / 9.81, m.longitudinalG.toDouble(), 1e-4)
    }

    @Test
    fun `una curva a la izquierda da lateral positiva y a la derecha negativa`() {
        // 20 m/s girando 10 grados en 1 s: v · ω = 20 · 0,1745 = 3,49 m/s² = 0,356 g.
        val izquierda = checkNotNull(calculador.dos(20.0, 20.0, rumbo0 = 90.0, rumbo1 = 80.0))
        val derecha = checkNotNull(CalculadorFuerzas(1.0).dos(20.0, 20.0, rumbo0 = 90.0, rumbo1 = 100.0))

        assertEquals(0.3558, izquierda.lateralG.toDouble(), 1e-3)
        assertEquals(-0.3558, derecha.lateralG.toDouble(), 1e-3)
    }

    @Test
    fun `el giro cruza el norte por el camino corto`() {
        // De 355 a 5 grados son +10 (derecha), no -350.
        val m = checkNotNull(calculador.dos(20.0, 20.0, rumbo0 = 355.0, rumbo1 = 5.0))

        assertEquals(-0.3558, m.lateralG.toDouble(), 1e-3)
    }

    @Test
    fun `con poca velocidad la lateral es cero`() {
        val m = checkNotNull(calculador.dos(1.5, 1.9, rumbo0 = 0.0, rumbo1 = 90.0))

        assertEquals(0.0, m.lateralG.toDouble(), 0.0)
    }

    @Test
    fun `sin rumbo la lateral es cero pero la longitudinal se calcula`() {
        val m = checkNotNull(calculador.dos(20.0, 18.0, rumbo0 = null, rumbo1 = 80.0))

        assertEquals(0.0, m.lateralG.toDouble(), 0.0)
        assertTrue(m.longitudinalG < 0f)
    }

    @Test
    fun `el suavizado es una media movil exponencial`() {
        val suave = CalculadorFuerzas(suavizado = 0.5)
        suave.actualizar(0, 20.0, null)
        val primera = checkNotNull(suave.actualizar(1_000, 15.0, null)) // cruda -0,5097: la primera pasa entera
        val segunda = checkNotNull(suave.actualizar(2_000, 15.0, null)) // cruda 0: queda a medio camino

        assertEquals(-5.0 / 9.81, primera.longitudinalG.toDouble(), 1e-4)
        assertEquals(-2.5 / 9.81, segunda.longitudinalG.toDouble(), 1e-4)
    }

    @Test
    fun `un salto del gps se descarta y se vuelve a anclar`() {
        calculador.actualizar(0, 10.0, 90.0)

        assertNull(calculador.actualizar(1_000, 40.0, 90.0)) // 30 m/s² = 3 g
        val siguiente = checkNotNull(calculador.actualizar(2_000, 41.0, 90.0))
        assertEquals(1.0 / 9.81, siguiente.longitudinalG.toDouble(), 1e-4)
    }

    @Test
    fun `un giro imposible tambien es un salto`() {
        calculador.actualizar(0, 20.0, 0.0)

        assertNull(calculador.actualizar(1_000, 20.0, 170.0))
    }

    @Test
    fun `intervalos cortos se acumulan con el siguiente`() {
        calculador.actualizar(0, 20.0, 90.0)

        assertNull(calculador.actualizar(300, 19.0, 90.0))
        val m = checkNotNull(calculador.actualizar(1_000, 18.0, 90.0))
        assertEquals(-2.0 / 9.81, m.longitudinalG.toDouble(), 1e-4)
    }

    @Test
    fun `un instante repetido o hacia atras no calcula`() {
        calculador.actualizar(5_000, 20.0, 90.0)

        assertNull(calculador.actualizar(5_000, 10.0, 90.0))
        assertNull(calculador.actualizar(4_000, 10.0, 90.0))
    }

    @Test
    fun `un hueco largo reinicia sin calcular`() {
        calculador.actualizar(0, 20.0, 90.0)

        assertNull(calculador.actualizar(10_000, 5.0, 90.0))
        assertNotNull(calculador.actualizar(11_000, 6.0, 90.0))
    }

    @Test
    fun `una velocidad ausente o invalida reinicia`() {
        calculador.actualizar(0, 20.0, 90.0)

        assertNull(calculador.actualizar(1_000, null, 90.0))
        assertNull(calculador.actualizar(2_000, 18.0, 90.0)) // vuelve a empezar: solo referencia
        calculador.actualizar(3_000, 18.0, 90.0)
        assertNull(calculador.actualizar(4_000, Double.NaN, 90.0))
        assertNull(calculador.actualizar(5_000, -1.0, 90.0))
    }

    @Test
    fun `reiniciar olvida la referencia`() {
        calculador.actualizar(0, 20.0, 90.0)
        calculador.reiniciar()

        assertNull(calculador.actualizar(1_000, 10.0, 90.0))
    }

    @Test
    fun `reiniciar olvida tambien el suavizado del viaje anterior`() {
        val suave = CalculadorFuerzas(suavizado = 0.5)
        suave.actualizar(0, 20.0, 90.0)
        suave.actualizar(1_000, 15.0, 80.0) // deja residuo en las dos fuerzas: -0,51 g y +0,31 g
        suave.reiniciar()

        suave.actualizar(10_000, 20.0, 90.0)
        val recto = checkNotNull(suave.actualizar(11_000, 20.0, 90.0)) // cruda 0 en ambos ejes

        // Con el residuo arrastrado saldria la mitad del anterior; sin el, es la lectura limpia.
        assertEquals(0.0, recto.longitudinalG.toDouble(), 1e-9)
        assertEquals(0.0, recto.lateralG.toDouble(), 1e-9)
    }

    @Test
    fun `sin reiniciar el suavizado si arrastra lo anterior`() {
        val suave = CalculadorFuerzas(suavizado = 0.5)
        suave.actualizar(0, 20.0, 90.0)
        suave.actualizar(1_000, 15.0, 90.0)

        val siguiente = checkNotNull(suave.actualizar(2_000, 15.0, 90.0))

        assertEquals(-2.5 / 9.81, siguiente.longitudinalG.toDouble(), 1e-4)
    }
}
