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
import app.trombito.rallycopilot.motor.notas.Aviso
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.GrupoAvisos
import app.trombito.rallycopilot.motor.notas.TipoAviso
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 440 dpi, tolerancia de centrado (dp) y altura de las mayúsculas respecto al cuerpo de la letra (Roboto). */
private const val DENSIDAD = 2.75f
private const val TOLERANCIA_DP = 1.5f
private const val ALTURA_MAYUSCULA = 0.711f

/**
 * Todas las notas posibles (izquierda y derecha × horquilla, grados 1–6 y escuadra × larga, muy larga, cierra, abre ×
 * notas completas y simplificadas, y todos los avisos sueltos), con y sin iconos de aviso y cuidado, en el carrete
 * (la actual a la izquierda con el 70 % de la fila y la siguiente compacta a la derecha), a 440 dpi, con letra del
 * sistema 1,0 y 1,3, en oscuro y en claro y en los anchos más estrechos. La actual: el texto sale completo, en dos
 * líneas como mucho, sin partir ninguna palabra, sin «…», con la misma letra y centrado. La siguiente: la cifra y los
 * iconos caben dentro de la tarjeta, centrados. Las dos tarjetas miden siempre lo mismo.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class NotasPeorCasoTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val casos: List<Pair<ElementoHoja, Boolean>> =
        elementosPosiblesDeNota().mapIndexed { i, (elemento, simplificada) ->
            val decorado =
                if (i % 3 == 0 && elemento is ElementoHoja.DeNota) {
                    elemento.copy(
                        nota = elemento.nota.copy(cuidado = true),
                        avisosUnidos = listOf(Aviso(0.0, TipoAviso.RASANTE), Aviso(0.0, TipoAviso.CRUCE)),
                        sobrePuente = Aviso(0.0, TipoAviso.PUENTE),
                    )
                } else {
                    elemento
                }
            decorado to simplificada
        } + gruposPosiblesDeNota().map { it.primero to false }

    /** Los grupos de avisos de los casos, por su primer aviso (cada uno se pinta como «N resaltos»). */
    private val grupos = gruposPosiblesDeNota().associateBy<GrupoAvisos, ElementoHoja> { it.primero }

    private fun montar(
        ancho: Int,
        compacta: Boolean,
        oscuro: Boolean,
        letra: Float,
    ) = banco.poner {
        val densidad = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(densidad.density, fontScale = letra)) {
            RallyCopilotTheme(darkTheme = oscuro) {
                Column(Modifier.requiredWidth(ancho.dp).verticalScroll(rememberScrollState())) {
                    casos.forEach { (elemento, simplificada) ->
                        val visible = visible(elemento, 120.0)
                        Carrete(
                            NotasUiState(listOf(visible, visible), simplificadas = simplificada, grupos = grupos),
                            compacta,
                        )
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

    private fun problemas(
        d: TextLayoutResult,
        esperado: String,
    ): List<String> {
        val texto = d.layoutInput.text.text
        val fallos = mutableListOf<String>()
        if (texto != esperado) fallos += "texto «$texto» en vez de «$esperado»"
        if (d.lineCount > 2) fallos += "${d.lineCount} líneas"
        if (d.multiParagraph.didExceedMaxLines) fallos += "pierde líneas"
        for (i in 0 until d.lineCount) {
            if (d.isLineEllipsized(i)) fallos += "elipsis en la línea $i"
            if (d.getLineRight(i) > d.size.width + 1f) fallos += "la línea $i sale por la derecha"
            if (i > 0 && texto[d.getLineStart(i) - 1] != ' ') fallos += "parte una palabra en la línea $i"
        }
        return fallos
    }

    private fun alturaConstante(
        contexto: String,
        tarjetas: List<SemanticsNode>,
    ): Int {
        assertEquals("$contexto: tarjetas", casos.size, tarjetas.size)
        val alturas = tarjetas.map { it.size.height }
        assertTrue("$contexto: la altura cambia con la nota: ${alturas.distinct()}", alturas.distinct().size == 1)
        return alturas.first()
    }

    private fun etiqueta(nodo: SemanticsNode) = nodo.config.getOrNull(SemanticsProperties.TestTag)

    private fun centroY(nodo: SemanticsNode) = nodo.positionInRoot.y + nodo.size.height / 2f

    // `positionInRoot` y `size`: `boundsInRoot` se recorta a lo visible y las de más abajo del scroll no valen.
    private fun dentro(
        hijo: SemanticsNode,
        tarjeta: SemanticsNode,
    ) = hijo.positionInRoot.x >= tarjeta.positionInRoot.x - 1f &&
        hijo.positionInRoot.x + hijo.size.width <= tarjeta.positionInRoot.x + tarjeta.size.width + 1f &&
        hijo.positionInRoot.y >= tarjeta.positionInRoot.y - 1f &&
        hijo.positionInRoot.y + hijo.size.height <= tarjeta.positionInRoot.y + tarjeta.size.height + 1f

    private fun comprobarActual(
        contexto: String,
        tarjetas: List<SemanticsNode>,
        compacta: Boolean,
    ) {
        val tamanos = mutableSetOf<Float>()
        tarjetas.forEachIndexed { i, tarjeta ->
            val (elemento, simplificada) = casos[i]
            val esperado = textoNota(elemento, simplificada, grupos[elemento]).text
            val nodo =
                checkNotNull(
                    descendientes(tarjeta).firstOrNull { disposicion(it)?.layoutInput?.text?.text == esperado },
                ) { "$contexto: no se encuentra el texto «$esperado»" }
            val d = checkNotNull(disposicion(nodo))
            val fallos = problemas(d, esperado)
            assertTrue("$contexto: «$esperado» $fallos", fallos.isEmpty())
            val distancia =
                descendientes(tarjeta).firstOrNull { etiqueta(it) == ETIQUETA_NOTA_DISTANCIA_PREFIJO + 0 }
            val centroBloque =
                if (compacta) {
                    centroY(nodo)
                } else {
                    // El bloque «texto + distancia» (sin línea reservada) va centrado en la tarjeta.
                    (nodo.positionInRoot.y + checkNotNull(distancia).let { it.positionInRoot.y + it.size.height }) / 2f
                }
            val desvio = kotlin.math.abs(centroBloque - centroY(tarjeta))
            assertTrue(
                "$contexto: «$esperado» (${d.lineCount} líneas) no está centrado (desvío ${desvio / DENSIDAD} dp)",
                desvio <= TOLERANCIA_DP * DENSIDAD,
            )
            if (d.lineCount == 1) {
                // El centro de los glifos pintados (mayúsculas: a media altura de la línea) frente al de su caja.
                val tamanoPx =
                    d.layoutInput.density.run {
                        d.layoutInput.style.fontSize
                            .toPx()
                    }
                val centroGlifos = d.getLineBaseline(0) - ALTURA_MAYUSCULA * tamanoPx / 2f
                val centroCaja = (d.getLineTop(0) + d.getLineBottom(0)) / 2f
                assertTrue(
                    "$contexto: «$esperado» glifos descentrados (${(centroGlifos - centroCaja) / DENSIDAD} dp)",
                    kotlin.math.abs(centroGlifos - centroCaja) <= TOLERANCIA_DP * DENSIDAD,
                )
            }
            tamanos += d.layoutInput.style.fontSize.value
        }
        println("TAMANO $contexto actual = $tamanos sp (letra del test)")
        assertEquals("$contexto: la letra cambia con la nota: $tamanos", 1, tamanos.size)
    }

    private fun comprobarSiguiente(
        contexto: String,
        tarjetas: List<SemanticsNode>,
    ) {
        tarjetas.forEachIndexed { i, tarjeta ->
            val (elemento, simplificada) = casos[i]
            val hijos = descendientes(tarjeta)
            val etiquetados = hijos.filter { it.config.getOrNull(SemanticsProperties.TestTag) != null }
            etiquetados.forEach {
                assertTrue("$contexto: ${etiqueta(it)} se sale de la tarjeta", dentro(it, tarjeta))
            }
            val grado = gradoEnCifra(elemento, simplificada)
            val digito = etiquetados.firstOrNull { etiqueta(it) == ETIQUETA_NOTA_GRADO_PREFIJO + 1 }
            val frase = textoNota(elemento, simplificada).text
            assertEquals("$contexto: cifra de «$frase»", grado != null, digito != null)
            if (digito != null) {
                assertEquals("$contexto: la cifra va en una línea", 1, checkNotNull(disposicion(digito)).lineCount)
                val dd = checkNotNull(disposicion(digito))
                val tamanoPx =
                    dd.layoutInput.density.run {
                        dd.layoutInput.style.fontSize
                            .toPx()
                    }
                val centroCifra = digito.positionInRoot.y + dd.getLineBaseline(0) - ALTURA_MAYUSCULA * tamanoPx / 2f
                val desvio = kotlin.math.abs(centroCifra - centroY(tarjeta))
                assertTrue(
                    "$contexto: la cifra pintada no está centrada (${desvio / DENSIDAD} dp)",
                    desvio <= TOLERANCIA_DP * DENSIDAD,
                )
            }
            val iconos = etiquetados.filter { etiqueta(it) != ETIQUETA_NOTA_GRADO_PREFIJO + 1 }
            if (iconos.isNotEmpty()) {
                val arriba = iconos.minOf { it.positionInRoot.y }
                val abajo = iconos.maxOf { it.positionInRoot.y + it.size.height }
                val desvio = kotlin.math.abs((arriba + abajo) / 2f - centroY(tarjeta))
                assertTrue(
                    "$contexto: los iconos no están centrados (${desvio / DENSIDAD} dp)",
                    desvio <= TOLERANCIA_DP * DENSIDAD,
                )
            }
        }
    }

    private fun recorrer(
        ancho: Int,
        compacta: Boolean,
        combinaciones: List<Pair<Boolean, Float>>,
    ) {
        assertTrue("debería haber cientos de notas: ${casos.size}", casos.size > 300)
        combinaciones.forEach { (oscuro, letra) ->
            montar(ancho, compacta, oscuro, letra)
            val contexto = "ancho=$ancho compacta=$compacta oscuro=$oscuro letra=$letra"
            val actuales = etiquetados(ETIQUETA_NOTA_PREFIJO + 0)
            val siguientes = etiquetados(ETIQUETA_NOTA_PREFIJO + 1)
            val altoActual = alturaConstante("$contexto actual", actuales)
            val altoSiguiente = alturaConstante("$contexto siguiente", siguientes)
            assertEquals("$contexto: las dos tarjetas miden lo mismo", altoActual, altoSiguiente)
            comprobarActual(contexto, actuales, compacta)
            comprobarSiguiente(contexto, siguientes)
        }
    }

    @Test
    fun `en 368 dp todas las notas caben, la actual completa y la siguiente con cifra e iconos`() =
        recorrer(368, false, listOf(true to 1f, false to 1.3f))

    @Test
    fun `en 336 dp, el movil mas estrecho que soporta el diseno, tambien`() =
        recorrer(336, false, listOf(true to 1.3f, false to 1f))

    @Test
    fun `en apaisado, con la distancia a un lado, tambien`() = recorrer(640, true, listOf(true to 1f, false to 1.3f))
}
