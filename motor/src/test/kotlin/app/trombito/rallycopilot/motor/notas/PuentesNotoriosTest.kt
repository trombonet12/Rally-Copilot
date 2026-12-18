package app.trombito.rallycopilot.motor.notas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Seguimiento de un puente notorio (longitud mínima de tablero continuo). */
class PuentesNotoriosTest {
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
    fun `una via marcada como cruce de agua avisa en la primera muestra aunque sea corta`() {
        val seguimiento = SeguimientoPuente()
        val aviso = seguimiento.actualizar(100.0, true, true)
        assertEquals(100.0, aviso?.posicionM)
        assertNull(seguimiento.actualizar(105.0, true, true))
    }

    @Test
    fun `una via que no cruza agua o sin dato solo avisa por longitud`() {
        listOf(false, null).forEach { dato ->
            val seguimiento = SeguimientoPuente()
            (200..220 step 5).forEach { assertNull(seguimiento.actualizar(it.toDouble(), true, dato)) }
        }
    }
}
