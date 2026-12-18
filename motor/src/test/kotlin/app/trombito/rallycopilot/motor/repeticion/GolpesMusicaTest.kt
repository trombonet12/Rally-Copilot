package app.trombito.rallycopilot.motor.repeticion

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class GolpesMusicaTest {
    @Test
    fun `parsea la duracion y los golpes ignorando comentarios y basura`() {
        val texto = "# cabecera\nduracion 10.5\n0.5\n\nbasura\n2.25\n1.0\n"
        val p = assertNotNull(PistaGolpes.parsear(texto))
        assertEquals(10.5, p.duracionS)
        assertEquals(listOf(0.5, 1.0, 2.25), p.golpesS)
    }

    @Test
    fun `sin duracion o sin golpes no hay pista`() {
        assertNull(PistaGolpes.parsear("0.5\n1.0\n"))
        assertNull(PistaGolpes.parsear("duracion 10\n"))
        assertNull(PistaGolpes.parsear("duracion 0\n1.0\n"))
    }

    @Test
    fun `los golpes se repiten con el bucle de la musica y se cortan al final del video`() {
        val p = PistaGolpes(10.0, listOf(1.0, 4.0, 9.5))
        assertEquals(listOf(1.0, 4.0, 9.5, 11.0, 14.0, 19.5, 21.0), p.enVideo(22.0))
        assertEquals(listOf(1.0, 4.0), p.enVideo(5.0))
    }
}
