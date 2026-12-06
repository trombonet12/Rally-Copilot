package app.trombito.rallycopilot.ui.miscarreteras

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import app.trombito.rallycopilot.domain.tramos.FiltroTramos
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.ConEscalaDeFuente
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.mistramos.AccionesMisTramos
import app.trombito.rallycopilot.ui.mistramos.MisTramosUiState
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val ESCALAS_LETRA = listOf(1.0f, 1.15f, 1.3f)

/**
 * Las tres pestañas de «Mis carreteras» en el Poco F3 (1080 × 2400 px a 440 dpi = 392 dp de ancho): ninguna etiqueta se
 * corta ni lleva puntos suspensivos, con la letra del sistema normal y con 1,15 y 1,3.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h873dp-440dpi")
class PestanasCarreterasTextosTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private fun hojas(nodo: SemanticsNode): List<SemanticsNode> = listOf(nodo) + nodo.children.flatMap(::hojas)

    private fun disposiciones(): List<TextLayoutResult> {
        val lista = mutableListOf<TextLayoutResult>()
        hojas(banco.raiz()).forEach { n ->
            n.config
                .getOrNull(SemanticsActions.GetTextLayoutResult)
                ?.action
                ?.invoke(lista)
        }
        return lista
    }

    @Test
    fun `las etiquetas de las pestanas no se cortan con la letra normal ni agrandada`() {
        ESCALAS_LETRA.forEach { escala ->
            banco.poner {
                RallyCopilotTheme {
                    ConEscalaDeFuente(escala) {
                        MisCarreterasPestanasScreen(
                            pestana = PestanaCarreteras.TRAMOS,
                            onPestana = {},
                            carreteras = MisCarreterasUiState(cargando = false, recorridos = 1),
                            accionesCarreteras = AccionesMisCarreteras(),
                            tramos = MisTramosUiState(cargando = false, filtro = FiltroTramos.TODOS),
                            accionesTramos = AccionesMisTramos(),
                        )
                    }
                }
            }
            val etiquetas = disposiciones().filter { it.layoutInput.text.text in setOf("Mapa", "Tramos", "Viajes") }
            val nombres = etiquetas.map { it.layoutInput.text.text }
            assertTrue("faltan pestañas con letra $escala: $nombres", etiquetas.size == 3)
            etiquetas.forEach { d ->
                val texto = d.layoutInput.text.text
                assertTrue("«$texto» con letra $escala pierde líneas", !d.multiParagraph.didExceedMaxLines)
                assertTrue("«$texto» con letra $escala lleva elipsis", (0 until d.lineCount).none(d::isLineEllipsized))
                assertTrue("«$texto» con letra $escala se parte", d.lineCount == 1)
            }
        }
    }
}
