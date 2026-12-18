package app.trombito.rallycopilot.ui.miscarreteras

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import app.trombito.rallycopilot.domain.tramos.DatosVia
import app.trombito.rallycopilot.motor.analisis.CurvasPorGrado
import app.trombito.rallycopilot.motor.analisis.FichaCarretera
import app.trombito.rallycopilot.motor.analisis.Marcha
import app.trombito.rallycopilot.motor.analisis.SentidoCarretera
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.vias.SentidoVia
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.ConEscalaDeFuente
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.comun.resumenFalso
import app.trombito.rallycopilot.ui.mistramos.agruparCarreteras
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val ESCALAS_LETRA = listOf(1.0f, 1.15f)
private val TEMAS = listOf(true, false)

/**
 * La lista de «Mis carreteras» y la ficha de una carretera en el Poco F3 (1080 × 2400 px a 440 dpi = 392 dp de ancho),
 * en tema oscuro y claro y con la letra normal y agrandada: ningún texto se corta, sale por la derecha ni se parte por
 * la mitad de una palabra.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h2400dp-440dpi")
class CarreterasTextosNoCortadosTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val mapaFalso: MapaDelCalor = { _, _, _, modificador ->
        Box(modificador.fillMaxSize().testTag("mapa-falso"))
    }

    private val trazos =
        listOf(TrazoCarretera(listOf(PuntoGeo(39.6, 2.9), PuntoGeo(39.61, 2.92)), pasadas = 6, velMediaKmh = 70.0))

    private fun carretera(
        id: String,
        ref: String?,
        nombre: String?,
        metros: Double,
        viajes: Int,
    ) = FichaCarretera(
        id = id,
        ref = ref,
        nombre = nombre,
        viajes = viajes,
        metros = metros,
        curvas = CurvasPorGrado(listOf(100, 200, 150, 90, 40, 20), escuadras = 3, horquillas = 5),
        ultimaVezMs = 1_700_000_000_000L,
        creciente = SentidoCarretera(viajes / 2 + 1, Marcha(metros / 2, 2_400_000L)),
        decreciente = SentidoCarretera(viajes / 2, Marcha(metros / 2, 2_700_000L)),
    )

    private val fichas =
        listOf(
            carretera("MA15", "Ma-15", "Autopista de Inca", 1_437_500.0, 1_234),
            carretera("MA2141", "Ma-2141", "Carretera de Sa Calobra", 33_000.0, 4),
            carretera("MA10", "Ma-10", "Carretera de Valldemossa", 310_000.0, 18),
            carretera("~CAMIDESACALOBRA", null, "Camí de Sa Calobra a Sant Elm", 850.0, 1),
            carretera("~CARRERDELSARQUEBISBE", null, "Carrer de l'Arquebisbe Joan Maura", 2_300.0, 2),
        )

    private val lista =
        MisCarreterasUiState(
            cargando = false,
            recorridos = 38,
            curvas = CurvasPorGrado(listOf(1_540, 12_300, 1_500, 900, 400, 200), escuadras = 3, horquillas = 5),
            trazos = trazos,
            fichas = fichas,
        )

    private fun tramo(
        id: String,
        desde: Double?,
        hasta: Double?,
        sentido: SentidoVia,
    ) = resumenFalso(
        id,
        pasadas = 6,
        mejorMs = 231_200L,
        mediaMs = 250_000L,
        idealMs = 227_500L,
        via = DatosVia("MA10", desde, hasta, sentido, "Sóller", null),
    )

    private val tramos =
        listOf(
            tramo("a", 0.0, 5.0, SentidoVia.CRECIENTE),
            tramo("b", 1.0, 4.0, SentidoVia.DECRECIENTE),
            tramo("sin-km", null, null, SentidoVia.DESCONOCIDO),
        )

    private val ficha =
        fichas.first { it.id == "MA10" }.copy(
            viajes = 1_234,
            metros = 437_500.0,
            curvas = CurvasPorGrado(listOf(1_540, 12_300, 1_500, 900, 400, 200), escuadras = 3, horquillas = 5),
        )

    private val estadoFicha =
        FichaCarreteraUiState(
            cargando = false,
            ficha = ficha,
            grupos = agruparCarreteras(tramos),
            regla = reglaDe(tramos),
            seleccionado = "a",
            trazos = trazos,
            ritmos =
                mapOf(
                    SentidoVia.CRECIENTE to listOf(60.0, 62.0, 64.0, 66.0, 68.0),
                    SentidoVia.DECRECIENTE to listOf(66.0, 70.0, 73.0, 75.0),
                ),
        )

    private fun hojas(nodo: SemanticsNode): List<SemanticsNode> = listOf(nodo) + nodo.children.flatMap(::hojas)

    private fun disposiciones(): List<TextLayoutResult> {
        val resultado = mutableListOf<TextLayoutResult>()
        hojas(banco.raiz()).forEach { n ->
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
            // Con textAlign Centro o Fin la línea se coloca dentro de un ancho mayor que el del texto: lo que cuenta es
            // lo que ocupa el texto, no dónde queda dentro de ese ancho.
            val ancho = d.getLineRight(i) - d.getLineLeft(i)
            if (ancho > d.size.width + 1f) fallos += "la línea $i sale por la derecha ($ancho > ${d.size.width})"
            if (d.isLineEllipsized(i)) fallos += "elipsis en la línea $i"
            val fin = d.getLineEnd(i)
            val partePalabra =
                i < d.lineCount - 1 && fin in 1 until texto.length && texto[fin - 1] != ' ' && texto[fin] != ' '
            if (partePalabra) fallos += "palabra partida entre las líneas $i y ${i + 1}"
        }
        return fallos
    }

    /** Comprueba los textos de la pantalla puesta y devuelve los que fallan, con el motivo. */
    private fun cortados(): List<String> =
        disposiciones()
            .map { it to problemas(it) }
            .filter { it.second.isNotEmpty() }
            .map { "«${it.first.layoutInput.text.text}» ${it.first.size} ${it.second}" }

    @Test
    fun `la lista no corta ningun texto en claro ni oscuro con la letra normal ni agrandada`() {
        TEMAS.forEach { oscuro ->
            ESCALAS_LETRA.forEach { escala ->
                banco.poner {
                    RallyCopilotTheme(darkTheme = oscuro) {
                        ConEscalaDeFuente(escala) {
                            MisCarreterasScreen(lista, AccionesMisCarreteras(), mapa = mapaFalso)
                        }
                    }
                }
                banco.pulsar(banco.conEtiqueta(ETIQUETA_CARRETERAS_CALLES))
                banco.esperar(500)
                val todas = disposiciones().map { it.layoutInput.text.text }
                val donde = "oscuro=$oscuro letra=$escala"
                assertTrue("sin filas medidas ($donde): $todas", todas.size >= 20)
                listOf("Calles · 2", "Uso", "Curvas", "Fecha", "Ma-2141").forEach {
                    assertTrue("falta «$it» ($donde) en $todas", it in todas)
                }
                val fallos = cortados()
                assertTrue("$donde: $fallos", fallos.isEmpty())
            }
        }
    }

    @Test
    fun `la ficha no corta ningun texto en claro ni oscuro con la letra normal ni agrandada`() {
        TEMAS.forEach { oscuro ->
            ESCALAS_LETRA.forEach { escala ->
                banco.poner {
                    RallyCopilotTheme(darkTheme = oscuro) {
                        ConEscalaDeFuente(escala) {
                            FichaCarreteraScreen(estadoFicha, AccionesFichaCarretera(), mapa = mapaFalso)
                        }
                    }
                }
                val todas = disposiciones().map { it.layoutInput.text.text }
                val donde = "oscuro=$oscuro letra=$escala"
                assertTrue("sin textos medidos ($donde): $todas", todas.size >= 20)
                listOf("viajes", "km/h", "c/km", "Sentidos", "Curvas", "Tramos", "Toca una franja").forEach {
                    assertTrue("falta «$it» ($donde) en $todas", it in todas)
                }
                val fallos = cortados()
                assertTrue("$donde: $fallos", fallos.isEmpty())
            }
        }
    }
}
