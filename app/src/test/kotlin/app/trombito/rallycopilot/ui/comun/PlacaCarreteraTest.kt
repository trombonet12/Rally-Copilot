package app.trombito.rallycopilot.ui.comun

import org.junit.Assert.assertEquals
import org.junit.Test

class PlacaCarreteraTest {
    private fun assertTipo(
        esperado: TipoPlaca,
        ref: String,
    ) = assertEquals(ref, esperado, tipoPlaca(ref))

    @Test
    fun `Ma con una o dos cifras es naranja, con sufijo de letra incluido`() {
        assertTipo(TipoPlaca.NARANJA, "Ma-19")
        assertTipo(TipoPlaca.NARANJA, "Ma-13")
        assertTipo(TipoPlaca.NARANJA, "Ma-1")
        assertTipo(TipoPlaca.NARANJA, "Ma-11A")
    }

    @Test
    fun `Ma con tres o cuatro cifras es amarilla, con sufijo de letra incluido`() {
        assertTipo(TipoPlaca.AMARILLA, "Ma-2141")
        assertTipo(TipoPlaca.AMARILLA, "Ma-1110a")
        assertTipo(TipoPlaca.AMARILLA, "Ma-100")
    }

    @Test
    fun `AP y A son azules`() {
        assertTipo(TipoPlaca.AZUL, "AP-7")
        assertTipo(TipoPlaca.AZUL, "A-2")
    }

    @Test
    fun `AP A R y AG de toda España son azules`() {
        assertTipo(TipoPlaca.AZUL, "A-4")
        assertTipo(TipoPlaca.AZUL, "AP-7")
        assertTipo(TipoPlaca.AZUL, "A-66")
        assertTipo(TipoPlaca.AZUL, "R-2")
        assertTipo(TipoPlaca.AZUL, "AG-55")
        assertTipo(TipoPlaca.AZUL, "A-1000")
    }

    @Test
    fun `las nacionales N son rojas, tambien con numeracion romana`() {
        assertTipo(TipoPlaca.ROJA, "N-340")
        assertTipo(TipoPlaca.ROJA, "N-340a")
        assertTipo(TipoPlaca.ROJA, "N-1")
        assertTipo(TipoPlaca.ROJA, "N-II")
        assertTipo(TipoPlaca.ROJA, "n vi")
    }

    @Test
    fun `las autonomicas y provinciales de otras comunidades siguen la regla de las Ma`() {
        assertTipo(TipoPlaca.NARANJA, "CV-35")
        assertTipo(TipoPlaca.NARANJA, "C-31")
        assertTipo(TipoPlaca.NARANJA, "SE-30")
        assertTipo(TipoPlaca.NARANJA, "Me-1")
        assertTipo(TipoPlaca.NARANJA, "Ei-20")
        assertTipo(TipoPlaca.AMARILLA, "BV-5001")
        assertTipo(TipoPlaca.AMARILLA, "GIV-5001")
        assertTipo(TipoPlaca.AMARILLA, "CM-4010")
        assertTipo(TipoPlaca.AMARILLA, "EX-100")
    }

    @Test
    fun `con varias referencias manda la primera`() {
        assertTipo(TipoPlaca.AZUL, "A-7;AP-7")
        assertTipo(TipoPlaca.ROJA, "N-340 / A-7")
        assertTipo(TipoPlaca.NARANJA, "Ma-13;Ma-1")
    }

    @Test
    fun `el rojo de la placa nacional se lee con texto blanco`() {
        val colores = TipoPlaca.ROJA.colores()
        assertEquals(RojoPlaca, colores.fondo)
        assertEquals(androidx.compose.ui.graphics.Color.White, colores.texto)
    }

    @Test
    fun `sin cifras u otro prefijo es neutra`() {
        assertTipo(TipoPlaca.NEUTRA, "Ma-")
        assertTipo(TipoPlaca.NEUTRA, "PM-1")
        assertTipo(TipoPlaca.NEUTRA, "A-")
        assertTipo(TipoPlaca.NEUTRA, "Ma-12345")
        assertTipo(TipoPlaca.NEUTRA, "")
        assertTipo(TipoPlaca.NEUTRA, "N-")
        assertTipo(TipoPlaca.NEUTRA, "XYZ-12")
        assertTipo(TipoPlaca.NEUTRA, "Carrer de Sant Miquel")
    }

    @Test
    fun `no distingue mayusculas ni espacios`() {
        assertTipo(TipoPlaca.NARANJA, "MA-19")
        assertTipo(TipoPlaca.NARANJA, "ma-19")
        assertTipo(TipoPlaca.NARANJA, "  Ma-19 ")
        assertTipo(TipoPlaca.NARANJA, "Ma 19")
        assertTipo(TipoPlaca.AMARILLA, " ma-2141 ")
        assertTipo(TipoPlaca.AZUL, "ap-7")
    }
}
