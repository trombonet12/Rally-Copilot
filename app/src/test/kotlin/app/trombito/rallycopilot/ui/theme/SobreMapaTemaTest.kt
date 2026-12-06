package app.trombito.rallycopilot.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.mapa.cuaderno.bordeHoja
import app.trombito.rallycopilot.ui.mapa.cuaderno.papelHoja
import app.trombito.rallycopilot.ui.navegacion.guiado.ColoresGuiado
import app.trombito.rallycopilot.ui.navegacion.notas.bordeNota
import app.trombito.rallycopilot.ui.navegacion.notas.colorNota
import app.trombito.rallycopilot.ui.navegacion.notas.fondoNota
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val MIN_AA = 4.5
private const val LUMINANCIA_CLARA = 0.5f

/**
 * Los botones, paneles, cuaderno y notas que flotan sobre el mapa siguen el tema: en oscuro son el carbón de siempre;
 * en claro, superficies claras con texto oscuro y latón. Y en los dos, los textos cumplen AA (>= 4,5:1) incluso con un
 * panel translúcido sobre el peor mapa posible (todo negro o todo blanco).
 */
@RunWith(RobolectricTestRunner::class)
class SobreMapaTemaTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    @Suppress("LongParameterList") // una foto de todos los colores del tema a comparar
    private class Tokens(
        val panel: Color,
        val panelOpaco: Color,
        val texto: Color,
        val textoSecundario: Color,
        val acento: Color,
        val carbonGuiado: Color,
        val papel: Color,
        val bordeHoja: Color,
        val notaActiva: Color,
        val notaNormal: Color,
        val notaCuidado: Color,
        val fondoActiva: Color,
        val fondoNormal: Color,
        val bordeActiva: Color,
        val colores: ColoresRally,
        val tertiary: Color,
    )

    private fun capturar(oscuro: Boolean): Tokens {
        var tokens: Tokens? = null
        banco.poner {
            RallyCopilotTheme(darkTheme = oscuro) {
                tokens =
                    Tokens(
                        panel = SobreMapa.panel,
                        panelOpaco = SobreMapa.panelOpaco,
                        texto = SobreMapa.texto,
                        textoSecundario = SobreMapa.textoSecundario,
                        acento = SobreMapa.acento,
                        carbonGuiado = ColoresGuiado.Carbon,
                        papel = papelHoja(),
                        bordeHoja = bordeHoja(),
                        notaActiva = colorNota(cuidado = false, activa = true),
                        notaNormal = colorNota(cuidado = false, activa = false),
                        notaCuidado = colorNota(cuidado = true, activa = false),
                        fondoActiva = fondoNota(true),
                        fondoNormal = fondoNota(false),
                        bordeActiva = bordeNota(true),
                        colores = LocalColoresRally.current,
                        tertiary = MaterialTheme.colorScheme.tertiary,
                    )
            }
        }
        return checkNotNull(tokens)
    }

    private fun ratio(
        a: Color,
        b: Color,
    ): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** Contraste del [texto] sobre el [fondo] pintado encima del peor mapa posible (negro o blanco). */
    private fun peorContraste(
        texto: Color,
        fondo: Color,
    ): Double =
        listOf(Color.Black, Color.White).minOf { mapa ->
            val base = fondo.compositeOver(mapa)
            ratio(texto.compositeOver(base), base)
        }

    private fun comprobarAa(
        nombre: String,
        t: Tokens,
    ) {
        val c = t.colores
        val casos =
            mapOf(
                "texto/panel" to peorContraste(t.texto, t.panel),
                "textoSecundario/panel" to peorContraste(t.textoSecundario, t.panel),
                "acento/panel" to peorContraste(t.acento, t.panel),
                "texto/panelOpaco" to peorContraste(t.texto, t.panelOpaco),
                "acento/panelOpaco" to peorContraste(t.acento, t.panelOpaco),
                "aviso/panelOpaco" to peorContraste(c.aviso, t.panelOpaco),
                "deltaMejor/panelOpaco" to peorContraste(c.deltaMejor, t.panelOpaco),
                "deltaPeor/panelOpaco" to peorContraste(c.deltaPeor, t.panelOpaco),
                "tertiary/panel" to peorContraste(t.tertiary, t.panel),
                "texto/papel" to peorContraste(t.texto, t.papel),
                "acento/papel" to peorContraste(t.acento, t.papel),
                "aviso/papel" to peorContraste(c.aviso, t.papel),
                "notaNormal/fondoNormal" to peorContraste(t.notaNormal, t.fondoNormal),
                "notaActiva/fondoActiva" to peorContraste(t.notaActiva, t.fondoActiva),
                "notaCuidado/fondoNormal" to peorContraste(t.notaCuidado, t.fondoNormal),
                "notaCuidado/fondoActiva" to peorContraste(t.notaCuidado, t.fondoActiva),
                "texto/fondoActiva" to peorContraste(t.texto, t.fondoActiva),
                // El texto que va sobre un chip relleno con el color del delta usa el panel como tinta.
                "panelOpaco/deltaMejor" to ratio(t.carbonGuiado, c.deltaMejor),
                "panelOpaco/deltaPeor" to ratio(t.carbonGuiado, c.deltaPeor),
            )
        val fallos = casos.filterValues { it < MIN_AA }.mapValues { "%.2f".format(it.value) }
        assertTrue("$nombre: contraste < $MIN_AA en $fallos", fallos.isEmpty())
    }

    @Test
    fun `en oscuro siguen siendo el carbon de siempre`() {
        val t = capturar(oscuro = true)
        assertEquals(CarbonTranslucido, t.panel)
        assertEquals(CarbonOpaco, t.panelOpaco)
        assertEquals(CarbonOpaco, t.carbonGuiado)
        assertEquals(TextoSobreCarbon, t.texto)
        assertEquals(TextoSecundarioSobreCarbon, t.textoSecundario)
        assertEquals(AmbarSobreCarbon, t.acento)
        comprobarAa("oscuro", t)
    }

    @Test
    fun `en claro los paneles son superficies claras con texto oscuro y laton`() {
        val t = capturar(oscuro = false)
        assertTrue("panel claro: ${t.panelOpaco}", t.panelOpaco.luminance() > LUMINANCIA_CLARA)
        assertTrue("panel translucido", t.panel.alpha < 1f)
        assertTrue("panel translucido claro: ${t.panel}", t.panel.luminance() > LUMINANCIA_CLARA)
        assertTrue("papel del cuaderno claro: ${t.papel}", t.papel.luminance() > LUMINANCIA_CLARA)
        assertTrue("fondo de nota claro: ${t.fondoNormal}", t.fondoNormal.luminance() > LUMINANCIA_CLARA)
        assertTrue("fondo de nota activa claro: ${t.fondoActiva}", t.fondoActiva.luminance() > LUMINANCIA_CLARA)
        assertTrue("texto oscuro: ${t.texto}", t.texto.luminance() < LUMINANCIA_CLARA)
        assertTrue("acento (laton oscuro) legible: ${t.acento}", t.acento.luminance() < LUMINANCIA_CLARA)
        assertEquals(LightColors.primary, t.acento)
        assertEquals(RallyClaro, t.colores)
        comprobarAa("claro", t)
    }

    @Test
    fun `los dos temas no comparten fondos ni textos de panel`() {
        val oscuro = capturar(oscuro = true)
        val claro = capturar(oscuro = false)
        assertNotEquals(oscuro.panel, claro.panel)
        assertNotEquals(oscuro.panelOpaco, claro.panelOpaco)
        assertNotEquals(oscuro.texto, claro.texto)
        assertNotEquals(oscuro.acento, claro.acento)
        assertNotEquals(oscuro.papel, claro.papel)
        assertNotEquals(oscuro.bordeHoja, claro.bordeHoja)
        assertNotEquals(oscuro.fondoActiva, claro.fondoActiva)
        assertNotEquals(oscuro.bordeActiva, claro.bordeActiva)
    }
}
