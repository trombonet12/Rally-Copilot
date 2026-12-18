package app.trombito.rallycopilot.ui.comun

import androidx.compose.ui.graphics.Color
import app.trombito.rallycopilot.domain.carreteras.TipoPlaca
import org.junit.Assert.assertEquals
import org.junit.Test

/** Los colores de Compose de la placa salen de los ARGB del dominio (la clasificación se prueba allí). */
class PlacaCarreteraTest {
    @Test
    fun `el rojo de la placa nacional se lee con texto blanco`() {
        val colores = TipoPlaca.ROJA.colores()
        assertEquals(RojoPlaca, colores.fondo)
        assertEquals(Color.White, colores.texto)
    }

    @Test
    fun `cada tipo traduce sus ARGB a colores de Compose`() {
        for (tipo in TipoPlaca.entries) {
            val c = tipo.colores()
            assertEquals(Color(tipo.fondoArgb), c.fondo)
            assertEquals(Color(tipo.bordeArgb), c.borde)
            assertEquals(Color(tipo.textoArgb), c.texto)
        }
    }
}
