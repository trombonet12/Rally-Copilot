package app.trombito.rallycopilot.ui.navegacion

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import app.trombito.rallycopilot.domain.ajustes.AjustesConduccion
import app.trombito.rallycopilot.domain.datos.DatosInstalados
import app.trombito.rallycopilot.domain.datos.EstadoDatosMapa
import app.trombito.rallycopilot.domain.datos.EstilosMapa
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.ui.ajustes.AccionesAjustes
import app.trombito.rallycopilot.ui.ajustes.ETIQUETA_AJUSTES_TRABAJO
import app.trombito.rallycopilot.ui.ajustes.ETIQUETA_AJUSTES_TRABAJO_BORRAR
import app.trombito.rallycopilot.ui.ajustes.SeccionAjustes
import app.trombito.rallycopilot.ui.ajustes.ponerAjustes
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.mapa.AccionesMapa
import app.trombito.rallycopilot.ui.mapa.ETIQUETA_IR_AL_TRABAJO
import app.trombito.rallycopilot.ui.mapa.ETIQUETA_IR_A_CASA
import app.trombito.rallycopilot.ui.mapa.EstadoVistaMapa
import app.trombito.rallycopilot.ui.mapa.MapaScreen
import app.trombito.rallycopilot.ui.mapa.MapaUiState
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

/**
 * Trabajo a 392 dp y 440 dpi (el móvil de Joan), en tema oscuro y claro: los cuatro botones de la tarjeta del punto
 * (dos filas), los chips «Ir a casa» y «Ir al trabajo» y la fila de Ajustes caben, miden 48 dp o más, no se pisan y
 * no cortan ningún texto.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class TrabajoA440Test {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val datos = EstadoDatosMapa(instalados = DatosInstalados("2026.10.1", 1_000_000, conSatelite = true))
    private val mapa = MapaUiState(cargando = false, datos = datos, estilos = EstilosMapa("{\"v\":1}", null))
    private var trabajoFijado = 0

    private fun poner(
        navegacion: NavegacionUiState,
        oscuro: Boolean,
    ) = banco.poner {
        RallyCopilotTheme(darkTheme = oscuro) {
            MapaScreen(
                estado = mapa,
                vista = EstadoVistaMapa(),
                acciones = AccionesMapa(),
                mapa = { _, m -> Box(m.fillMaxSize().testTag("mapa-falso")) },
                navegacion = NavegacionEnMapa(navegacion, AccionesNavegacion(onFijarTrabajo = { trabajoFijado++ })),
            )
        }
    }

    private fun caja(etiqueta: String): Rect = banco.conEtiqueta(etiqueta).boundsInRoot

    private fun cabeEnAncho(
        caja: Rect,
        raiz: Rect,
    ) = caja.left >= raiz.left && caja.right <= raiz.right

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

    private fun comprobarTactiles(
        oscuro: Boolean,
        vararg etiquetas: String,
    ) {
        val raiz = banco.raiz().boundsInRoot
        val cajas = etiquetas.map { it to caja(it) }
        cajas.forEach { (etiqueta, c) ->
            assertTrue("oscuro=$oscuro: $etiqueta sale de la pantalla: $c", cabeEnAncho(c, raiz))
            assertTrue("oscuro=$oscuro: $etiqueta mide $c", c.width >= MINIMO_PX && c.height >= MINIMO_PX)
        }
        cajas.forEachIndexed { i, (a, ca) ->
            cajas.drop(i + 1).forEach { (b, cb) -> assertFalse("oscuro=$oscuro: $a pisa $b", ca.overlaps(cb)) }
        }
        assertTrue("oscuro=$oscuro: cortados ${textosCortados()}", textosCortados().isEmpty())
    }

    @Test
    fun `la tarjeta del punto con Casa y Trabajo cabe sin cortar ni pisar botones`() {
        listOf(true, false).forEach { oscuro ->
            poner(NavegacionUiState(puntoElegido = PuntoElegido(SOLLER, "Port de Sóller")), oscuro)
            comprobarTactiles(
                oscuro,
                ETIQUETA_PUNTO_IR,
                ETIQUETA_PUNTO_PARADA,
                ETIQUETA_PUNTO_CASA,
                ETIQUETA_PUNTO_TRABAJO,
            )
            val tarjeta = caja(ETIQUETA_TARJETA_PUNTO)
            val trabajo = caja(ETIQUETA_PUNTO_TRABAJO).center
            assertTrue("oscuro=$oscuro: Trabajo fuera de la tarjeta", tarjeta.contains(trabajo))
        }
    }

    @Test
    fun `tocar Trabajo en la tarjeta lo fija y los chips de casa y trabajo caben juntos`() {
        poner(NavegacionUiState(puntoElegido = PuntoElegido(SOLLER, "Port de Sóller")), oscuro = true)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PUNTO_TRABAJO))
        assertEquals(1, trabajoFijado)
        listOf(true, false).forEach { oscuro ->
            poner(NavegacionUiState(casa = PALMA, trabajo = SOLLER), oscuro)
            comprobarTactiles(oscuro, ETIQUETA_IR_A_CASA, ETIQUETA_IR_AL_TRABAJO)
        }
    }

    @Test
    fun `la fila de Trabajo en Ajustes cabe y su Borrar es tactil`() {
        listOf(true, false).forEach { oscuro ->
            banco.ponerAjustes(
                inicial = AjustesConduccion(trabajo = PuntoGeo(39.5696, 2.6502)),
                seccion = SeccionAjustes.MAPA,
                acciones = AccionesAjustes(),
                oscuro = oscuro,
            )
            // La lista de Mapa se desplaza: la fila de Trabajo (casi al final) se mide una vez a la vista.
            banco.desplazarAlFinal()
            val raiz = banco.raiz().boundsInRoot
            val fila = caja(ETIQUETA_AJUSTES_TRABAJO)
            assertTrue("oscuro=$oscuro: fila fuera de la pantalla: $fila", cabeEnAncho(fila, raiz))
            val borrar = caja(ETIQUETA_AJUSTES_TRABAJO_BORRAR)
            assertTrue("oscuro=$oscuro: Borrar mide $borrar", borrar.height >= MINIMO_PX)
            assertTrue("oscuro=$oscuro: cortados ${textosCortados()}", textosCortados().isEmpty())
        }
    }

    private companion object {
        /** 48 dp a 440 dpi (2,75 px por dp), con un píxel de tolerancia. */
        const val MINIMO_PX = 48 * 2.75f - 1f
    }
}
