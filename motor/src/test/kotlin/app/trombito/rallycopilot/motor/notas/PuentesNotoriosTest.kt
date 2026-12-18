package app.trombito.rallycopilot.motor.notas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Criterio de agua por nombre y seguimiento de un puente notorio (longitud mínima de tablero continuo). */
class PuentesNotoriosTest {
    @Test
    fun `los nombres de torrente, riera, rio, barranco o canal cruzan agua`() {
        val nombres =
            listOf(
                "Pont del Torrent de Pareis",
                "Puente sobre el río Segura",
                "Pont de sa Riera",
                "Pont sobre el Riu Mijares",
                "Puente del Barranco Hondo",
                "Pont del Barranc de Biniaraix",
                "Puente del canal",
                "PUENTE SOBRE EL TORRENTE",
            )
        nombres.forEach { assertTrue(it, AguaDePuente.cruzaAgua(it)) }
    }

    @Test
    fun `un nombre sin agua o ausente no cruza agua`() {
        val nombres =
            listOf(
                "Carretera de Sóller",
                "Pont d'Inca",
                "Puente de la Constitución",
                "Puente sobre la vía",
                "Carrer del Rioja",
                "Rioseco",
            )
        nombres.forEach { assertFalse(it, AguaDePuente.cruzaAgua(it)) }
        assertFalse(AguaDePuente.cruzaAgua(null))
        assertFalse(AguaDePuente.cruzaAgua(""))
    }

    @Test
    fun `el tablero avisa al llegar a 40 m desde donde empezo`() {
        val seguimiento = SeguimientoPuente()
        val avisos = (200..260 step 5).mapNotNull { seguimiento.actualizar(it.toDouble(), true, null) }
        assertEquals(1, avisos.size)
        assertEquals(200.0, avisos.single().posicionM, 0.0)
        assertEquals(TipoAviso.PUENTE, avisos.single().tipo)
    }

    @Test
    fun `un tablero corto que se acaba no avisa y el siguiente cuenta desde cero`() {
        val seguimiento = SeguimientoPuente()
        (200..220 step 5).forEach { assertNull(seguimiento.actualizar(it.toDouble(), true, null)) }
        assertNull(seguimiento.actualizar(225.0, false, null))
        (300..320 step 5).forEach { assertNull(seguimiento.actualizar(it.toDouble(), true, null)) }
        assertNull(seguimiento.actualizar(325.0, true, null))
        assertNull(seguimiento.actualizar(330.0, true, null))
        assertEquals(300.0, seguimiento.actualizar(335.0, true, null)?.posicionM)
    }

    @Test
    fun `un nombre de agua avisa en la primera muestra aunque sea corto`() {
        val seguimiento = SeguimientoPuente()
        val aviso = seguimiento.actualizar(100.0, true, "Pont del Torrent")
        assertEquals(100.0, aviso?.posicionM)
        assertNull(seguimiento.actualizar(105.0, true, "Pont del Torrent"))
    }
}
