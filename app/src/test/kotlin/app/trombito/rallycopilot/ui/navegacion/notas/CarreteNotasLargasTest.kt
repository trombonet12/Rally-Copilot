package app.trombito.rallycopilot.ui.navegacion.notas

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import app.trombito.rallycopilot.motor.notas.Aviso
import app.trombito.rallycopilot.motor.notas.Direccion
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.GrupoAvisos
import app.trombito.rallycopilot.motor.notas.GruposAvisos
import app.trombito.rallycopilot.motor.notas.Modificador
import app.trombito.rallycopilot.motor.notas.NotaVisible
import app.trombito.rallycopilot.motor.notas.TipoAviso
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Las notas del carrete (la actual sola o con la siguiente debajo) nunca parten una palabra ni llevan «…», salvo el
 * texto libre que escribió Joan, que no se puede acotar: ese corta entre palabras y acaba en «…». A 392 dp y 440 dpi
 * (el móvil de Joan), con letra normal y grande (1,3), en oscuro y en claro, con las notas más largas posibles.
 * `NotasPeorCasoTest` recorre todas las notas posibles.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class CarreteNotasLargasTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val libresMayusculas = setOf("IZQUIERDA TRES LARGA NO CORTES CUIDADO RASANTE")

    /** Cuatro semáforos seguidos: el carrete los enseña como «4 SEMÁFOROS» (forma corta del grupo). */
    private val semaforos =
        GruposAvisos
            .de(List(4) { ElementoHoja.DeAviso(Aviso(1000.0 + 10.0 * it, TipoAviso.SEMAFORO)) })
            .single()

    private fun libre(texto: String): ElementoHoja =
        deNota(nota(3, Direccion.IZQUIERDA, cuidado = true).copy(textoLibre = texto), TipoAviso.PUENTE)

    private val largaDeMotor =
        deNota(
            nota(null, Direccion.DERECHA, setOf(Modificador.MUY_LARGA), siguienteM = 50, cuidado = true),
            TipoAviso.RASANTE,
        )

    private val sola = listOf(visible(libre("izquierda tres larga no cortes cuidado rasante"), 900.0))
    private val dos =
        listOf(
            visible(libre("izquierda tres larga no cortes cuidado rasante"), 900.0),
            visible(semaforos.primero, 950.0),
        )
    private val dosDeMotor = listOf(visible(largaDeMotor, 950.0), visible(largaDeMotor, 990.0))

    private fun poner(
        notas: List<NotaVisible>,
        oscuro: Boolean,
        letra: Float,
        compacta: Boolean = false,
    ) = banco.poner {
        val densidad = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(densidad.density, fontScale = letra)) {
            RallyCopilotTheme(darkTheme = oscuro) {
                CarreteNotas(
                    NotasUiState(
                        notas,
                        grupos =
                            mapOf<ElementoHoja, GrupoAvisos>(semaforos.primero to semaforos),
                    ),
                    compacta = compacta,
                )
            }
        }
    }

    private fun disposiciones(nodo: SemanticsNode): List<TextLayoutResult> {
        val lista = mutableListOf<TextLayoutResult>()
        nodo.config
            .getOrNull(SemanticsActions.GetTextLayoutResult)
            ?.action
            ?.invoke(lista)
        return lista
    }

    private fun descendientes(nodo: SemanticsNode): List<SemanticsNode> =
        nodo.children.flatMap { listOf(it) + descendientes(it) }

    private fun problemas(
        d: TextLayoutResult,
        libre: Boolean,
    ): List<String> {
        val fallos = mutableListOf<String>()
        val texto = d.layoutInput.text.text
        if (d.lineCount > 2) fallos += "${d.lineCount} líneas"
        if (!libre && d.multiParagraph.didExceedMaxLines) fallos += "pierde líneas"
        if (d.size.height < d.multiParagraph.height - 1f) fallos += "altura recortada ${d.size}"
        for (i in 0 until d.lineCount) {
            if (d.getLineRight(i) > d.size.width + 1f) fallos += "la línea $i sale por la derecha"
            if (!libre && d.isLineEllipsized(i)) fallos += "elipsis en la línea $i"
            if (i > 0 && texto[d.getLineStart(i) - 1] != ' ') fallos += "parte una palabra en la línea $i"
        }
        return fallos
    }

    private fun comprobar(contexto: String) {
        val franja = banco.conEtiqueta(ETIQUETA_FRANJA_NOTAS).boundsInRoot
        val textos = descendientes(banco.conEtiqueta(ETIQUETA_FRANJA_NOTAS)).filter { disposiciones(it).isNotEmpty() }
        assertTrue("$contexto: no hay textos medidos", textos.isNotEmpty())
        textos.forEach { nodo ->
            val fallos =
                disposiciones(nodo).flatMap { problemas(it, libre = it.layoutInput.text.text in libresMayusculas) }
            assertTrue(
                "$contexto: «${banco.textos(nodo)}» se corta: $fallos ${nodo.boundsInRoot} franja $franja",
                fallos.isEmpty(),
            )
            assertTrue(
                "$contexto: «${banco.textos(nodo)}» se sale de la franja: ${nodo.boundsInRoot} vs $franja",
                nodo.boundsInRoot.left >= franja.left - 1f && nodo.boundsInRoot.right <= franja.right + 1f,
            )
        }
    }

    private fun recorrer(
        notas: List<NotaVisible>,
        compacta: Boolean = false,
    ) {
        listOf(1f, 1.3f).forEach { letra ->
            listOf(true, false).forEach { oscuro ->
                poner(notas, oscuro, letra, compacta)
                comprobar("letra=$letra oscuro=$oscuro compacta=$compacta")
            }
        }
    }

    @Test
    fun `una sola nota larga no se corta con letra normal ni grande`() = recorrer(sola)

    @Test
    fun `la actual y la siguiente largas no se cortan con letra normal ni grande`() = recorrer(dos)

    @Test
    fun `las notas largas del motor con avisos y cuidado no se cortan`() = recorrer(dosDeMotor)

    @Test
    fun `en la franja compacta tampoco se corta nada`() = recorrer(dos, compacta = true)

    @Test
    fun `un grupo de avisos sale con su forma corta, sin partir palabras ni elipsis`() {
        poner(listOf(visible(semaforos.primero, 900.0), visible(largaDeMotor, 950.0)), oscuro = true, letra = 1f)
        val textos = descendientes(banco.conEtiqueta(ETIQUETA_FRANJA_NOTAS)).flatMap { disposiciones(it) }
        assertTrue("falta «4 SEMÁFOROS»", textos.any { it.layoutInput.text.text == "4 SEMÁFOROS" })
        val descripcion = banco.descripcion(banco.conEtiqueta(ETIQUETA_NOTA_PREFIJO + 0))!!
        assertTrue(descripcion, descripcion.startsWith("grupo de cuatro semáforos"))
    }
}
