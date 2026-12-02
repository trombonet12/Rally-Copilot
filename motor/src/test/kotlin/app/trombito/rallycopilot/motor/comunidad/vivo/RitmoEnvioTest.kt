package app.trombito.rallycopilot.motor.comunidad.vivo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RitmoEnvioTest {
    private val ritmo = RitmoEnvio()

    @Test
    fun `la primera muestra siempre se publica`() {
        assertTrue(ritmo.debePublicar(1_000, 0.0, 0.0))
    }

    @Test
    fun `sin cambios se publica cada 3 segundos`() {
        assertTrue(ritmo.debePublicar(0, 90.0, 60.0))
        assertFalse(ritmo.debePublicar(1_000, 90.0, 60.0))
        assertFalse(ritmo.debePublicar(2_000, 90.0, 60.0))
        assertFalse(ritmo.debePublicar(2_999, 90.0, 60.0))
        assertTrue(ritmo.debePublicar(3_000, 90.0, 60.0))
        assertFalse(ritmo.debePublicar(5_999, 90.0, 60.0))
        assertTrue(ritmo.debePublicar(6_000, 90.0, 60.0))
    }

    @Test
    fun `un giro de mas de 25 grados adelanta el envio`() {
        ritmo.debePublicar(0, 0.0, 60.0)
        assertTrue(ritmo.debePublicar(1_500, 26.0, 60.0))
    }

    @Test
    fun `un giro de exactamente 25 grados no lo adelanta`() {
        ritmo.debePublicar(0, 0.0, 60.0)
        assertFalse(ritmo.debePublicar(2_000, 25.0, 60.0))
    }

    @Test
    fun `el giro se mide por el camino corto entre 350 y 10`() {
        ritmo.debePublicar(0, 350.0, 60.0)
        assertFalse(ritmo.debePublicar(2_000, 10.0, 60.0))
        assertTrue(ritmo.debePublicar(2_100, 20.0, 60.0))
    }

    @Test
    fun `un cambio de mas de 15 kmh adelanta el envio, acelerando o frenando`() {
        ritmo.debePublicar(0, 0.0, 60.0)
        assertTrue(ritmo.debePublicar(2_000, 0.0, 75.1))
        assertTrue(ritmo.debePublicar(4_000, 0.0, 60.0))
        assertFalse(ritmo.debePublicar(5_500, 0.0, 75.0))
    }

    @Test
    fun `nunca mas de uno cada 1,5 segundos aunque cambie todo`() {
        ritmo.debePublicar(0, 0.0, 0.0)
        assertFalse(ritmo.debePublicar(1_000, 180.0, 120.0))
        assertFalse(ritmo.debePublicar(1_499, 180.0, 120.0))
        assertTrue(ritmo.debePublicar(1_500, 180.0, 120.0))
    }

    @Test
    fun `la referencia es el ultimo envio, no la ultima muestra`() {
        ritmo.debePublicar(0, 0.0, 60.0)
        assertFalse(ritmo.debePublicar(1_600, 20.0, 60.0))
        assertTrue(ritmo.debePublicar(1_700, 30.0, 60.0))
        // ahora la referencia es 30: 50 está a 20 grados
        assertFalse(ritmo.debePublicar(3_300, 50.0, 60.0))
    }

    @Test
    fun `una muestra que no se publica no cambia la referencia de velocidad`() {
        ritmo.debePublicar(0, 0.0, 60.0)
        assertFalse(ritmo.debePublicar(1_000, 0.0, 100.0))
        assertTrue(ritmo.debePublicar(2_000, 0.0, 76.0))
    }

    @Test
    fun `si el reloj retrocede se publica y se vuelve a empezar`() {
        ritmo.debePublicar(10_000, 0.0, 60.0)
        assertTrue(ritmo.debePublicar(5_000, 0.0, 60.0))
        assertFalse(ritmo.debePublicar(6_000, 0.0, 60.0))
    }

    @Test
    fun `reiniciar fuerza el siguiente envio`() {
        ritmo.debePublicar(0, 0.0, 60.0)
        ritmo.reiniciar()
        assertTrue(ritmo.debePublicar(100, 0.0, 60.0))
    }
}
