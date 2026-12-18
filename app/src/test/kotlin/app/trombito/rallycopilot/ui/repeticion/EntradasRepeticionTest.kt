package app.trombito.rallycopilot.ui.repeticion

import androidx.compose.foundation.layout.Box
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.comun.resumenFalso
import app.trombito.rallycopilot.ui.comun.tramoFalso
import app.trombito.rallycopilot.ui.mistramos.AccionesDetalleTramo
import app.trombito.rallycopilot.ui.mistramos.DetalleTramoScreen
import app.trombito.rallycopilot.ui.mistramos.DetalleTramoUiState
import app.trombito.rallycopilot.ui.mistramos.ETIQUETA_REPETICION_PASADA_PREFIJO
import app.trombito.rallycopilot.ui.mistramos.FilaPasada
import app.trombito.rallycopilot.ui.resumen.FixtureResumen
import app.trombito.rallycopilot.ui.resumen.MapaDelResumen
import app.trombito.rallycopilot.ui.resumen.ResumenViajeScreen
import app.trombito.rallycopilot.ui.resumen.ResumenViajeUiState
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

private const val DENSIDAD = 2.75f
private const val OBJETIVO_MINIMO_DP = 48
private const val UNA_LINEA_TITULO_DP = 36 // la línea del título mide 28 sp; dos serían 56

/**
 * Las dos entradas a la repetición: el botón «Repetición» en la cabecera del resumen del viaje y el de cada pasada
 * guardada de un viaje en Mis viajes, a 440 dpi en tema oscuro y claro.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h2400dp-440dpi")
class EntradasRepeticionTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val mapaFalso: MapaDelResumen = { _, _, _, _, modificador -> Box(modificador) }
    private val lleno =
        ResumenViajeUiState(cargando = false, viaje = FixtureResumen.viaje(), estiloMapaJson = "{\"version\":8}")

    @Test
    fun `el resumen del viaje lleva el boton Repeticion y lo avisa al tocarlo`() {
        listOf(true, false).forEach { oscuro ->
            var abierta = 0
            banco.poner {
                RallyCopilotTheme(darkTheme = oscuro) {
                    ResumenViajeScreen(lleno, onVolver = {}, mapa = mapaFalso, onRepeticion = { abierta++ })
                }
            }
            val boton = banco.conEtiqueta(ETIQUETA_REPETICION_BOTON)
            assertTrue("Repetición" in banco.textos(boton))
            val cortados = textosCortados(boton)
            assertTrue("texto cortado en el boton (oscuro=$oscuro): $cortados", cortados.isEmpty())
            assertTrue(boton.size.height >= OBJETIVO_MINIMO_DP * DENSIDAD - 1f)
            banco.pulsar(boton)
            assertEquals("oscuro=$oscuro", 1, abierta)
        }
    }

    @Test
    fun `el titulo del resumen cabe en una sola linea junto al boton Repeticion a 440 dpi`() {
        listOf(true, false).forEach { oscuro ->
            banco.poner {
                RallyCopilotTheme(darkTheme = oscuro) {
                    ResumenViajeScreen(lleno, onVolver = {}, mapa = mapaFalso, onRepeticion = {})
                }
            }
            val titulo = banco.nodos().first { "RESUMEN DEL VIAJE" in banco.textos(it) && it.children.isEmpty() }
            assertTrue(
                "el título ocupa más de una línea (oscuro=$oscuro): ${titulo.size.height}px",
                titulo.size.height <= UNA_LINEA_TITULO_DP * DENSIDAD,
            )
        }
    }

    @Test
    fun `sin destino de repeticion, o sin viaje, el resumen no enseña el boton`() {
        banco.poner { RallyCopilotTheme { ResumenViajeScreen(lleno, onVolver = {}, mapa = mapaFalso) } }
        assertFalse(banco.hay(ETIQUETA_REPETICION_BOTON))
        val cargando = ResumenViajeUiState(cargando = true)
        banco.poner {
            RallyCopilotTheme { ResumenViajeScreen(cargando, onVolver = {}, mapa = mapaFalso, onRepeticion = {}) }
        }
        assertFalse(banco.hay(ETIQUETA_REPETICION_BOTON))
    }

    @Test
    fun `una pasada de un viaje guardado lleva su boton de repeticion con el id del viaje`() {
        val tramo = resumenFalso("t1", "Ma-2141 · Escorca", pasadas = 2, mejorMs = 700_000L, longitudM = 12_400.0)
        val pasadas =
            listOf(
                FilaPasada(2, 1_761_000_000_000L, 252_300L, 0L, esMejor = true, recorridoId = 55L),
                FilaPasada(1, 1_760_000_000_000L, 260_500L, 8_200L, esMejor = false),
            )
        val traza = tramoFalso("t1").traza
        val estado = DetalleTramoUiState(cargando = false, tramo = tramo, traza = traza, pasadas = pasadas)
        val abiertas = mutableListOf<Long>()
        listOf(true, false).forEach { oscuro ->
            banco.poner {
                RallyCopilotTheme(darkTheme = oscuro) {
                    DetalleTramoScreen(estado, AccionesDetalleTramo(onRepeticion = { abiertas += it }))
                }
            }
            // La fila de la pasada comparte ancho con tiempo, delta, MEJOR y el botón nuevo: nada se corta a 440 dpi.
            assertTrue("texto cortado (oscuro=$oscuro): ${banco.textosCortados()}", banco.textosCortados().isEmpty())
            val boton = banco.conEtiqueta("${ETIQUETA_REPETICION_PASADA_PREFIJO}2")
            assertTrue(boton.size.height >= OBJETIVO_MINIMO_DP * DENSIDAD - 1f)
            assertTrue(boton.size.width >= OBJETIVO_MINIMO_DP * DENSIDAD - 1f)
        }
        assertTrue(banco.hay("${ETIQUETA_REPETICION_PASADA_PREFIJO}2"))
        assertFalse(banco.hay("${ETIQUETA_REPETICION_PASADA_PREFIJO}1"))
        abiertas.clear()
        banco.pulsar(banco.conEtiqueta("${ETIQUETA_REPETICION_PASADA_PREFIJO}2"))
        assertEquals(listOf(55L), abiertas)
        assertTrue(banco.pulsablesSinNombre().isEmpty())
    }
}
