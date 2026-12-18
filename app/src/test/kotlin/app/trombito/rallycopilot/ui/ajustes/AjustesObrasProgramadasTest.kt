package app.trombito.rallycopilot.ui.ajustes

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextLayoutResult
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val DENSIDAD = 2.75f
private const val OBJETIVO_MINIMO_DP = 48

/**
 * «Obras programadas por la mañana» en Ajustes > Voz (avisos) a 392 dp y 440 dpi (el móvil de Joan), en tema oscuro y
 * claro: arranca como está guardado, conmuta avisando, es un objetivo de al menos 48 dp y su texto no se corta.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h873dp-440dpi")
class AjustesObrasProgramadasTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private fun estado() =
        banco
            .conEtiqueta(ETIQUETA_AJUSTES_OBRAS_PROGRAMADAS)
            .children
            .first { banco.esPulsable(it) }
            .config
            .getOrNull(SemanticsProperties.ToggleableState)

    private fun hojas(nodo: SemanticsNode): List<SemanticsNode> = listOf(nodo) + nodo.children.flatMap(::hojas)

    private fun disposiciones(): List<TextLayoutResult> {
        val lista = mutableListOf<TextLayoutResult>()
        hojas(banco.conEtiqueta(ETIQUETA_AJUSTES_OBRAS_PROGRAMADAS)).forEach { nodo ->
            nodo.config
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
            val cortaPalabra = fin in 1 until texto.length && texto[fin - 1] != ' ' && texto[fin] != ' '
            if (i < d.lineCount - 1 && cortaPalabra) {
                fallos += "palabra partida entre las líneas $i y ${i + 1}"
            }
        }
        return fallos
    }

    @Test
    fun `el interruptor sale en Voz con su titulo y su linea corta, y arranca activado`() {
        banco.ponerAjustes(seccion = SeccionAjustes.COPILOTO, previa = "voz")

        assertEquals(ToggleableState.On, estado())
        val textos = banco.textos(banco.conEtiqueta(ETIQUETA_AJUSTES_OBRAS_PROGRAMADAS))
        assertTrue("falta el título: $textos", "Obras programadas por la mañana" in textos)
        assertTrue("falta la línea corta: $textos", "Aviso diario en tus carreteras habituales" in textos)
    }

    @Test
    fun `tocarlo conmuta, avisa y respeta el estado guardado de antes`() {
        val pedidos = mutableListOf<Boolean>()
        banco.ponerAjustes(
            seccion = SeccionAjustes.COPILOTO,
            previa = "voz",
            obrasProgramadas = false,
            acciones = AccionesAjustes(onObrasProgramadas = { pedidos += it }),
        )
        assertEquals(ToggleableState.Off, estado())

        banco.pulsarInterruptor(ETIQUETA_AJUSTES_OBRAS_PROGRAMADAS)
        assertEquals(ToggleableState.On, estado())
        banco.pulsarInterruptor(ETIQUETA_AJUSTES_OBRAS_PROGRAMADAS)

        assertEquals(listOf(true, false), pedidos)
        assertEquals(ToggleableState.Off, estado())
    }

    @Test
    fun `a 440 dpi es un objetivo de 48 dp y no corta el texto en tema oscuro ni claro`() {
        listOf(true, false).forEach { oscuro ->
            banco.ponerAjustes(seccion = SeccionAjustes.COPILOTO, previa = "voz", oscuro = oscuro)

            val fila = banco.conEtiqueta(ETIQUETA_AJUSTES_OBRAS_PROGRAMADAS)
            assertTrue(
                "alto de la fila (oscuro=$oscuro): ${fila.size.height}",
                fila.size.height >= OBJETIVO_MINIMO_DP * DENSIDAD - 1f,
            )
            val todas = disposiciones()
            assertTrue("sin textos medidos (oscuro=$oscuro)", todas.size >= 2)
            val fallos =
                todas
                    .map { it to problemas(it) }
                    .filter { it.second.isNotEmpty() }
                    .map { "«${it.first.layoutInput.text.text}» ${it.second}" }
            assertTrue("texto cortado (oscuro=$oscuro): $fallos", fallos.isEmpty())
        }
    }
}
