package app.trombito.rallycopilot.ui.comun

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.ui.perfil.vitrina.textosCortados
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Los componentes del perfil (anillo, línea, chip de delta, fila de barra y barra apilada) a 440 dpi en tema oscuro y
 * claro: su API y su semántica para TalkBack, los casos límite y que ningún texto salga cortado con cifras largas.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h2400dp-440dpi")
class ComponentesPerfilWrcTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val temas = listOf(true, false)

    private fun poner(
        oscuro: Boolean,
        contenido: @Composable () -> Unit,
    ) {
        banco.poner { RallyCopilotTheme(darkTheme = oscuro) { Column(Modifier.width(344.dp)) { contenido() } } }
    }

    private fun rango(etiqueta: String): ProgressBarRangeInfo? =
        banco.conEtiqueta(etiqueta).config.getOrNull(SemanticsProperties.ProgressBarRangeInfo)

    // AnilloWrc

    @Test
    fun `el anillo con descripcion se anuncia como barra de progreso`() {
        temas.forEach { oscuro ->
            poner(oscuro) { AnilloWrc(0.42f, Modifier.testTag("anillo"), descripcion = "Nivel Piloto, 42 %") }
            assertEquals("Nivel Piloto, 42 %", banco.descripcion(banco.conEtiqueta("anillo")))
            assertEquals(0.42f, rango("anillo")?.current)
            assertEquals(0f..1f, rango("anillo")?.range)
        }
    }

    @Test
    fun `el progreso del anillo se acota entre cero y uno`() {
        poner(oscuro = true) {
            AnilloWrc(1.7f, Modifier.testTag("pasado"), descripcion = "a")
            AnilloWrc(-0.3f, Modifier.testTag("negativo"), descripcion = "b")
        }
        assertEquals(1f, rango("pasado")?.current)
        assertEquals(0f, rango("negativo")?.current)
    }

    @Test
    fun `el anillo sin descripcion es decorativo y su contenido se ve`() {
        temas.forEach { oscuro ->
            poner(oscuro) {
                AnilloWrc(0.5f, Modifier.testTag("anillo")) { Text("50 %") }
            }
            assertNull(rango("anillo"))
            assertTrue("50 %" in banco.todosLosTextos())
            assertEquals(92f, banco.conEtiqueta("anillo").anchoDp(), 0.6f)
        }
    }

    // Sparkline

    @Test
    fun `la linea mide lo pedido y es decorativa salvo que se le de descripcion`() {
        temas.forEach { oscuro ->
            poner(oscuro) {
                Sparkline(listOf(5.0, 3.0, 4.0, 1.0), Modifier.testTag("deco"), ancho = 56.dp, alto = 24.dp)
                Sparkline(listOf(1.0, 2.0), Modifier.testTag("dicha"), descripcion = "Sube")
            }
            assertEquals(56f, banco.conEtiqueta("deco").anchoDp(), 0.6f)
            assertEquals(24f, banco.conEtiqueta("deco").altoDp(), 0.6f)
            assertNull(banco.descripcion(banco.conEtiqueta("deco")))
            assertEquals("Sube", banco.descripcion(banco.conEtiqueta("dicha")))
        }
    }

    @Test
    fun `la linea no rompe con menos de dos valores, con todos iguales ni con area`() {
        poner(oscuro = true) {
            Sparkline(emptyList(), Modifier.testTag("vacia"))
            Sparkline(listOf(2.0), Modifier.testTag("uno"))
            Sparkline(listOf(3.0, 3.0, 3.0), Modifier.testTag("plana"), color = Color.Red, area = true)
        }
        listOf("vacia", "uno", "plana").forEach { assertTrue(it, banco.hay(it)) }
    }

    // ChipDelta

    @Test
    fun `sin descripcion el chip dice el sentido y el valor`() {
        poner(oscuro = true) {
            ChipDelta("18 %", SentidoDelta.SUBE, true, Modifier.testTag("sube"))
            ChipDelta("9,8 s", SentidoDelta.BAJA, true, Modifier.testTag("baja"))
            ChipDelta("0 s", SentidoDelta.IGUAL, null, Modifier.testTag("igual"))
            ChipDelta("4", SentidoDelta.SUBE, false, Modifier.testTag("propia"), descripcion = "Cuatro más")
        }
        assertEquals("Sube 18 %", banco.descripcion(banco.conEtiqueta("sube")))
        assertEquals("Baja 9,8 s", banco.descripcion(banco.conEtiqueta("baja")))
        assertEquals("0 s", banco.descripcion(banco.conEtiqueta("igual")))
        assertEquals("Cuatro más", banco.descripcion(banco.conEtiqueta("propia")))
    }

    @Test
    fun `el chip con cifras largas no corta el texto en los dos temas`() {
        temas.forEach { oscuro ->
            poner(oscuro) {
                ChipDelta("12.345", SentidoDelta.SUBE, true)
                ChipDelta("1:12:45", SentidoDelta.BAJA, true)
                ChipDelta("100 %", SentidoDelta.BAJA, false)
            }
            assertTrue("oscuro=$oscuro: ${banco.textosCortados()}", banco.textosCortados().isEmpty())
        }
    }

    // FilaBarra

    @Test
    fun `la fila se lee de una vez y su barra lleva el rango acotado`() {
        temas.forEach { oscuro ->
            poner(oscuro) {
                FilaBarra(
                    descripcion = "Frenada 0,42 g, umbral 0,30 g",
                    modifier = Modifier.testTag("fila"),
                    progreso = 1.4f,
                    etiqueta = "Frenada",
                    valor = "0,42 g",
                    marca = 0.5f,
                )
            }
            val nodo = banco.conEtiqueta("fila")
            assertEquals("Frenada 0,42 g, umbral 0,30 g", banco.descripcion(nodo))
            assertEquals(1f, rango("fila")?.current)
            assertTrue("Frenada" in banco.textos(nodo))
            assertTrue("0,42 g" in banco.textos(nodo))
        }
    }

    @Test
    fun `una fila de partes no anuncia progreso`() {
        poner(oscuro = true) {
            FilaBarra(
                descripcion = "Autovía 40 %, secundaria 60 %",
                modifier = Modifier.testTag("fila"),
                etiqueta = "Vías",
                partes = listOf(ParteBarra(0.4f, Color.Red), ParteBarra(0.6f, Color.Blue)),
            )
        }
        assertNull(rango("fila"))
        assertEquals("Autovía 40 %, secundaria 60 %", banco.descripcion(banco.conEtiqueta("fila")))
    }

    @Test
    fun `la fila mide 32 dp y una pulsable puede pedir 48`() {
        temas.forEach { oscuro ->
            poner(oscuro) {
                FilaBarra("a", Modifier.testTag("normal"), etiqueta = "Uno", valor = "1")
                FilaBarra("b", Modifier.testTag("tactil"), etiqueta = "Dos", valor = "2", altoMinimo = 48.dp)
            }
            assertTrue(banco.conEtiqueta("normal").altoDp() in 31.9f..47f)
            assertTrue(banco.conEtiqueta("tactil").altoDp() >= 47.9f)
        }
    }

    @Test
    fun `la fila con placa, valor largo y secundario no corta ningun texto`() {
        temas.forEach { oscuro ->
            poner(oscuro) {
                FilaBarra(
                    descripcion = "Ma-10, 1.234 km, 128 veces",
                    placa = "Ma-10",
                    progreso = 0.8f,
                    valor = "1.234 km",
                    secundario = "128 veces",
                )
                FilaBarra(
                    descripcion = "Autovía",
                    etiqueta = "Autovía",
                    progreso = 0.2f,
                    valor = "12.345",
                )
            }
            assertTrue("oscuro=$oscuro: ${banco.textosCortados()}", banco.textosCortados().isEmpty())
        }
    }

    // BarraApilada

    @Test
    fun `la leyenda solo lleva las partes que pesan algo`() {
        poner(oscuro = true) {
            BarraApilada(
                partes =
                    listOf(
                        ParteBarra(0.7f, Color.Red, "Dentro 70 %"),
                        ParteBarra(0f, Color.Green, "Nada 0 %"),
                        ParteBarra(0.3f, Color.Blue, "Sobre 30 %"),
                    ),
                conLeyenda = true,
            )
        }
        val textos = banco.todosLosTextos()
        assertTrue("Dentro 70 %" in textos)
        assertTrue("Sobre 30 %" in textos)
        assertFalse("Nada 0 %" in textos)
    }

    @Test
    fun `la barra apilada aguanta todo a cero y una parte minuscula`() {
        poner(oscuro = false) {
            BarraApilada(listOf(ParteBarra(0f, Color.Red), ParteBarra(0f, Color.Blue)), Modifier.testTag("ceros"))
            BarraApilada(listOf(ParteBarra(0.00001f, Color.Red), ParteBarra(1f, Color.Blue)), Modifier.testTag("fino"))
            BarraApilada(emptyList(), Modifier.testTag("sin"), conLeyenda = true)
        }
        listOf("ceros", "fino", "sin").forEach { assertTrue(it, banco.hay(it)) }
    }

    @Test
    fun `una leyenda larga se parte en filas sin cortar texto`() {
        temas.forEach { oscuro ->
            poner(oscuro) {
                LeyendaPartes(
                    listOf(
                        ParteBarra(0.4f, Color.Red, "Secundarias 40 %"),
                        ParteBarra(0.3f, Color.Blue, "Principales 30 %"),
                        ParteBarra(0.2f, Color.Green, "Autovías 20 %"),
                        ParteBarra(0.1f, Color.Gray, "Urbanas 10 %"),
                    ),
                )
            }
            assertTrue("oscuro=$oscuro: ${banco.textosCortados()}", banco.textosCortados().isEmpty())
            assertEquals(4, banco.todosLosTextos().size)
        }
    }
}
