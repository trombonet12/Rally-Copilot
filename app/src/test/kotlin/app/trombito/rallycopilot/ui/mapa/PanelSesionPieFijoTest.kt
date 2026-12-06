package app.trombito.rallycopilot.ui.mapa

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import app.trombito.rallycopilot.domain.comunidad.EstadoRadio
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.motor.comunidad.PaletaMiembros
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.comunidad.AccionesRadio
import app.trombito.rallycopilot.ui.comunidad.ETIQUETA_RADIO_BOTON
import app.trombito.rallycopilot.ui.comunidad.EjemploComunidad
import app.trombito.rallycopilot.ui.comunidad.EjemploSesion
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val DENSIDAD = 2.75f
private const val ALTO_MAX_LISTA_DP = 120f
private const val ALTO_MAX_LISTA_APAISADO_DP = 96f

/**
 * Con muchos coches el desplegable con la salida desplaza solo la lista: «Ceder» y «Terminar» van en un pie fijo,
 * debajo de la lista y dentro del panel, y la radio con los botones de acción, encima de ella, en tema oscuro y en
 * claro, a 440 dpi (el móvil de Joan).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class PanelSesionPieFijoTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val extras =
        listOf("Marta", "Pau", "Nuria", "Biel").mapIndexed { i, nombre ->
            Miembro("e${i}eeeeeeeeeeeeee".take(16), nombre, PaletaMiembros.colores[i + 1])
        }
    private val coches =
        (listOf(EjemploComunidad.ana, EjemploComunidad.luis, EjemploComunidad.pepe) + extras).mapIndexed { i, m ->
            EjemploSesion.coche(m, orden = i + 2)
        }
    private val activa = EjemploSesion.activa(coches = coches, lider = EjemploComunidad.yo)

    private fun poner(
        oscuro: Boolean,
        compacto: Boolean = false,
    ) = banco.poner {
        RallyCopilotTheme(darkTheme = oscuro) {
            DesplegableDePrueba(
                sesion =
                    SesionEnMapa(
                        activa = activa,
                        radio = EstadoRadio(disponible = true),
                        accionesRadio = AccionesRadio(),
                    ),
                compacto = compacto,
            )
        }
    }

    private fun bounds(etiqueta: String): Rect = banco.conEtiqueta(etiqueta).boundsInRoot

    private fun lista() = banco.nodos().first { it.config.contains(SemanticsProperties.VerticalScrollAxisRange) }

    private fun comprobar(
        oscuro: Boolean,
        compacto: Boolean,
        altoMaxDp: Float,
    ) {
        poner(oscuro, compacto)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA))
        val panel = bounds(ETIQUETA_PANEL_SESION)
        val lista = lista().boundsInRoot
        assertTrue("la lista es la que se desplaza y tiene tope: $lista", lista.height <= altoMaxDp * DENSIDAD + 1f)
        val radio = bounds(ETIQUETA_RADIO_BOTON)
        assertTrue("la radio va con los botones, sobre la lista: $radio vs $lista", radio.bottom <= lista.top + 1f)
        assertTrue("la radio dentro del panel", radio.top >= panel.top && radio.bottom <= panel.bottom)
        assertTrue("la radio es un objetivo de 48 dp: $radio", radio.height >= 48 * DENSIDAD - 1f)
        listOf(ETIQUETA_PANEL_SESION_CEDER, ETIQUETA_PANEL_SESION_TERMINAR).forEach { etiqueta ->
            val b = bounds(etiqueta)
            assertTrue("$etiqueta debajo de la lista: $b vs $lista", b.top >= lista.bottom - 1f)
            assertTrue("$etiqueta dentro del panel: $b vs $panel", b.bottom <= panel.bottom && b.top >= panel.top)
            assertTrue("$etiqueta es un objetivo de 48 dp: $b", b.height >= 48 * DENSIDAD - 1f)
        }
        assertTrue("el pie existe", banco.hay(ETIQUETA_PANEL_SESION_PIE))
    }

    @Test
    fun `con siete coches el pie queda fijo bajo la lista en oscuro`() = comprobar(true, false, ALTO_MAX_LISTA_DP)

    @Test
    fun `con siete coches el pie queda fijo bajo la lista en claro`() = comprobar(false, false, ALTO_MAX_LISTA_DP)

    @Test
    fun `en apaisado la lista es mas baja y el pie sigue fijo`() = comprobar(true, true, ALTO_MAX_LISTA_APAISADO_DP)
}
