package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import app.trombito.rallycopilot.domain.comunidad.AvisoSesion
import app.trombito.rallycopilot.domain.comunidad.EstadoRadio
import app.trombito.rallycopilot.domain.datos.DatosInstalados
import app.trombito.rallycopilot.domain.datos.EstadoDatosMapa
import app.trombito.rallycopilot.domain.datos.EstilosMapa
import app.trombito.rallycopilot.domain.navegacion.Destino
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.comunidad.ETIQUETA_RADIO_BOTON
import app.trombito.rallycopilot.ui.comunidad.EjemploSesion
import app.trombito.rallycopilot.ui.copiloto.CopilotoEnMapa
import app.trombito.rallycopilot.ui.copiloto.CopilotoUiState
import app.trombito.rallycopilot.ui.mapa.cuaderno.ETIQUETA_CUADERNO
import app.trombito.rallycopilot.ui.mapa.cuaderno.ETIQUETA_CUADERNO_ACTUAL
import app.trombito.rallycopilot.ui.mapa.cuaderno.ETIQUETA_CUADERNO_RENGLON_PREFIJO
import app.trombito.rallycopilot.ui.navegacion.NavegacionEnMapa
import app.trombito.rallycopilot.ui.navegacion.NavegacionUiState
import app.trombito.rallycopilot.ui.navegacion.SOLLER
import app.trombito.rallycopilot.ui.navegacion.notas.NotasUiState
import app.trombito.rallycopilot.ui.navegacion.notas.deNota
import app.trombito.rallycopilot.ui.navegacion.notas.nota
import app.trombito.rallycopilot.ui.navegacion.notas.visible
import app.trombito.rallycopilot.ui.navegacion.panelGuiadoMapa
import app.trombito.rallycopilot.ui.navegacion.rutaDePrueba
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import app.trombito.rallycopilot.ui.tramos.ETIQUETA_CRONO_HUD
import app.trombito.rallycopilot.ui.tramos.cronoConocido
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val ETIQUETA_MAPA_FALSO = "mapa-falso"

/**
 * Con notas grandes y una salida en vivo no hay tarjeta de la salida flotando: es un chip en la barrita de la hoja de
 * conducción y, al desplegar, la información va con las acciones sin pisar el HUD, la velocidad ni la hoja (defecto de
 * la 2.0 a 440 dpi, que tapaba media pantalla). La radio está dentro del desplegable.
 */
abstract class NotasGrandesSesionBase {
    @get:Rule val limpieza = LimpiezaCompose()

    protected val banco = BancoCompose()
    private val datos = EstadoDatosMapa(instalados = DatosInstalados("2026.10.1", 1_000_000, conSatelite = false))
    private val notas =
        NotasUiState(
            listOf(
                visible(deNota(nota(4, siguienteM = 50)), 30.0, activa = true),
                visible(deNota(nota(2)), 70.0),
                visible(deNota(nota(6)), 160.0),
            ),
        )
    private val guiando =
        NavegacionUiState(
            control =
                EstadoNavegacion.Guiando(Destino("Sóller", SOLLER), PerfilRuta.MAS_RAPIDA, rutaDePrueba(), null, false),
        )

    protected fun poner(
        aviso: AvisoSesion? = null,
        notasGrandes: Boolean = true,
    ) {
        val sesion = SesionEnMapa(EjemploSesion.activa(aviso = aviso), EstadoRadio(disponible = true))
        banco.poner {
            RallyCopilotTheme(darkTheme = true) {
                MapaScreen(
                    estado =
                        MapaUiState(
                            cargando = false,
                            datos = datos,
                            estilos = EstilosMapa("{}", null),
                            velocidadKmh = 60,
                        ),
                    vista = EstadoVistaMapa(),
                    acciones = AccionesMapa(),
                    mapa = { _, m -> Box(m.fillMaxSize().testTag(ETIQUETA_MAPA_FALSO)) },
                    navegacion = NavegacionEnMapa(guiando, panelGuiado = panelGuiadoMapa(), notas = notas),
                    copiloto = CopilotoEnMapa(CopilotoUiState(cargado = true, notasGrandes = notasGrandes)),
                    crono = cronoConocido(),
                    enMarcha = false,
                    sesion = sesion,
                )
            }
        }
    }

