package app.trombito.rallycopilot.ui.mapa

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import app.trombito.rallycopilot.domain.fuerzas.FuerzaG
import app.trombito.rallycopilot.domain.navegacion.Destino
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.vias.ViaActual
import app.trombito.rallycopilot.motor.ruta.EstadoRuta
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_MICROFONO_BOTON
import app.trombito.rallycopilot.ui.fuerzas.ETIQUETA_MEDIDOR_G
import app.trombito.rallycopilot.ui.fuerzas.LocalFuerzaG
import app.trombito.rallycopilot.ui.navegacion.ETIQUETA_SALIR_MAPA
import app.trombito.rallycopilot.ui.navegacion.ETIQUETA_TERMINAR
import app.trombito.rallycopilot.ui.navegacion.SOLLER
import app.trombito.rallycopilot.ui.navegacion.rutaDePrueba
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
 * El medidor G junto al cronómetro de la hoja de conducción a 392 dp y 440 dpi (el móvil de Joan), en libre y
 * guiando, en tema oscuro y claro: solo con fuerza, no corta ningún texto ni pisa los botones.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class HojaMedidorGTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val acciones = AccionesHoja({}, {}, {})
    private val via = ViaActual("Carretera de Valldemossa", "Ma-1110", 50)

    private fun progreso() =
        EstadoRuta(
            progresoM = 1_000.0,
            distanciaRestanteM = 9_600.0,
            tiempoRestanteS = 17 * 60.0 + 10.0,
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
        control: EstadoNavegacion,
        fuerza: FuerzaG?,
        oscuro: Boolean,
    ) = banco.poner {
        RallyCopilotTheme(darkTheme = oscuro) {
            CompositionLocalProvider(LocalFuerzaG provides remember(fuerza) { mutableStateOf(fuerza) }) {
                HojaConduccion(
                    DatosHoja(MapaUiState(cargando = false, via = via), control, cronoSinTramo(95_000L)),
                    acciones,
                    reloj = { AHORA_PRUEBA_MS },
                )
            }
        }
    }

    private fun caja(etiqueta: String): Rect = banco.conEtiqueta(etiqueta).boundsInRoot

    private fun dentroDeLaHoja(
        medidor: Rect,
        hoja: Rect,
    ) = medidor.left >= hoja.left && medidor.right <= hoja.right

    private fun textosCortados(): List<String> =
        banco
            .nodos()
            .filter { it.config.contains(SemanticsActions.GetTextLayoutResult) }
            .filter { nodo ->
                val resultados = mutableListOf<TextLayoutResult>()
                nodo.config
                    .getOrNull(SemanticsActions.GetTextLayoutResult)
                    ?.action
                    ?.invoke(resultados)
                resultados.any { corta(it) }
            }.map { banco.textos(it).toString() }

    /**
     * Un texto está cortado si pierde líneas, lleva elipsis o su caja es más estrecha que lo que pide su contenido
     * (`hasVisualOverflow` da falsos positivos con `softWrap = false` y texto centrado, como la placa de la vía).
     */
    private fun corta(t: TextLayoutResult): Boolean =
        t.multiParagraph.didExceedMaxLines ||
            (0 until t.lineCount).any { t.isLineEllipsized(it) } ||
            t.size.width + 1f < t.multiParagraph.maxIntrinsicWidth

    private val fuerza = FuerzaG(longitudinalG = -0.5f, lateralG = 0.2f, instanteMs = 0L)

    @Test
    fun `solo se ve el medidor cuando hay fuerza`() {
        poner(EstadoNavegacion.Libre(0L, 0.0), fuerza = null, oscuro = true)
        assertFalse(banco.hay(ETIQUETA_MEDIDOR_G))
        poner(EstadoNavegacion.Libre(0L, 0.0), fuerza = fuerza, oscuro = true)
        assertTrue(banco.hay(ETIQUETA_MEDIDOR_G))
    }

    @Test
    fun `en libre el medidor va junto al cronometro sin cortar textos ni pisar botones`() {
        listOf(true, false).forEach { oscuro ->
            poner(EstadoNavegacion.Libre(0L, 3_240.0), fuerza, oscuro)
            val hoja = caja(ETIQUETA_HOJA)
            val medidor = caja(ETIQUETA_MEDIDOR_G)
            assertTrue("oscuro=$oscuro: $medidor fuera de $hoja", dentroDeLaHoja(medidor, hoja))
            val crono = caja(ETIQUETA_CRONO_MINI)
            assertTrue("oscuro=$oscuro: $medidor a la izquierda de $crono", medidor.left >= crono.right - 1f)
            assertFalse("oscuro=$oscuro: pisa la ✕", medidor.overlaps(caja(ETIQUETA_SALIR_MAPA)))
            assertTrue("oscuro=$oscuro: cortados ${textosCortados()}", textosCortados().isEmpty())
            assertTrue(banco.hay(ETIQUETA_KM_RECORRIDOS))
        }
    }

    @Test
    fun `guiando el medidor tampoco corta el pie ni pisa los botones`() {
        listOf(true, false).forEach { oscuro ->
            poner(guiando(), fuerza, oscuro)
            val hoja = caja(ETIQUETA_HOJA)
            val medidor = caja(ETIQUETA_MEDIDOR_G)
            assertTrue("oscuro=$oscuro: $medidor fuera de $hoja", dentroDeLaHoja(medidor, hoja))
            assertFalse("oscuro=$oscuro: pisa terminar", medidor.overlaps(caja(ETIQUETA_TERMINAR)))
            assertFalse("oscuro=$oscuro: pisa el microfono", medidor.overlaps(caja(ETIQUETA_MICROFONO_BOTON)))
            assertTrue("oscuro=$oscuro: cortados ${textosCortados()}", textosCortados().isEmpty())
        }
    }
}
