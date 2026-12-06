package app.trombito.rallycopilot.ui.copiloto

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import app.trombito.rallycopilot.motor.voz.ModoCopiloto
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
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

private const val DENSIDAD = 2.75f
private val NOMBRES = listOf("Silencio", "Solo alertas", "Notas", "Completo")

/** Dónde se pone el menú del casco respecto a su botón: a la izquierda, centrado y sin salirse de la ventana. */
class PosicionALaIzquierdaTest {
    private val posicion = PosicionALaIzquierda(separacion = 10)
    private val ventana = IntSize(1080, 2000)
    private val menu = IntSize(400, 500)

    private fun donde(
        ancla: IntRect,
        contenido: IntSize = menu,
    ) = posicion.calculatePosition(ancla, ventana, LayoutDirection.Ltr, contenido)

    @Test
    fun `va a la izquierda del boton con la separacion y centrado en vertical`() {
        assertEquals(IntOffset(490, 800), donde(IntRect(900, 1000, 1000, 1100)))
    }

    @Test
    fun `no se sale por arriba ni por abajo`() {
        assertEquals(10, donde(IntRect(900, 0, 1000, 100)).y)
        assertEquals(2000 - 500 - 10, donde(IntRect(900, 1900, 1000, 2000)).y)
    }

    @Test
    fun `no se sale por la izquierda`() {
        assertEquals(10, donde(IntRect(100, 1000, 200, 1100), IntSize(1000, 500)).x)
    }
}

/**
 * El botón del casco y su menú de modos a 392 dp y 440 dpi, en tema oscuro y claro: el botón enseña el icono del modo,
 * al tocarlo sale un menú con los cuatro modos (icono y nombre, el actual marcado), elegir uno lo aplica y lo cierra.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class MenuModoCopilotoTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val elegidos = mutableListOf<ModoCopiloto>()

    private fun poner(
        oscuro: Boolean,
        modo: ModoCopiloto = ModoCopiloto.NOTAS,
    ) {
        banco.poner {
            // Un popup vive en otra ventana que el banco no lee: se dibuja en línea.
            CompositionLocalProvider(LocalMenuModoEnLinea provides true) {
                RallyCopilotTheme(darkTheme = oscuro) {
                    var abierto by remember { mutableStateOf(false) }
                    BotonModoCopiloto(modo, abierto, { abierto = it }, { elegidos += it })
                }
            }
        }
    }

    private fun abrir() = banco.pulsar(banco.conEtiqueta(ETIQUETA_MODO_BOTON))

    private fun comprobarMenu(oscuro: Boolean) {
        poner(oscuro)
        assertFalse("cerrado no hay menú", banco.hay(ETIQUETA_MODO_MENU))
        val boton = banco.conEtiqueta(ETIQUETA_MODO_BOTON)
        val lado = 48 * DENSIDAD
        assertTrue("el botón mide ${boton.size}", boton.size.width >= lado && boton.size.height >= lado)
        abrir()
        assertTrue(banco.hay(ETIQUETA_MODO_MENU))
        assertEquals(NOMBRES, banco.textos(banco.conEtiqueta(ETIQUETA_MODO_MENU)))
        val opciones = banco.etiquetas(ETIQUETA_MODO_PREFIJO)
        assertEquals(ModoCopiloto.entries.size, opciones.size)
        opciones.forEach {
            val nodo = banco.conEtiqueta(it)
            assertTrue("$it mide ${nodo.size}", nodo.size.height >= 48 * DENSIDAD - 1f)
            assertEquals(Role.RadioButton, nodo.config.getOrNull(SemanticsProperties.Role))
            assertTrue("$it se puede pulsar", banco.esPulsable(nodo))
        }
        assertEquals(NOMBRES, opciones.map { banco.descripcion(banco.conEtiqueta(it)) })
        assertEquals("Seleccionado", banco.descripcionEstado(ETIQUETA_MODO_PREFIJO + "notas"))
        val otro = banco.conEtiqueta(ETIQUETA_MODO_PREFIJO + "completo")
        assertNull(otro.config.getOrNull(SemanticsProperties.StateDescription))
        assertTrue(banco.pulsablesSinNombre().isEmpty())
    }

    @Test
    fun `el casco abre el menu con los cuatro modos en oscuro`() = comprobarMenu(oscuro = true)

    @Test
    fun `el casco abre el menu con los cuatro modos en claro`() = comprobarMenu(oscuro = false)

    @Test
    fun `elegir un modo llama a onModo y cierra el menu`() {
        poner(oscuro = true)
        abrir()
        banco.pulsar(banco.conEtiqueta(ETIQUETA_MODO_PREFIJO + "completo"))
        assertEquals(listOf(ModoCopiloto.COMPLETO), elegidos)
        assertFalse(banco.hay(ETIQUETA_MODO_MENU))
        abrir()
        banco.pulsar(banco.conEtiqueta(ETIQUETA_MODO_PREFIJO + "silencio"))
        assertEquals(listOf(ModoCopiloto.COMPLETO, ModoCopiloto.SILENCIO), elegidos)
        assertFalse(banco.hay(ETIQUETA_MODO_MENU))
    }

    @Test
    fun `volver a tocar el casco cierra el menu sin elegir nada`() {
        poner(oscuro = false)
        abrir()
        assertTrue(banco.hay(ETIQUETA_MODO_MENU))
        abrir()
        assertFalse(banco.hay(ETIQUETA_MODO_MENU))
        assertTrue(elegidos.isEmpty())
    }

    @Test
    fun `el boton muestra el icono del modo actual, tambien en silencio`() {
        ModoCopiloto.entries.forEach { modo ->
            poner(oscuro = true, modo = modo)
            val esperado = listOf(ETIQUETA_MODO_ICONO_PREFIJO + modo.name.lowercase())
            assertEquals("icono con $modo", esperado, banco.etiquetas(ETIQUETA_MODO_ICONO_PREFIJO))
        }
    }

    @Test
    fun `el boton se marca activo mientras el menu esta abierto`() {
        poner(oscuro = true)
        val antes = banco.conEtiqueta(ETIQUETA_MODO_BOTON).config.getOrNull(SemanticsProperties.Selected)
        assertEquals(false, antes)
        abrir()
        assertEquals(true, banco.conEtiqueta(ETIQUETA_MODO_BOTON).config.getOrNull(SemanticsProperties.Selected))
    }
}
