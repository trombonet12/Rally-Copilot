package app.trombito.rallycopilot.ui.resumen

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import app.trombito.rallycopilot.domain.fuerzas.EstiloConduccion
import app.trombito.rallycopilot.motor.fuerzas.PicoG
import app.trombito.rallycopilot.motor.fuerzas.RosaG
import app.trombito.rallycopilot.motor.fuerzas.TipoPicoG
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.ConEscalaDeFuente
import app.trombito.rallycopilot.ui.comun.ETIQUETA_ROSA_G
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.fuerzas.estiloDePrueba
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val TEMAS = listOf(true, false)
private val ESCALAS_LETRA = listOf(1.0f, 1.15f)

/**
 * Las tarjetas «Fuerzas G» y «Picos» del resumen en el Poco F3 (392 dp a 440 dpi), en tema claro y oscuro: contenido,
 * viaje antiguo sin rosa, enfoque de un pico en el mapa y ningún texto cortado.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h2400dp-440dpi")
class FuerzasGViajeTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val enfoquesDelMapa = mutableListOf<Int?>()
    private val mapaFalso: MapaDelResumen = { _, _, _, enfocado, modificador ->
        enfoquesDelMapa += enfocado
        Box(modificador)
    }
    private val estado =
        ResumenViajeUiState(cargando = false, viaje = FixtureResumen.viaje(), estiloMapaJson = "{\"version\":8}")

    private val picos =
        listOf(
            PicoG(TipoPicoG.ACELERACION, 0.24, 180.0, 39.60, 2.90),
            PicoG(TipoPicoG.FRENADA_EN_CURVA_DERECHA, 0.43, 720.0, 39.61, 2.91),
            PicoG(TipoPicoG.CURVA_IZQUIERDA, 0.39, 1_620.0, 39.62, 2.93),
        )

    /** Casi todo el tiempo frenando con la fuerza sentida a la izquierda (7): frenando en curva a derechas. */
    private val rosa =
        RosaG(
            List(RosaG.CELDAS) { celda ->
                when (celda) {
                    RosaG.FRENADA_IZQUIERDA * RosaG.NIVELES + 1 -> 30.0
                    2 -> 8.0
                    else -> 0.0
                }
            },
        )

    private fun conRosa(
        suavidad: Int = 82,
        bruscas: Triple<Int, Int, Int> = Triple(5, 2, 10),
    ): EstiloConduccion =
        estiloDePrueba(suavidad).copy(
            frenadasBruscas = bruscas.first,
            aceleracionesBruscas = bruscas.second,
            curvasBruscas = bruscas.third,
            rosa = rosa,
            picos = picos,
        )

    private fun poner(
        estilo: EstiloConduccion?,
        oscuro: Boolean = true,
        escala: Float = 1.0f,
    ) = banco.poner {
        RallyCopilotTheme(darkTheme = oscuro) {
            ConEscalaDeFuente(escala) { ResumenViajeScreen(estado, {}, mapaFalso, estiloViaje = estilo) }
        }
    }

    private fun textosDe(etiqueta: String) = banco.textos(banco.conEtiqueta(etiqueta))

    @Test
    fun `con rosa enseña suavidad, bruscas, la rosa y hacia donde fue mas tiempo en claro y oscuro`() {
        TEMAS.forEach { oscuro ->
            poner(conRosa(), oscuro)
            val modo = "oscuro=$oscuro"
            assertTrue(modo, textosDe(ETIQUETA_RESUMEN_SUAVIDAD).containsAll(listOf("82", "Suave")))
            assertTrue(modo, textosDe(ETIQUETA_RESUMEN_BRUSCAS).containsAll(listOf("5", "2", "10")))
            assertTrue(modo, banco.hay(ETIQUETA_ROSA_G))
            assertEquals(
                modo,
                listOf("Más tiempo: frenando en curva a derechas"),
                textosDe(ETIQUETA_RESUMEN_MAS_TIEMPO),
            )
            assertFalse(modo, banco.hay(ETIQUETA_RESUMEN_SIN_ROSA))
        }
    }

    @Test
    fun `los picos salen de mayor a menor con su g y su minuto, y la linea de tiempo`() {
        poner(conRosa())
        // Ordenados por g: 0,43 (min 12), 0,39 (min 27) y 0,24 (min 3).
        assertTrue(textosDe(ETIQUETA_RESUMEN_PICO_PREFIJO + 0).containsAll(listOf("1", "0,43 g", "min 12")))
        assertTrue(textosDe(ETIQUETA_RESUMEN_PICO_PREFIJO + 1).containsAll(listOf("2", "0,39 g", "min 27")))
        assertTrue(textosDe(ETIQUETA_RESUMEN_PICO_PREFIJO + 2).containsAll(listOf("3", "0,24 g", "min 3")))
        assertTrue(textosDe(ETIQUETA_RESUMEN_PICOS_LINEA).containsAll(listOf("0", "40 min")))
        val descripcion = banco.descripcion(banco.conEtiqueta(ETIQUETA_RESUMEN_PICO_PREFIJO + 0))
        assertEquals("Pico 1: frenada en curva a derechas, 0,43 g, minuto 12. Ver en el mapa", descripcion)
    }

    @Test
    fun `tocar un pico lo enfoca en el mapa y tocarlo otra vez lo suelta`() {
        poner(conRosa())
        assertEquals(null, enfoquesDelMapa.last())
        banco.pulsar(banco.conEtiqueta(ETIQUETA_RESUMEN_PICO_PREFIJO + 1))
        assertEquals(1, enfoquesDelMapa.last())
        assertEquals("Mostrado en el mapa", banco.descripcionEstado(ETIQUETA_RESUMEN_PICO_PREFIJO + 1))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_RESUMEN_PICO_PREFIJO + 1))
        assertEquals(null, enfoquesDelMapa.last())
    }

    @Test
    fun `sin bruscas sale un solo chip en vez de tres ceros`() {
        poner(conRosa(bruscas = Triple(0, 0, 0)))
        assertTrue(banco.hay(ETIQUETA_RESUMEN_SIN_BRUSCAS))
        assertFalse(banco.hay(ETIQUETA_RESUMEN_BRUSCAS))
        assertTrue(textosDe(ETIQUETA_RESUMEN_SIN_BRUSCAS).contains("Sin bruscas"))
    }

    @Test
    fun `un viaje anterior sin rosa enseña sus maximos como barras y avisa`() {
        TEMAS.forEach { oscuro ->
            poner(estiloDePrueba(suavidad = 82), oscuro)
            val textos = textosDe(ETIQUETA_RESUMEN_ESTILO)
            assertTrue("oscuro=$oscuro: $textos", textos.containsAll(listOf("0,52 g", "0,31 g", "0,60 g")))
            assertEquals(listOf("Sin rosa: viaje anterior a la 2.4"), textosDe(ETIQUETA_RESUMEN_SIN_ROSA))
            assertFalse(banco.hay(ETIQUETA_ROSA_G))
            assertFalse(banco.hay(ETIQUETA_RESUMEN_MAS_TIEMPO))
            assertFalse(banco.hay(ETIQUETA_RESUMEN_PICOS))
        }
    }

    @Test
    fun `sin datos de fuerzas no sale ninguna de las dos tarjetas`() {
        poner(null)
        assertFalse(banco.hay(ETIQUETA_RESUMEN_ESTILO))
        assertFalse(banco.hay(ETIQUETA_RESUMEN_PICOS))
    }

    @Test
    fun `un viaje con rosa pero sin picos no enseña la lista de picos`() {
        poner(conRosa().copy(picos = emptyList()))
        assertTrue(banco.hay(ETIQUETA_ROSA_G))
        assertFalse(banco.hay(ETIQUETA_RESUMEN_PICOS))
    }

    private fun hojas(nodo: SemanticsNode): List<SemanticsNode> = listOf(nodo) + nodo.children.flatMap(::hojas)

    private fun disposiciones(): List<TextLayoutResult> {
        val resultado = mutableListOf<TextLayoutResult>()
        // Solo lo de este frente: tarjetas de fuerzas, cifras y llegada (las placas de carretera son de otro frente).
        val etiquetas =
            listOf(ETIQUETA_RESUMEN_ESTILO, ETIQUETA_RESUMEN_PICOS, ETIQUETA_RESUMEN_CABECERA, ETIQUETA_RESUMEN_LLEGADA)
        etiquetas.filter { banco.hay(it) }.flatMap { hojas(banco.conEtiqueta(it)) }.forEach { n ->
            n.config
                .getOrNull(SemanticsActions.GetTextLayoutResult)
                ?.action
                ?.invoke(resultado)
        }
        return resultado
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

    private fun cortados(): List<String> =
        disposiciones()
            .map { it to problemas(it) }
            .filter { it.second.isNotEmpty() }
            .map { "«${it.first.layoutInput.text.text}» ${it.first.size} ${it.second}" }

    @Test
    fun `a 440 dpi no se corta ningun texto del resumen, con y sin rosa, en claro y oscuro`() {
        val estilos =
            listOf(
                "con rosa" to conRosa(),
                "sin rosa" to estiloDePrueba(82),
                "sin bruscas" to conRosa(bruscas = Triple(0, 0, 0)),
            )
        TEMAS.forEach { oscuro ->
            ESCALAS_LETRA.forEach { escala ->
                estilos.forEach { (nombre, estilo) ->
                    poner(estilo, oscuro, escala)
                    val fallos = cortados()
                    assertTrue("$nombre, oscuro=$oscuro, letra=$escala: $fallos", fallos.isEmpty())
                }
            }
        }
    }
}