    private fun bounds(etiqueta: String): Rect = banco.conEtiqueta(etiqueta).boundsInRoot

    protected fun comprobarSinSolapes(conAviso: Boolean = false) {
        val raiz = banco.raiz().boundsInRoot
        // Plegado no hay tarjeta de la salida: solo el chip (y su aviso) dentro de la hoja de conducción.
        assertFalse("no hay tarjeta de la salida flotando", banco.hay(ETIQUETA_PANEL_SESION))
        assertTrue(banco.hay(ETIQUETA_PANEL_SESION_CHIP))
        val hoja = bounds(ETIQUETA_HOJA)
        listOfNotNull(ETIQUETA_PANEL_SESION_CHIP, ETIQUETA_PANEL_SESION_AVISO.takeIf { conAviso }).forEach {
            val b = bounds(it)
            assertTrue("$it dentro de la hoja: $b vs $hoja", b.left >= hoja.left && b.right <= hoja.right)
            assertTrue("$it dentro de la hoja: $b vs $hoja", b.top >= hoja.top && b.bottom <= hoja.bottom)
        }
        assertTrue("la hoja entra en pantalla: $hoja vs $raiz", hoja.top >= raiz.top && hoja.bottom <= raiz.bottom)
        // Desplegado (arrastrando o tocando la barrita) la salida se ve junto a las acciones sin tapar lo importante.
        banco.pulsar(banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA))
        val panel = bounds(ETIQUETA_PANEL_SESION)
        assertTrue("sale de la pantalla: $panel vs $raiz", panel.left >= raiz.left && panel.right <= raiz.right)
        assertTrue("sale de la pantalla: $panel vs $raiz", panel.top >= raiz.top && panel.bottom <= raiz.bottom)
        listOf(ETIQUETA_CRONO_HUD, ETIQUETA_VELOCIDAD, ETIQUETA_HOJA, ETIQUETA_COLUMNA_BOTONES).forEach { etiqueta ->
            val b = bounds(etiqueta)
            assertFalse("el desplegable pisa $etiqueta: $panel vs $b", panel.overlaps(b))
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class NotasGrandesSesionVerticalTest : NotasGrandesSesionBase() {
    @Test
    fun `a 392 dp y 440 dpi la salida no pisa la nota, la distancia ni el HUD`() {
        poner()
        comprobarSinSolapes()
    }

    @Test
    fun `con un aviso de la fila tampoco se pisa nada`() {
        poner(aviso = AvisoSesion.REAGRUPAR)
        comprobarSinSolapes(conAviso = true)
    }

    @Test
    fun `la radio esta dentro del panel desplegado y no en la columna de botones`() {
        poner()
        assertFalse(banco.hay(ETIQUETA_RADIO_BOTON))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA))
        assertTrue(banco.hay(ETIQUETA_RADIO_BOTON))
    }

    @Test
    fun `sin notas grandes tambien es solo un chip en la hoja y la tarjeta sale al desplegar`() {
        poner(notasGrandes = false)
        assertFalse(banco.hay(ETIQUETA_PANEL_SESION))
        assertTrue(banco.hay(ETIQUETA_PANEL_SESION_CHIP))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA))
        assertTrue(banco.hay(ETIQUETA_PANEL_SESION))
        assertFalse(banco.hay(ETIQUETA_PANEL_SESION_FALLO))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w851dp-h392dp-land-440dpi")
class NotasGrandesSesionHorizontalTest : NotasGrandesSesionBase() {
    @Test
    fun `en horizontal el panel de la salida tampoco pisa la nota ni el HUD`() {
        poner()
        comprobarSinSolapes()
    }
}
