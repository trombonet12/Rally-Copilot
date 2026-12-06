package app.trombito.rallycopilot.ui.comun

import androidx.compose.ui.graphics.Color
import app.trombito.rallycopilot.ui.theme.CarbonOpaco
import app.trombito.rallycopilot.ui.theme.CarbonTranslucido
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Los paneles de banner y de notas van opacos (sin ver el mapa detrás); el resto del mapa, translúcido. */
class FondoTarjetaWrcTest {
    private val superficie = Color(0xFF223344)
    private val panel = CarbonTranslucido
    private val panelOpaco = CarbonOpaco

    @Test
    fun `opaca en el mapa es el panel sin transparencia`() {
        val fondo =
            fondoDeTarjeta(enMapa = true, opaca = true, superficie = superficie, panel = panel, panelOpaco = panelOpaco)
        assertEquals(panelOpaco, fondo)
        assertEquals(1f, fondo.alpha, 0f)
    }

    @Test
    fun `por defecto en el mapa sigue translucida`() {
        val fondo =
            fondoDeTarjeta(
                enMapa = true,
                opaca = false,
                superficie = superficie,
                panel = panel,
                panelOpaco = panelOpaco,
            )
        assertEquals(panel, fondo)
        assertTrue(fondo.alpha < 1f)
    }

    @Test
    fun `fuera del mapa usa la superficie del tema`() {
        val fondo =
            fondoDeTarjeta(
                enMapa = false,
                opaca = true,
                superficie = superficie,
                panel = panel,
                panelOpaco = panelOpaco,
            )
        assertEquals(superficie, fondo)
    }
}
