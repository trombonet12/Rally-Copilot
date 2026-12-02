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
import app.trombito.rallycopilot.ui.comunidad.ETIQUETA_SESION_INDICADOR
import app.trombito.rallycopilot.ui.comunidad.EjemploSesion
import app.trombito.rallycopilot.ui.copiloto.CopilotoEnMapa
import app.trombito.rallycopilot.ui.copiloto.CopilotoUiState
import app.trombito.rallycopilot.ui.navegacion.NavegacionEnMapa
import app.trombito.rallycopilot.ui.navegacion.NavegacionUiState
import app.trombito.rallycopilot.ui.navegacion.SOLLER
import app.trombito.rallycopilot.ui.navegacion.notas.ETIQUETA_NOTA_ENORME
import app.trombito.rallycopilot.ui.navegacion.notas.ETIQUETA_NOTA_ENORME_DISTANCIA
import app.trombito.rallycopilot.ui.navegacion.notas.ETIQUETA_NOTA_PREFIJO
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
 * Con notas grandes y una salida en vivo, el indicador «Compartiendo posición con …» y el botón de la radio no pisan
 * la distancia de la nota ni el resto del roadbook (defecto de la 2.0 a 440 dpi): el indicador va compacto arriba y la
 * radio en la columna de botones.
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
                ) {
                    // Como en MapaRoute: el panel del borde solo existe sin notas grandes.
                    PanelSesionDelMapa(
                        activa = sesion.activa,
                        parado = true,
                        fallo = false,
                        acciones = AccionesPanelSesion(),
                        radio = sesion.radio,
                        notasGrandes = notasGrandes,
                    )
                }
            }
        }
    }

    private fun bounds(etiqueta: String): Rect = banco.conEtiqueta(etiqueta).boundsInRoot

    protected fun comprobarSinSolapes(conAviso: Boolean = false) {
        val raiz = banco.raiz().boundsInRoot
        assertFalse("el panel del borde no debe existir con notas grandes", banco.hay(ETIQUETA_PANEL_SESION))
        assertTrue(banco.hay(ETIQUETA_SESION_INDICADOR))
        assertTrue(banco.hay(ETIQUETA_RADIO_BOTON))
        if (conAviso) assertTrue(banco.hay(ETIQUETA_PANEL_SESION_AVISO))
        val indicador = bounds(ETIQUETA_SESION_INDICADOR)
        val radio = bounds(ETIQUETA_RADIO_BOTON)
        listOf(indicador, radio).forEach {
            assertTrue("sale de la pantalla: $it vs $raiz", it.left >= raiz.left && it.right <= raiz.right)
            assertTrue("sale de la pantalla: $it vs $raiz", it.top >= raiz.top && it.bottom <= raiz.bottom)
        }
        val tapados =
            listOf(
                ETIQUETA_NOTA_ENORME,
                ETIQUETA_NOTA_ENORME_DISTANCIA,
                ETIQUETA_NOTA_PREFIJO + 1,
                ETIQUETA_NOTA_PREFIJO + 2,
                ETIQUETA_CRONO_HUD,
                ETIQUETA_VELOCIDAD,
            )
        tapados.forEach { etiqueta ->
            val b = bounds(etiqueta)
            assertFalse("el indicador pisa $etiqueta: $indicador vs $b", indicador.overlaps(b))
            assertFalse("la radio pisa $etiqueta: $radio vs $b", radio.overlaps(b))
        }
        assertFalse("el indicador y la radio se pisan", indicador.overlaps(radio))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class NotasGrandesSesionVerticalTest : NotasGrandesSesionBase() {
    @Test
    fun `a 392 dp y 440 dpi el indicador y la radio no pisan la nota, la distancia ni el HUD`() {
        poner()
        comprobarSinSolapes()
    }

    @Test
    fun `con un aviso de la fila tampoco se pisa nada`() {
        poner(aviso = AvisoSesion.REAGRUPAR)
        comprobarSinSolapes(conAviso = true)
    }

    @Test
    fun `sin notas grandes vuelve el panel del borde, con la radio dentro`() {
        poner(notasGrandes = false)
        assertTrue(banco.hay(ETIQUETA_PANEL_SESION))
        assertTrue(banco.hay(ETIQUETA_RADIO_BOTON))
        assertFalse(banco.hay(ETIQUETA_SESION_COMPACTA))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w851dp-h392dp-land-440dpi")
class NotasGrandesSesionHorizontalTest : NotasGrandesSesionBase() {
    @Test
    fun `en horizontal el indicador y la radio tampoco pisan la nota ni el HUD`() {
        poner()
        comprobarSinSolapes()
    }
}
