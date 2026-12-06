package app.trombito.rallycopilot.ui.mapa

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.ConLadoBotonMapa
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.comunidad.GrupoElegible
import app.trombito.rallycopilot.ui.comunidad.SalirJuntosUi
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** «Salir juntos» desde el mapa: un toque con el último grupo, pulsación larga (u hoja) para elegir otro. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class BotonSalirJuntosTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val amigos = GrupoElegible("g1", "Amigos")
    private val familia = GrupoElegible("g2", "Familia")
    private val salidas = mutableListOf<String>()
    private val acciones = AccionesSalirJuntos(onSalir = { salidas += it })

    private fun poner(salir: SalirJuntosUi) =
        banco.poner {
            RallyCopilotTheme(darkTheme = true) {
                ConLadoBotonMapa(Medidas.botonMapa) { BotonSalirJuntos(salir, acciones) }
            }
        }

    private fun largo(nodo: SemanticsNode) {
        checkNotNull(nodo.config.getOrNull(SemanticsActions.OnLongClick)) { "sin pulsación larga" }.action?.invoke()
        banco.reposo()
    }

    @Test
    fun `sin grupos no hay boton`() {
        poner(SalirJuntosUi())
        assertFalse(banco.hay(ETIQUETA_SALIR_JUNTOS_BOTON))
    }

    @Test
    fun `es un boton de 56 dp que nombra al grupo con el que sale`() {
        poner(SalirJuntosUi(grupos = listOf(amigos, familia), ultimoId = "g2"))
        val boton = banco.conEtiqueta(ETIQUETA_SALIR_JUNTOS_BOTON)
        assertEquals("Salir juntos con Familia", banco.descripcion(boton))
        assertTrue(boton.size.width >= 56 * 2.75f - 1 && boton.size.height >= 56 * 2.75f - 1)
        assertTrue(banco.pulsablesSinNombre().isEmpty())
    }

    @Test
    fun `sin haber salido nunca ofrece el primer grupo`() {
        poner(SalirJuntosUi(grupos = listOf(amigos, familia)))
        assertEquals("Salir juntos con Amigos", banco.descripcion(banco.conEtiqueta(ETIQUETA_SALIR_JUNTOS_BOTON)))
    }

    @Test
    fun `un toque empieza la salida con el ultimo grupo`() {
        poner(SalirJuntosUi(grupos = listOf(amigos, familia), ultimoId = "g2"))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_SALIR_JUNTOS_BOTON))
        assertEquals(listOf("g2"), salidas)
        assertFalse(banco.hay(ETIQUETA_SALIR_JUNTOS_HOJA))
    }

    @Test
    fun `la pulsacion larga abre la hoja y elegir otro grupo sale con el`() {
        poner(SalirJuntosUi(grupos = listOf(amigos, familia), ultimoId = "g2", conRutaGuiada = true))
        largo(banco.conEtiqueta(ETIQUETA_SALIR_JUNTOS_BOTON))
        assertTrue(banco.hay(ETIQUETA_SALIR_JUNTOS_HOJA))
        assertTrue(salidas.isEmpty())
        assertTrue(banco.todosLosTextos().contains("Se compartirá la ruta guiada."))
        val fila = banco.conEtiqueta(ETIQUETA_SALIR_JUNTOS_GRUPO + "g1")
        assertTrue("objetivo de 48 dp", fila.size.height >= 48 * 2.75f - 1)
        banco.pulsar(fila)
        assertEquals(listOf("g1"), salidas)
        assertFalse(banco.hay(ETIQUETA_SALIR_JUNTOS_HOJA))
    }

    @Test
    fun `sin ruta guiada la hoja no habla de compartirla`() {
        poner(SalirJuntosUi(grupos = listOf(amigos, familia)))
        largo(banco.conEtiqueta(ETIQUETA_SALIR_JUNTOS_BOTON))
        assertFalse(banco.todosLosTextos().contains("Se compartirá la ruta guiada."))
    }

    @Test
    fun `mientras convoca el boton no se pulsa`() {
        poner(SalirJuntosUi(grupos = listOf(amigos), ocupado = true))
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_SALIR_JUNTOS_BOTON)))
    }
}
