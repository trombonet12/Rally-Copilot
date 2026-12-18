package app.trombito.rallycopilot.ui.navegacion.notas

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.domain.ajustes.TamanoTextoConduccion
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.theme.LocalTamanoTextoConduccion
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val DENSIDAD = 2.75f
private const val TOLERANCIA = 0.5f

/**
 * Cada paso del ajuste «Tamaño del texto de conducción» (Normal, Grande y Muy grande) en el carrete de verdad
 * ([CarreteNotas]), con las notas de peor caso (las que dan la letra), a 440 dpi, con letra del sistema 1,0 y 1,3, en
 * oscuro y claro y en los anchos más estrechos: el texto de la actual sale completo, en dos líneas como mucho, sin
 * partir ninguna palabra ni «…», con la misma letra en todas; las dos tarjetas miden lo mismo y lo de la siguiente
 * cabe dentro. Con un paso mayor la tarjeta no es más baja ni la letra más pequeña que con uno menor.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class NotasTamanoTextoTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    /** Las notas cuyo texto está entre las del peor caso (las que fijan la letra), completas y simplificadas. */
    private val casos: List<Pair<ElementoHoja, Boolean>> =
        elementosPosiblesDeNota().filter { (elemento, simplificada) ->
            textoNota(elemento, simplificada).text in FRASES_DEL_PEOR_CASO_NOTA
        }

    private fun montar(
        ancho: Int,
        tamano: TamanoTextoConduccion,
        oscuro: Boolean,
        letra: Float,
    ) = banco.poner {
        val densidad = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(densidad.density, fontScale = letra),
            LocalTamanoTextoConduccion provides tamano,
        ) {
            RallyCopilotTheme(darkTheme = oscuro) {
                Column(Modifier.requiredWidth(ancho.dp).verticalScroll(rememberScrollState())) {
                    casos.forEach { (elemento, simplificada) ->
                        val visible = visible(elemento, 120.0)
                        val estado = NotasUiState(listOf(visible, visible), simplificadas = simplificada)
                        CarreteNotas(estado, animar = false)
                    }
                }
            }
        }
    }

    private fun etiquetados(etiqueta: String): List<SemanticsNode> =
        banco.nodos().filter { it.config.getOrNull(SemanticsProperties.TestTag) == etiqueta }

    private fun descendientes(nodo: SemanticsNode): List<SemanticsNode> =
        nodo.children.flatMap { listOf(it) + descendientes(it) }

    private fun disposicion(nodo: SemanticsNode): TextLayoutResult? {
        val lista = mutableListOf<TextLayoutResult>()
        nodo.config
            .getOrNull(SemanticsActions.GetTextLayoutResult)
            ?.action
            ?.invoke(lista)
        return lista.firstOrNull()
    }

    private fun textoDe(nodo: SemanticsNode): String? = disposicion(nodo)?.layoutInput?.text?.text

    private fun problemas(d: TextLayoutResult): List<String> {
        val texto = d.layoutInput.text.text
        val fallos = mutableListOf<String>()
        if (d.lineCount > 2) fallos += "${d.lineCount} líneas"
        if (d.multiParagraph.didExceedMaxLines) fallos += "pierde líneas"
        for (i in 0 until d.lineCount) {
            if (d.isLineEllipsized(i)) fallos += "elipsis en la línea $i"
            if (d.getLineRight(i) > d.size.width + 1f) fallos += "la línea $i sale por la derecha"
            if (i > 0 && texto[d.getLineStart(i) - 1] != ' ') fallos += "parte una palabra en la línea $i"
        }
        return fallos
    }

    /** La letra (dp reales) de la nota actual de cada caso y el alto de la tarjeta; comprueba que no se corta nada. */
    private fun comprobar(contexto: String): Pair<Float, Float> {
        val actuales = etiquetados(ETIQUETA_NOTA_PREFIJO + 0)
        val siguientes = etiquetados(ETIQUETA_NOTA_PREFIJO + 1)
        assertEquals("$contexto: tarjetas", casos.size, actuales.size)
        val alturas = (actuales + siguientes).map { it.size.height }.distinct()
        assertEquals("$contexto: las tarjetas miden distinto: $alturas", 1, alturas.size)
        val letras = mutableSetOf<Float>()
        actuales.forEachIndexed { i, tarjeta ->
            val (elemento, simplificada) = casos[i]
            val esperado = textoNota(elemento, simplificada).text
            val nodo =
                checkNotNull(descendientes(tarjeta).firstOrNull { textoDe(it) == esperado }) {
                    "$contexto: no se encuentra «$esperado»"
                }
            val d = checkNotNull(disposicion(nodo))
            assertTrue("$contexto: «$esperado» ${problemas(d)}", problemas(d).isEmpty())
            letras += d.layoutInput.style.fontSize.value * d.layoutInput.density.fontScale
        }
        assertEquals("$contexto: la letra cambia con la nota: $letras", 1, letras.size)
        return letras.first() to alturas.first() / DENSIDAD
    }

    private fun recorrer(
        ancho: Int,
        combinaciones: List<Pair<Boolean, Float>>,
    ) {
        assertTrue("debería haber notas de peor caso: ${casos.size}", casos.size >= FRASES_DEL_PEOR_CASO_NOTA.size)
        combinaciones.forEach { (oscuro, letra) ->
            val porPaso =
                TamanoTextoConduccion.entries.associateWith { tamano ->
                    montar(ancho, tamano, oscuro, letra)
                    comprobar("ancho=$ancho tamano=$tamano oscuro=$oscuro letra=$letra")
                }
            val pasos = TamanoTextoConduccion.entries.map { checkNotNull(porPaso[it]) }
            val contexto = "ancho=$ancho letra=$letra: (letra dp, alto dp) por paso $pasos"
            pasos.zipWithNext().forEach { (menor, mayor) ->
                assertTrue("la letra baja al subir el paso, $contexto", mayor.first >= menor.first - TOLERANCIA)
                assertTrue("la tarjeta baja al subir el paso, $contexto", mayor.second >= menor.second - TOLERANCIA)
            }
        }
    }

    @Test
    fun `en 368 dp cada paso del ajuste deja las notas del peor caso sin cortar`() =
        recorrer(368, listOf(true to 1f, false to 1.3f))

    @Test
    fun `en 336 dp, el movil mas estrecho que soporta el diseno, tambien`() =
        recorrer(336, listOf(true to 1.3f, false to 1f))
}
