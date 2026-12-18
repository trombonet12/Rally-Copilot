package app.trombito.rallycopilot.domain.repeticion

import app.trombito.rallycopilot.motor.repeticion.FormatoRender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NombreVideoTest {
    @Test
    fun `un nombre vertical o horizontal da su formato y su fecha`() {
        assertEquals(
            FormatoRender.VERTICAL_9_16 to 1_700_000_000_000L,
            formatoYFechaDeNombre("repeticion_vertical_1700000000000.mp4"),
        )
        assertEquals(
            FormatoRender.HORIZONTAL_16_9 to 5L,
            formatoYFechaDeNombre("repeticion_horizontal_5.mp4"),
        )
    }

    @Test
    fun `con la fecha ilegible el formato se conserva y la fecha queda sin decir`() {
        assertEquals(FormatoRender.VERTICAL_9_16 to null, formatoYFechaDeNombre("repeticion_vertical_hoy.mp4"))
    }

    @Test
    fun `los temporales y los nombres ajenos no cuentan como video`() {
        listOf(
            "repeticion_vertical_1700000000000.mp4.tmp",
            "repeticion_vertical_1700000000000.tmp",
            "repeticion_vertical_1700000000000.mp4.part",
            "repeticion_cuadrado_1700000000000.mp4",
            "repeticion_vertical.mp4",
            "repeticion_vertical_1_2.mp4",
            "otra_vertical_1700000000000.mp4",
            "repeticion_vertical_1700000000000",
            ".mp4",
            "",
        ).forEach { assertNull("«$it» no es un video", formatoYFechaDeNombre(it)) }
    }
}
