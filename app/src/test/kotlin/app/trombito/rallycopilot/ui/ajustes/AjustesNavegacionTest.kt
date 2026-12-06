package app.trombito.rallycopilot.ui.ajustes

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.trombito.rallycopilot.domain.ajustes.AjustesConduccion
import app.trombito.rallycopilot.ui.RutaAjustes
import app.trombito.rallycopilot.ui.RutaAjustesSeccion
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.ETIQUETA_VOLVER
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

/** La navegación de Ajustes con sus cinco secciones y los accesos antiguos (voz, escucha, tema...) traducidos. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class AjustesNavegacionTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    @Composable
    private fun Navegacion(inicial: Any) {
        val nav = rememberNavController()
        NavHost(nav, startDestination = inicial) {
            composable<RutaAjustes> {
                AjustesScreen(
                    AjustesConduccion(),
                    AccionesAjustes(onSeccion = { nav.navigate(RutaAjustesSeccion(it)) }),
                )
            }
            composable<RutaAjustesSeccion> { entrada ->
                val ruta = entrada.toRoute<RutaAjustesSeccion>()
                AjustesSeccionScreen(
                    seccion = ruta.seccion,
                    ajustes = AjustesConduccion(),
                    acciones = AccionesAjustes(onVolver = { nav.popBackStack() }),
                    previaInicial = ruta.previa,
                )
            }
        }
    }

    private fun previas(en: BancoCompose = banco) =
        PrevistaAjustes.entries.filter { en.hay(ETIQUETA_SECCION_PREVISTA_PREFIJO + it.clave) }

    @Test
    fun `cada fila de la portada abre su seccion y volver regresa a la portada`() {
        banco.poner { RallyCopilotTheme { Navegacion(RutaAjustes) } }
        listOf("copiloto" to "copiloto", "conduccion" to "tramos", "mapa" to "mapa").forEach { (fila, previa) ->
            banco.pulsar(banco.conEtiqueta(ETIQUETA_SECCION_PREFIJO + fila))
            banco.esperar(1_000)
            assertTrue("$fila abre su vista previa", banco.hay(ETIQUETA_SECCION_PREVISTA_PREFIJO + previa))
            assertFalse(banco.hay(ETIQUETA_SECCION_PREFIJO + fila))
            banco.pulsar(banco.conEtiqueta(ETIQUETA_VOLVER))
            banco.esperar(1_000)
            assertTrue(banco.hay(ETIQUETA_SECCION_PREFIJO + fila))
        }
    }

    @Test
    fun `una ruta con una clave antigua abre la categoria nueva con la vista previa de siempre`() {
        listOf("voz" to PrevistaAjustes.VOZ, "escucha" to PrevistaAjustes.ESCUCHA, "tema" to PrevistaAjustes.TEMA)
            .forEach { (clave, previa) ->
                val destino = checkNotNull(SeccionAjustes.deClave(clave))
                // Un banco por ruta: la navegación nueva sobre la misma actividad recuperaría la pila de la anterior.
                val pantalla = BancoCompose()
                pantalla.poner {
                    RallyCopilotTheme { Navegacion(RutaAjustesSeccion(destino.seccion, destino.previa)) }
                }
                assertEquals("«$clave» abre su vista previa", listOf(previa), previas(pantalla))
            }
    }

    @Test
    fun `la ruta de una seccion sin vista previa inicial abre la del primer grupo`() {
        banco.poner { RallyCopilotTheme { Navegacion(RutaAjustesSeccion(SeccionAjustes.COPILOTO)) } }
        assertEquals(listOf(PrevistaAjustes.COPILOTO), previas())
        assertEquals(null, RutaAjustesSeccion(SeccionAjustes.MAPA).previa)
    }
}
