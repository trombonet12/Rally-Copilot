package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import app.trombito.rallycopilot.domain.datos.DatosInstalados
import app.trombito.rallycopilot.domain.datos.EstadoDatosMapa
import app.trombito.rallycopilot.domain.datos.EstilosMapa
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.voz.VozCopiloto
import app.trombito.rallycopilot.motor.notas.TipoAviso
import app.trombito.rallycopilot.motor.voz.ModoCopiloto
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.copiloto.AccionesCopiloto
import app.trombito.rallycopilot.ui.copiloto.CopilotoEnMapa
import app.trombito.rallycopilot.ui.copiloto.CopilotoUiState
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_AVISAR_INCIDENCIAS
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_AVISAR_RADARES
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_AVISAR_VELOCIDAD
import app.trombito.rallycopilot.ui.navegacion.NavegacionEnMapa
import app.trombito.rallycopilot.ui.navegacion.NavegacionUiState
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * La rejilla de iconos de «Qué canta» en la hoja subida a 392 dp y 440 dpi (el móvil de Joan): un chip por cada
 * tipo de aviso del cuaderno más autopista, radares, incidencias y velocidad; todos dentro de la hoja, pulsables
 * (48 dp), con nombre y sin textos cortados, en tema oscuro y claro.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class ChipsQueCantaTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val datos = EstadoDatosMapa(instalados = DatosInstalados("2026.10.1", 1_000_000, conSatelite = false))
    private var copiloto by mutableStateOf(
        CopilotoUiState(cargado = true, voz = VozCopiloto.DAVEFX, modo = ModoCopiloto.SOLO_NOTAS),
    )
    private val avisos = mutableListOf<Pair<TipoAviso, Boolean>>()
    private val radaresMapa = mutableListOf<Boolean>()

    private val acciones =
        AccionesCopiloto(
            onAvisoVisible = { tipo, visible ->
                avisos += tipo to visible
                copiloto =
                    copiloto.copy(
                        tiposAvisoOcultos =
                            if (visible) copiloto.tiposAvisoOcultos - tipo else copiloto.tiposAvisoOcultos + tipo,
                    )
            },
            onAvisarRadares = { copiloto = copiloto.copy(avisarRadares = it) },
            onOcultarRadaresMapa = {
                radaresMapa += it
                copiloto = copiloto.copy(ocultarRadaresMapa = it)
            },
        )

    private fun abrir(oscuro: Boolean = true) {
        banco.poner {
            RallyCopilotTheme(darkTheme = oscuro) {
                MapaScreen(
                    estado = MapaUiState(cargando = false, datos = datos, estilos = EstilosMapa("{}", null)),
                    vista = EstadoVistaMapa(),
                    acciones = AccionesMapa(),
                    mapa = { _, m -> Box(m.fillMaxSize().testTag("mapa-falso")) },
                    navegacion = NavegacionEnMapa(NavegacionUiState(control = EstadoNavegacion.Libre(0L, 0.0))),
                    copiloto = CopilotoEnMapa(copiloto, acciones),
                )
            }
        }
        banco.pulsar(banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA))
    }

    private fun etiquetasDeChips(): List<String> =
        banco.etiquetas(ETIQUETA_AVISO_TIPO_PREFIJO) +
            listOf(
                ETIQUETA_AVISAR_CRUCES,
                ETIQUETA_AVISAR_PUENTES,
                ETIQUETA_AVISAR_RESALTOS,
                ETIQUETA_AVISAR_RASANTES,
                ETIQUETA_AVISAR_ROTONDAS,
                ETIQUETA_AVISAR_SALIDAS_AUTOPISTA,
                ETIQUETA_AVISAR_RADARES,
                ETIQUETA_AVISAR_INCIDENCIAS,
                ETIQUETA_AVISAR_VELOCIDAD,
                ETIQUETA_MOSTRAR_EXPLORACION,
            )

    /** Los nombres se parten en dos líneas a propósito: cortado es perder líneas o llevar elipsis. */
    private fun corta(t: TextLayoutResult): Boolean =
        t.multiParagraph.didExceedMaxLines || (0 until t.lineCount).any { t.isLineEllipsized(it) }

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

    /** Comprueba los chips que están dentro de la hoja ahora y devuelve los que aún quedan fuera de ella. */
    private fun comprobarVisibles(
        etiquetas: List<String>,
        raiz: Rect,
    ): List<String> {
        val hoja = banco.conEtiqueta(ETIQUETA_HOJA).boundsInRoot
        return etiquetas.filter { etiqueta ->
            val nodo = banco.conEtiqueta(etiqueta)
            val dentro = hoja.contains(nodo.boundsInRoot.center)
            if (dentro) {
                val caja = nodo.boundsInRoot
                assertTrue("$etiqueta sale de la pantalla", caja.left >= raiz.left && caja.right <= raiz.right)
                assertTrue("$etiqueta mide ${nodo.size}", nodo.size.width >= 132 && nodo.size.height >= 132)
                assertTrue("$etiqueta sin nombre", !banco.descripcion(nodo).isNullOrBlank())
            }
            !dentro
        }
    }

    @Test
    fun `hay un chip por cada tipo de aviso y estan todos dentro de la hoja con tamano tactil`() {
        listOf(true, false).forEach { oscuro ->
            abrir(oscuro)
            // Cinco tipos conservan su interruptor de siempre; el resto usa el prefijo de tipo.
            val porTipo = banco.etiquetas(ETIQUETA_AVISO_TIPO_PREFIJO).size
            assertEquals("oscuro=$oscuro", TipoAviso.entries.size - 5, porTipo)
            val raiz = banco.raiz().boundsInRoot
            val cabeza = banco.conEtiqueta(ETIQUETA_HOJA).boundsInRoot
            assertTrue("oscuro=$oscuro: la hoja sale de la pantalla: $cabeza vs $raiz", cabeza.top >= raiz.top)
            // El desplegable se desplaza dentro de la hoja: los chips de abajo se comprueban tras bajar.
            var pendientes = etiquetasDeChips()
            repeat(2) {
                pendientes = comprobarVisibles(pendientes, raiz)
                if (pendientes.isNotEmpty()) banco.desplazarAlFinal()
            }
            assertTrue("oscuro=$oscuro: fuera de la hoja incluso desplazando: $pendientes", pendientes.isEmpty())
            assertTrue("oscuro=$oscuro: cortados ${textosCortados()}", textosCortados().isEmpty())
            assertTrue(banco.pulsablesSinNombre().isEmpty())
        }
    }

    @Test
    fun `tocar un chip de tipo llama a onAvisoVisible y lo deja desactivado y otra vez activado`() {
        abrir()
        val etiqueta = ETIQUETA_AVISO_TIPO_PREFIJO + TipoAviso.TUNEL.name.lowercase()
        assertEquals("Activado", banco.descripcionEstado(etiqueta))
        banco.pulsar(banco.conEtiqueta(etiqueta))
        assertEquals(listOf(TipoAviso.TUNEL to false), avisos)
        assertEquals("Desactivado", banco.descripcionEstado(etiqueta))
        banco.pulsar(banco.conEtiqueta(etiqueta))
        assertEquals(listOf(TipoAviso.TUNEL to false, TipoAviso.TUNEL to true), avisos)
        assertEquals("Activado", banco.descripcionEstado(etiqueta))
    }

    @Test
    fun `con las rasantes apagadas los chips de cambio de rasante y salto salen apagados`() {
        copiloto = copiloto.copy(avisarRasantes = false)
        abrir()
        listOf(TipoAviso.CAMBIO_RASANTE, TipoAviso.SALTO).forEach {
            val etiqueta = ETIQUETA_AVISO_TIPO_PREFIJO + it.name.lowercase()
            assertEquals("$it", "Desactivado", banco.descripcionEstado(etiqueta))
        }
        assertEquals("Desactivado", banco.descripcionEstado(ETIQUETA_AVISAR_RASANTES))
    }

    @Test
    fun `el chip de radares apaga la voz y la capa del mapa juntas`() {
        abrir()
        banco.pulsar(banco.conEtiqueta(ETIQUETA_AVISAR_RADARES))
        assertEquals(listOf(true), radaresMapa)
        assertTrue(!copiloto.avisarRadares)
        assertEquals("Desactivado", banco.descripcionEstado(ETIQUETA_AVISAR_RADARES))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_AVISAR_RADARES))
        assertEquals(listOf(true, false), radaresMapa)
        assertEquals("Activado", banco.descripcionEstado(ETIQUETA_AVISAR_RADARES))
    }
}
