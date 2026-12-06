package app.trombito.rallycopilot.motor.comunidad.vivo

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeguimientoLiderTest {
    private val reloj = RelojFalso()
    private val seguimiento = SeguimientoLider(reloj::invoke)
    private val origen = PuntoGeo(39.6, 2.9)

    /** Un punto a [metros] al norte de [origen]. */
    private fun alNorte(metros: Double) = PuntoGeo(39.6 + metros / METROS_POR_GRADO, 2.9)

    @Test
    fun `la primera vez siempre se calcula`() {
        assertTrue(seguimiento.debeRecalcular(origen))
    }

    @Test
    fun `no se recalcula antes del minimo aunque el lider se aleje mucho`() {
        seguimiento.registrar(origen)
        reloj.avanzar(SeguimientoLider.MINIMO_MS - 1)
        assertFalse(seguimiento.debeRecalcular(alNorte(2_000.0)))
    }

    @Test
    fun `si el lider se aleja mas de 300 m de la ruta calculada se recalcula pasado el minimo`() {
        seguimiento.registrar(origen)
        reloj.avanzar(SeguimientoLider.MINIMO_MS)
        assertTrue(seguimiento.debeRecalcular(alNorte(350.0)))
    }

    @Test
    fun `si se ha movido poco no se recalcula antes del periodo`() {
        seguimiento.registrar(origen)
        reloj.avanzar(SeguimientoLider.PERIODO_MS - 1)
        assertFalse(seguimiento.debeRecalcular(alNorte(250.0)))
    }

    @Test
    fun `al cumplirse el periodo se recalcula si el lider se ha movido`() {
        seguimiento.registrar(origen)
        reloj.avanzar(SeguimientoLider.PERIODO_MS)
        assertTrue(seguimiento.debeRecalcular(alNorte(100.0)))
    }

    @Test
    fun `con el lider parado no se recalcula nunca`() {
        seguimiento.registrar(origen)
        reloj.avanzar(10 * SeguimientoLider.PERIODO_MS)
        assertFalse(seguimiento.debeRecalcular(alNorte(5.0)))
    }

    @Test
    fun `registrar reinicia la cuenta del tiempo`() {
        seguimiento.registrar(origen)
        reloj.avanzar(SeguimientoLider.PERIODO_MS)
        seguimiento.registrar(alNorte(100.0))
        reloj.avanzar(SeguimientoLider.MINIMO_MS - 1)
        assertFalse(seguimiento.debeRecalcular(alNorte(1_000.0)))
    }

    @Test
    fun `tras reiniciar se vuelve a calcular en cuanto hay posicion`() {
        seguimiento.registrar(origen)
        seguimiento.reiniciar()
        assertTrue(seguimiento.debeRecalcular(origen))
    }
}
