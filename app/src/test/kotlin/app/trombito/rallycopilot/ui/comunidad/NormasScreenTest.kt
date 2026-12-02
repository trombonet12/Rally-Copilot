package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import app.trombito.rallycopilot.motor.comunidad.PaletaMiembros
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Pantalla alta: los bloques desplazables solo componen lo que cabe.
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1600dp-xxhdpi")
class NormasScreenTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private fun poner(
        estado: NormasUiState,
        acciones: AccionesNormas = AccionesNormas(),
        oscuro: Boolean = true,
    ) = banco.poner { RallyCopilotTheme(darkTheme = oscuro) { NormasScreen(estado, acciones) } }

    @Test
    fun `las normas dicen trafico, que se comparte, con quien y donde se queda`() {
        poner(NormasUiState())
        val textos = banco.todosLosTextos().joinToString(" ")
        assertTrue(textos, "normas de tráfico" in textos)
        assertTrue(textos, "coordenadas" in textos)
        assertTrue(textos, "miembros de tus grupos" in textos)
        assertTrue(textos, "No hay servidor" in textos)
        assertTrue(banco.hay(ETIQUETA_NORMAS_LISTA))
        assertFalse(banco.hay(ETIQUETA_IDENTIDAD))
    }

    @Test
    fun `aceptar las normas llama a su callback`() {
        var aceptadas = 0
        poner(NormasUiState(), AccionesNormas(onAceptarNormas = { aceptadas++ }))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_NORMAS_ACEPTAR))
        assertEquals(1, aceptadas)
    }

    @Test
    fun `la identidad enseña los ocho colores de la paleta con su nombre y marca el elegido`() {
        poner(NormasUiState(paso = PasoNormas.IDENTIDAD, color = PaletaMiembros.colores[3]))
        assertEquals(8, banco.etiquetas(ETIQUETA_COLOR_PREFIJO).size)
        assertEquals("Rojo", banco.descripcion(banco.conEtiqueta(ETIQUETA_COLOR_PREFIJO + 0)))
        assertEquals("Verde", banco.descripcion(banco.conEtiqueta(ETIQUETA_COLOR_PREFIJO + 3)))
        val elegido = banco.conEtiqueta(ETIQUETA_COLOR_PREFIJO + 3)
        assertTrue(elegido.config.getOrNull(SemanticsProperties.Selected) == true)
    }

    @Test
    fun `tocar un color avisa con el valor de la paleta`() {
        val colores = mutableListOf<Int>()
        poner(NormasUiState(paso = PasoNormas.IDENTIDAD), AccionesNormas(onColor = { colores += it }))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_COLOR_PREFIJO + 5))
        assertEquals(listOf(PaletaMiembros.colores[5]), colores)
    }

    @Test
    fun `empezar esta apagado sin seudonimo y funciona con el`() {
        poner(NormasUiState(paso = PasoNormas.IDENTIDAD))
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_IDENTIDAD_EMPEZAR)))
    }

    @Test
    fun `con seudonimo se puede empezar y la previa lo muestra`() {
        var empezadas = 0
        poner(
            NormasUiState(paso = PasoNormas.IDENTIDAD, seudonimo = "Joan"),
            AccionesNormas(onEmpezar = { empezadas++ }),
        )
        assertTrue(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_IDENTIDAD_EMPEZAR)))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_IDENTIDAD_EMPEZAR))
        assertEquals(1, empezadas)
        assertTrue(banco.todosLosTextos().any { "Así saldrás: Joan" in it })
    }

    @Test
    fun `el fallo al guardar se anuncia`() {
        poner(NormasUiState(paso = PasoNormas.IDENTIDAD, seudonimo = "Joan", fallo = true))
        assertTrue(banco.hay(ETIQUETA_IDENTIDAD_FALLO))
    }

    @Test
    fun `las normas no dejan nada pulsable sin nombre para TalkBack, en tema oscuro`() {
        poner(NormasUiState(), oscuro = true)
        assertTrue(banco.pulsablesSinNombre().isEmpty())
    }

    @Test
    fun `la identidad no deja nada pulsable sin nombre para TalkBack, en tema claro`() {
        poner(NormasUiState(paso = PasoNormas.IDENTIDAD, seudonimo = "Joan"), oscuro = false)
        assertTrue(banco.pulsablesSinNombre().isEmpty())
    }
}
