package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.domain.navegacion.Destino
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.vias.ViaActual
import app.trombito.rallycopilot.motor.ruta.EstadoRuta
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.ConEscalaDeFuente
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_MICROFONO_BOTON
import app.trombito.rallycopilot.ui.navegacion.ETIQUETA_TERMINAR
import app.trombito.rallycopilot.ui.navegacion.SOLLER
import app.trombito.rallycopilot.ui.navegacion.guiado.ETIQUETA_PIE_GUIADO
import app.trombito.rallycopilot.ui.navegacion.rutaDePrueba
import app.trombito.rallycopilot.ui.repeticion.textosCortados
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import app.trombito.rallycopilot.ui.tramos.AHORA_PRUEBA_MS
import app.trombito.rallycopilot.ui.tramos.ETIQUETA_CRONO_MINI
import app.trombito.rallycopilot.ui.tramos.cronoSinTramo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * La hoja de conducción guiando, con el cronómetro al lado del pie de la ruta, a 392 dp y 440 dpi (el móvil de Joan)
 * con la letra del sistema normal y a 1,3: las cifras del cronómetro se leen enteras («mm:ss», nunca «03:2»), no
 * pisan el pie ni los botones y ningún texto de la hoja sale cortado.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class HojaGuiadaFuenteGrandeTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val via = ViaActual("Carretera de Valldemossa", "Ma-1110", 50)

    private fun progreso() =
        EstadoRuta(
            progresoM = 1_000.0,
            distanciaRestanteM = 10_100.0,
            tiempoRestanteS = 11 * 60.0,
            llegadaMs = 1_700_000_000_000L,
            maniobraActual = null,
            distanciaAManiobraM = 0.0,
            maniobraSiguiente = null,
            distanciaALaRutaM = 0.0,
            llegado = false,
        )

    private fun guiando() =
        EstadoNavegacion.Guiando(Destino("Sóller", SOLLER), PerfilRuta.MAS_RAPIDA, rutaDePrueba(), progreso(), false)

    private fun poner(
        escala: Float,
        oscuro: Boolean,
    ) = banco.poner {
        RallyCopilotTheme(darkTheme = oscuro) {
            ConEscalaDeFuente(escala) {
                HojaConduccion(
                    DatosHoja(MapaUiState(cargando = false, via = via), guiando(), cronoSinTramo(95_000L)),
                    AccionesHoja({}, {}, {}),
                    reloj = { AHORA_PRUEBA_MS },
                )
            }
        }
    }

    @Test
    fun `con la letra a 1,0 y a 1,3 el cronometro se lee entero junto al pie sin pisar los botones`() {
        listOf(1.0f, 1.3f).forEach { escala ->
            listOf(true, false).forEach { oscuro ->
                val contexto = "letra $escala, oscuro=$oscuro"
                poner(escala, oscuro)
                val tiempo = banco.textos(banco.conEtiqueta(ETIQUETA_CRONO_MINI)).single()
                assertTrue("$contexto: cifras incompletas «$tiempo»", Regex("""\d\d:\d\d""").matches(tiempo))
                assertTrue("$contexto: textos cortados ${banco.textosCortados()}", banco.textosCortados().isEmpty())
                val hoja = banco.conEtiqueta(ETIQUETA_HOJA).boundsInRoot
                val crono = banco.conEtiqueta(ETIQUETA_CRONO_MINI).boundsInRoot
                val pie = banco.conEtiqueta(ETIQUETA_PIE_GUIADO).boundsInRoot
                val terminar = banco.conEtiqueta(ETIQUETA_TERMINAR).boundsInRoot
                val microfono = banco.conEtiqueta(ETIQUETA_MICROFONO_BOTON).boundsInRoot
                assertTrue("$contexto: el cronómetro sale de la hoja $crono vs $hoja", hoja.contains(crono.center))
                assertTrue("$contexto: el cronómetro sale por la derecha $crono", crono.right <= microfono.left + 1f)
                assertTrue("$contexto: el cronómetro sale por la izquierda $crono", crono.left >= terminar.right - 1f)
                assertFalse("$contexto: el cronómetro pisa el pie $crono vs $pie", crono.overlaps(pie))
            }
        }
    }
}
