package app.trombito.rallycopilot.ui.comun

import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val DENSIDAD = 2.75f

/**
 * Los botones y píldoras que flotan sobre el mapa se componen, se miden y se pueden tocar igual en el tema oscuro y en
 * el claro, a 440 dpi (el móvil de Joan). Los colores de cada tema los comprueba `SobreMapaTemaTest`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class ComponentesSobreMapaTemasTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    @Test
    fun `el boton redondo del mapa es un objetivo de 56 dp y pulsable en los dos temas`() {
        listOf(true, false).forEach { oscuro ->
            var pulsado = 0
            banco.poner {
                RallyCopilotTheme(darkTheme = oscuro) {
                    ConLadoBotonMapa(Medidas.botonMapa) {
                        BotonRedondoMapa(
                            descripcion = "Capas del mapa",
                            onClick = { pulsado++ },
                            etiqueta = "Capas",
                            modifier = Modifier.testTag("boton"),
                        ) { Text("C") }
                    }
                }
            }
            val boton = banco.conEtiqueta("boton")
            assertTrue("objetivo de 56 dp (oscuro=$oscuro): ${boton.size}", boton.size.width >= 56 * DENSIDAD - 1f)
            assertEquals("Capas del mapa", banco.descripcion(boton))
            banco.pulsar(boton)
            assertEquals(1, pulsado)
            assertTrue(banco.pulsablesSinNombre().isEmpty())
        }
    }

    @Test
    fun `la pildora de velocidad y la del exceso se componen en los dos temas`() {
        listOf(true, false).forEach { oscuro ->
            banco.poner {
                RallyCopilotTheme(darkTheme = oscuro) { PildoraVelocidad(velocidadKmh = 92, limiteKmh = 80) }
            }
            val pildora = banco.conEtiqueta(ETIQUETA_PILDORA_VELOCIDAD)
            assertTrue("alto de la píldora (oscuro=$oscuro)", pildora.size.height >= 40 * DENSIDAD - 1f)
            assertTrue(banco.hay(ETIQUETA_SENAL_LIMITE))
            val texto = banco.textos(pildora).joinToString(" ")
            assertTrue("muestra la velocidad: $texto", texto.contains("92"))
        }
    }
}
