package app.trombito.rallycopilot.ui.resumen

import androidx.compose.foundation.layout.Box
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.fuerzas.estiloDePrueba
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** La línea con el estilo del viaje en el resumen: suavidad y maniobras bruscas, solo si hay datos. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h2400dp-440dpi")
class EstiloViajeTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val mapaFalso: MapaDelResumen = { _, _, modificador -> Box(modificador) }
    private val estado =
        ResumenViajeUiState(cargando = false, viaje = FixtureResumen.viaje(), estiloMapaJson = "{\"version\":8}")

    @Test
    fun `con datos enseña la suavidad y las maniobras bruscas del viaje`() {
        listOf(true, false).forEach { oscuro ->
            banco.poner {
                RallyCopilotTheme(darkTheme = oscuro) {
                    ResumenViajeScreen(estado, {}, mapaFalso, estiloViaje = estiloDePrueba(suavidad = 82))
                }
            }
            val textos = banco.textos(banco.conEtiqueta(ETIQUETA_RESUMEN_ESTILO))
            assertEquals(
                "oscuro=$oscuro: $textos",
                true,
                "Suavidad 82 · Bruscas: 5 frenadas, 2 aceleraciones, 10 curvas" in textos,
            )
        }
    }

    @Test
    fun `sin datos del viaje no sale la linea`() {
        banco.poner { RallyCopilotTheme { ResumenViajeScreen(estado, {}, mapaFalso) } }
        assertFalse(banco.hay(ETIQUETA_RESUMEN_ESTILO))
    }
}
