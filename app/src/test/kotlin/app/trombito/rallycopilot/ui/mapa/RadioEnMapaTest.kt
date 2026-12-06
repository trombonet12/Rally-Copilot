package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.domain.comunidad.EstadoRadio
import app.trombito.rallycopilot.domain.comunidad.FalloRadio
import app.trombito.rallycopilot.domain.comunidad.HablaPorRadio
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.comunidad.AccionesRadio
import app.trombito.rallycopilot.ui.comunidad.ETIQUETA_RADIO_AVISO
import app.trombito.rallycopilot.ui.comunidad.ETIQUETA_RADIO_BOTON
import app.trombito.rallycopilot.ui.comunidad.EjemploComunidad
import app.trombito.rallycopilot.ui.comunidad.EjemploSesion
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * La radio del grupo (H47) en el panel desplegable de la salida: botón de mantener para hablar, aviso de quién
 * habla y fallos.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class RadioEnMapaTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val eventos = mutableListOf<String>()
    private val acciones = AccionesRadio(onPulsar = { eventos += "pulsar" }, onSoltar = { eventos += "soltar" })

    /**
     * El botón de la radio vive en el panel desplegable: se abre para llegar a él (el aviso y el fallo se ven
     * plegado).
     */
    private fun poner(radio: EstadoRadio) {
        banco.poner {
            RallyCopilotTheme(darkTheme = true) {
                PanelSesion(
                    activa = EjemploSesion.activa(),
                    parado = true,
                    fallo = false,
                    acciones = AccionesPanelSesion(),
                    radio = radio,
                    accionesRadio = acciones,
                )
            }
        }
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PANEL_SESION_CABECERA))
        // La radio va al final del bloque desplazable del panel: hasta que no se llega a ella no está a la vista.
        banco.desplazarAlFinal()
    }

    @Test
    fun `sin salida activa la radio no ofrece boton`() {
        poner(EstadoRadio(disponible = false))
        assertFalse(banco.hay(ETIQUETA_RADIO_BOTON))
    }

    @Test
    fun `con salida activa hay boton y TalkBack lo lee con su estado`() {
        poner(EstadoRadio(disponible = true))
        val boton = banco.conEtiqueta(ETIQUETA_RADIO_BOTON)
        assertEquals("Radio del grupo. Mantén pulsado para hablar y suelta para enviar.", banco.descripcion(boton))
        assertEquals("Lista", banco.descripcionEstado(ETIQUETA_RADIO_BOTON))
    }

    @Test
    fun `el estado dice si graba o envia`() {
        poner(EstadoRadio(disponible = true, grabando = true))
        assertEquals("Grabando", banco.descripcionEstado(ETIQUETA_RADIO_BOTON))
        poner(EstadoRadio(disponible = true, enviando = true))
        assertEquals("Enviando", banco.descripcionEstado(ETIQUETA_RADIO_BOTON))
    }

    @Test
    fun `mantener pulsado graba y soltar envia, en ese orden`() {
        poner(EstadoRadio(disponible = true))
        banco.mantener(banco.conEtiqueta(ETIQUETA_RADIO_BOTON), ms = 300)
        assertEquals(listOf("pulsar", "soltar"), eventos)
    }

    @Test
    fun `con TalkBack un toque empieza y el siguiente envia`() {
        poner(EstadoRadio(disponible = true))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_RADIO_BOTON))
        assertEquals(listOf("pulsar"), eventos)
        poner(EstadoRadio(disponible = true, grabando = true))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_RADIO_BOTON))
        assertEquals(listOf("pulsar", "soltar"), eventos)
    }

    @Test
    fun `mientras suena una nota, un aviso breve dice quien habla`() {
        poner(EstadoRadio(disponible = true, hablando = HablaPorRadio(EjemploComunidad.ana, desdeMs = 0L)))
        val aviso = banco.conEtiqueta(ETIQUETA_RADIO_AVISO)
        assertEquals("Habla Ana", banco.descripcion(aviso))
    }

    @Test
    fun `sin nota sonando no hay aviso`() {
        poner(EstadoRadio(disponible = true))
        assertFalse(banco.hay(ETIQUETA_RADIO_AVISO))
    }

    @Test
    fun `el ultimo fallo se muestra con su texto`() {
        val textos =
            mapOf(
                FalloRadio.SIN_MICROFONO to "No se puede usar el micrófono",
                FalloRadio.SIN_AUDIO to "No se ha grabado nada",
                FalloRadio.SIN_CONEXION to "No se ha podido enviar",
                FalloRadio.SIN_SESION to "No hay salida en grupo",
            )
        textos.forEach { (fallo, texto) ->
            poner(EstadoRadio(disponible = true, fallo = fallo))
            assertTrue("falta «$texto»", texto in banco.todosLosTextos())
            assertTrue(banco.hay(ETIQUETA_PANEL_RADIO_FALLO))
        }
    }
}
