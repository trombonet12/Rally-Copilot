package app.trombito.rallycopilot.data.repeticion.rotulos

import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.tramos.formatearDelta
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * El búfer de texto de los rótulos (que evita crear `String` por fotograma) debe escribir lo mismo que el formato de
 * la interfaz (`FormatoEs.tiempo` y `formatearDelta`): el vídeo y la conducción enseñan las mismas cifras.
 */
class ParidadFormatoRotulosTest {
    private val b = BufferTexto()

    private val tiempos =
        listOf(0L, 49L, 50L, 99L, 100L, 5_399L, 59_999L, 60_000L, 402_350L, 3_599_999L, 3_600_000L, 7_199_999L, -5L)

    private val deltas = listOf(0L, 40L, 49L, 50L, 51L, 149L, 150L, 3_100L, 59_949L, 59_950L, 65_300L, 599_949L)

    @Test
    fun `el crono coincide con FormatoEs con y sin decimas`() {
        for (ms in tiempos) {
            assertEquals("$ms ms", FormatoEs.tiempo(ms), b.limpiar().tiempo(ms).toString())
            assertEquals("$ms ms sin decimas", FormatoEs.tiempo(ms, false), b.limpiar().tiempo(ms, false).toString())
        }
    }

    @Test
    fun `el delta coincide con formatearDelta en los dos signos`() {
        for (ms in deltas) {
            assertEquals("+$ms ms", formatearDelta(ms), b.limpiar().delta(ms).toString())
            assertEquals("-$ms ms", formatearDelta(-ms), b.limpiar().delta(-ms).toString())
        }
    }
}
