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
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.comunidad.ETIQUETA_RADIO_BOTON
import app.trombito.rallycopilot.ui.comunidad.EjemploSesion
import app.trombito.rallycopilot.ui.copiloto.CopilotoEnMapa
import app.trombito.rallycopilot.ui.copiloto.CopilotoUiState
import app.trombito.rallycopilot.ui.mapa.cuaderno.ETIQUETA_CUADERNO
import app.trombito.rallycopilot.ui.mapa.cuaderno.ETIQUETA_ROADBOOK_CRONO
import app.trombito.rallycopilot.ui.mapa.cuaderno.ETIQUETA_ROADBOOK_MANIOBRA
import app.trombito.rallycopilot.ui.mapa.cuaderno.guiandoConManiobra
import app.trombito.rallycopilot.ui.navegacion.NavegacionEnMapa
import app.trombito.rallycopilot.ui.navegacion.NavegacionUiState
import app.trombito.rallycopilot.ui.navegacion.notas.NotasUiState
import app.trombito.rallycopilot.ui.navegacion.notas.deNota
import app.trombito.rallycopilot.ui.navegacion.notas.nota
import app.trombito.rallycopilot.ui.navegacion.notas.visible
import app.trombito.rallycopilot.ui.navegacion.panelGuiadoMapa
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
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
 * Con notas grandes y una salida en vivo no flota nada: ni tarjeta de la salida ni chip ni radio (el modo de solo notas
 * no tiene hoja de conducción ni desplegable; defecto de la 2.0 a 440 dpi, que tapaba media pantalla). Con el mapa, la
 * salida sigue siendo un chip en la barrita de la hoja y la tarjeta sale al desplegar.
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
    private val guiando = NavegacionUiState(control = guiandoConManiobra())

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

    protected fun comprobarSinNadaFlotante(conAviso: Boolean = false) {
        val raiz = banco.raiz().boundsInRoot
        listOfNotNull(
            ETIQUETA_PANEL_SESION,
            ETIQUETA_PANEL_SESION_CHIP,
            ETIQUETA_PANEL_SESION_AVISO.takeIf { conAviso },
            ETIQUETA_RADIO_BOTON,
            ETIQUETA_COLUMNA_BOTONES,
            ETIQUETA_HOJA,
            ETIQUETA_DESPLEGABLE_ASA,
        ).forEach { assertFalse("$it no debería estar en el modo de solo notas", banco.hay(it)) }
        val cuaderno = bounds(ETIQUETA_CUADERNO)
        assertTrue("el cuaderno entra en pantalla: $cuaderno vs $raiz", cuaderno.top >= raiz.top)
        assertTrue("el cuaderno entra en pantalla: $cuaderno vs $raiz", cuaderno.bottom <= raiz.bottom)
        listOf(ETIQUETA_ROADBOOK_MANIOBRA, ETIQUETA_ROADBOOK_CRONO, ETIQUETA_VELOCIDAD).forEach { etiqueta ->
            val b = bounds(etiqueta)
            assertFalse("$etiqueta pisa el cuaderno: $b vs $cuaderno", b.overlaps(cuaderno))
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class NotasGrandesSesionVerticalTest : NotasGrandesSesionBase() {
    @Test
    fun `a 392 dp y 440 dpi la salida en vivo no flota sobre el cuaderno`() {
        poner()
        comprobarSinNadaFlotante()
    }

    @Test
    fun `con un aviso de la fila tampoco sale nada flotando`() {
        poner(aviso = AvisoSesion.REAGRUPAR)
        comprobarSinNadaFlotante(conAviso = true)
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
    fun `en horizontal la salida en vivo tampoco flota sobre el cuaderno`() {
        poner()
        comprobarSinNadaFlotante()
    }
}
