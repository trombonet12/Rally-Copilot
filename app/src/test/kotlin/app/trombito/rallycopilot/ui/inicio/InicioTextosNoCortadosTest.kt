package app.trombito.rallycopilot.ui.inicio

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.ConEscalaDeFuente
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val ESCALAS_LETRA = listOf(1.0f, 1.15f, 1.3f)

/**
 * El Inicio en el Poco F3 (1080 × 2400 px a 440 dpi = 392 dp de ancho): ningún texto se corta ni se parte por la mitad
 * de una palabra («Mis carretera/s»), con la letra del sistema normal y con 1,15 y 1,3.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h873dp-440dpi")
class InicioTextosNoCortadosTest {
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

    private fun problemas(d: TextLayoutResult): List<String> {
        val texto = d.layoutInput.text.text
        val fallos = mutableListOf<String>()
        if (d.multiParagraph.didExceedMaxLines) fallos += "pierde líneas"
        for (i in 0 until d.lineCount) {
            if (d.getLineRight(i) > d.size.width + 1f) fallos += "la línea $i sale por la derecha"
            if (d.isLineEllipsized(i)) fallos += "elipsis en la línea $i"
            val fin = d.getLineEnd(i)
            val partePalabra =
                i < d.lineCount - 1 && fin in 1 until texto.length && texto[fin - 1] != ' ' && texto[fin] != ' '
            if (partePalabra) fallos += "palabra partida entre las líneas $i y ${i + 1}"
        }
        return fallos
    }

    @Test
    fun `ningun texto del inicio se corta con la letra normal ni agrandada`() {
        val salida = UltimaSalida("a", "Ma-20 · km ~1,7 → ~4,3 · Sóller", 129_900L, 121_500L)
        ESCALAS_LETRA.forEach { escala ->
            banco.poner {
                RallyCopilotTheme { ConEscalaDeFuente(escala) { InicioScreen(estado = InicioUiState(salida)) } }
            }
            val todas = disposiciones()
            assertTrue("sin textos medidos con $escala", todas.size >= 8)
            val etiquetas = todas.map { it.layoutInput.text.text }
            listOf("Mis carreteras", "Grupos", "Perfil del piloto", "Ajustes").forEach {
                assertTrue("falta «$it» con letra $escala en $etiquetas", it in etiquetas)
            }
            assertFalse("«Mis tramos» ya no está en Inicio con $escala", "Mis tramos" in etiquetas)
            val todos =
                todas.map { it to problemas(it) }.filter { it.second.isNotEmpty() }.map {
                    "«${it.first.layoutInput.text.text}» ${it.first.size} ${it.second}"
                }
            assertTrue("con letra $escala: $todos", todos.isEmpty())
        }
    }
}
