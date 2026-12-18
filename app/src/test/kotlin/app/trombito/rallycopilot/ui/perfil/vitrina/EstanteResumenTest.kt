package app.trombito.rallycopilot.ui.perfil.vitrina

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.trombito.rallycopilot.motor.perfil.EstadoMedalla
import app.trombito.rallycopilot.motor.perfil.VitrinaMedallas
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
import org.robolectric.annotation.GraphicsMode

/** El estante resumen del Perfil a 392 dp y 440 dpi, en tema oscuro y claro. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h2400dp-440dpi")
class EstanteResumenTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val estados = estadosPrueba()
    private var abiertas = 0
    private var trofeo: String? = null

    private fun poner(
        medallas: List<EstadoMedalla>,
        oscuro: Boolean = true,
        conTrofeo: Boolean = false,
    ) = banco.poner {
        RallyCopilotTheme(darkTheme = oscuro) {
            Box(Modifier.testTag("raiz")) {
                EstanteResumen(
                    medallas = medallas,
                    onVerVitrinas = { abiertas++ },
                    onTrofeo = if (conTrofeo) ({ trofeo = it }) else null,
                )
            }
        }
    }

    @Test
    fun `lleva los cinco mejores trofeos y la fila casi sin cortar textos`() {
        listOf(true, false).forEach { oscuro ->
            poner(estados, oscuro)
            assertTrue(banco.hay(ETIQUETA_ESTANTE_RESUMEN))
            val trofeos = banco.etiquetas(ETIQUETA_ESTANTE_TROFEO)
            assertEquals("oscuro=$oscuro: $trofeos", 5, trofeos.size)
            val mejores = VitrinaMedallas.mejores(estados, 5).map { ETIQUETA_ESTANTE_TROFEO + it.medalla.id }
            assertEquals(mejores, trofeos.take(mejores.size))
            val casi = checkNotNull(VitrinaMedallas.casi(estados))
            val fila = banco.textos(banco.conEtiqueta(ETIQUETA_ESTANTE_CASI))
            assertTrue(fila.contains("Casi"))
            assertTrue(fila.contains(casi.medalla.corto))
            assertTrue(fila.contains("${(casi.progreso * 100).toInt()} %"))
            assertTrue("oscuro=$oscuro: cortados ${banco.textosCortados()}", banco.textosCortados().isEmpty())
            assertTrue(banco.pulsablesSinNombre().isEmpty())
        }
    }

    @Test
    fun `si no hay cinco conseguidos se rellena con las siluetas mas avanzadas`() {
        poner(estadosVacios())
        assertTrue(banco.etiquetas(ETIQUETA_ESTANTE_TROFEO).size <= 5)
        poner(estados.filter { it.medalla.id in setOf("kilometros", "cazacurvas") })
        assertEquals(2, banco.etiquetas(ETIQUETA_ESTANTE_TROFEO).size)
    }

    @Test
    fun `tocar un trofeo o la fila casi abre las vitrinas, o el trofeo si se pide`() {
        poner(estados)
        banco.pulsar(banco.conEtiqueta(banco.etiquetas(ETIQUETA_ESTANTE_TROFEO).first()))
        assertEquals(1, abiertas)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_ESTANTE_CASI))
        assertEquals(2, abiertas)
        poner(estados, conTrofeo = true)
        banco.pulsar(banco.conEtiqueta(banco.etiquetas(ETIQUETA_ESTANTE_TROFEO).first()))
        assertEquals(
            VitrinaMedallas
                .mejores(estados, 1)
                .single()
                .medalla.id,
            trofeo,
        )
        assertEquals(2, abiertas)
    }

    @Test
    fun `sin medallas no dibuja nada`() {
        poner(emptyList())
        assertFalse(banco.hay(ETIQUETA_ESTANTE_RESUMEN))
    }
}
