package app.trombito.rallycopilot.ui.comunidad

import android.content.Intent
import android.net.Uri
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val ETIQUETA_CAMARA_FALSA = "camara-falsa"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1200dp-xxhdpi")
class EscanearYUnirseTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private var leidos = mutableListOf<String>()
    private var pedidos = 0
    private var ajustes = 0
    private var lectorFalso: ((String) -> Unit)? = null
    private var falloFalso: (() -> Unit)? = null

    /** Cámara de pruebas: guarda los callbacks para que el test «lea un QR» o «falle» cuando quiera. */
    private val camaraFalsa: VistaCamara = { modifier: Modifier, alLeer, alFallar ->
        lectorFalso = alLeer
        falloFalso = alFallar
        Text("cámara", Modifier.testTag(ETIQUETA_CAMARA_FALSA).then(modifier))
    }

    private fun permiso(estado: EstadoPermisoCamara) =
        PermisoCamaraUi(estado, pedir = { pedidos++ }, abrirAjustes = { ajustes++ })

    private fun ponerEscaner(
        estado: EstadoPermisoCamara,
        oscuro: Boolean = true,
    ) = banco.poner {
        RallyCopilotTheme(darkTheme = oscuro) {
            EscanearScreen(permiso(estado), onLeido = { leidos += it }, onVolver = {}, camara = camaraFalsa)
        }
    }

    @Test
    fun `sin pedir la cámara se explica para que sirve y el boton la pide`() {
        ponerEscaner(EstadoPermisoCamara.EXPLICAR)
        assertTrue(banco.hay(ETIQUETA_ESCANEAR_EXPLICAR))
        assertFalse(banco.hay(ETIQUETA_CAMARA_FALSA))
        banco.pulsar(banco.pulsableConTexto("Permitir la cámara"))
        assertEquals(1, pedidos)
    }

    @Test
    fun `denegada para siempre manda a los ajustes de la app`() {
        ponerEscaner(EstadoPermisoCamara.DENEGADO_PERMANENTE)
        assertTrue(banco.hay(ETIQUETA_ESCANEAR_DENEGADO))
        banco.pulsar(banco.pulsableConTexto("Abrir los ajustes"))
        assertEquals(1, ajustes)
        assertFalse(banco.hay(ETIQUETA_CAMARA_FALSA))
    }

    @Test
    fun `con permiso enseña la camara con su ayuda y entrega el texto leido`() {
        ponerEscaner(EstadoPermisoCamara.CONCEDIDO)
        assertTrue(banco.hay(ETIQUETA_CAMARA_FALSA))
        assertTrue(banco.hay(ETIQUETA_ESCANEAR_AYUDA))
        checkNotNull(lectorFalso)("rc1.algo")
        assertEquals(listOf("rc1.algo"), leidos)
    }

    @Test
    fun `si la camara no se puede abrir lo dice en vez de quedarse en negro`() {
        ponerEscaner(EstadoPermisoCamara.CONCEDIDO)
        checkNotNull(falloFalso)()
        banco.reposo()
        assertTrue(banco.hay(ETIQUETA_ESCANEAR_FALLO))
        assertFalse(banco.hay(ETIQUETA_CAMARA_FALSA))
    }

    @Test
    fun `el permiso de la camara se deduce del sistema`() {
        fun estado(
            concedido: Boolean,
            pedido: Boolean,
            rationale: Boolean,
        ) = estadoPermisoCamara(concedido, yaPedido = pedido, mostrarRationale = rationale)
        assertEquals(EstadoPermisoCamara.CONCEDIDO, estado(true, pedido = true, rationale = false))
        assertEquals(EstadoPermisoCamara.EXPLICAR, estado(false, pedido = false, rationale = false))
        assertEquals(EstadoPermisoCamara.EXPLICAR, estado(false, pedido = true, rationale = true))
        assertEquals(EstadoPermisoCamara.DENEGADO_PERMANENTE, estado(false, pedido = true, rationale = false))
    }

    @Composable
    private fun Dialogos(
        estado: UnirseUiState,
        acciones: AccionesUnirse,
    ) = RallyCopilotTheme { DialogosUnirse(estado, acciones) }

    @Test
    fun `la confirmacion dice a que grupo te unes y los botones llaman a sus callbacks`() {
        var confirmadas = 0
        var descartadas = 0
        val invitacion = EjemploComunidad.invitacion(nombre = "Los de Sóller")
        val estado = UnirseUiState(invitacion = invitacion, normasAceptadas = true)
        banco.poner {
            Dialogos(estado, AccionesUnirse(onConfirmar = { confirmadas++ }, onDescartar = { descartadas++ }))
        }
        assertTrue(banco.todosLosTextos().contains("Unirte a Los de Sóller"))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_UNIRSE_CONFIRMAR))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_UNIRSE_CANCELAR))
        assertEquals(1, confirmadas)
        assertEquals(1, descartadas)
    }

    @Test
    fun `mientras se une los botones estan apagados y un fallo se anuncia`() {
        val estado =
            UnirseUiState(
                invitacion = EjemploComunidad.invitacion(),
                normasAceptadas = true,
                uniendo = true,
                falloAlUnirse = true,
            )
        banco.poner { Dialogos(estado, AccionesUnirse()) }
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_UNIRSE_CONFIRMAR)))
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_UNIRSE_CANCELAR)))
        assertTrue(banco.hay(ETIQUETA_UNIRSE_FALLO))
    }

    @Test
    fun `sin normas aceptadas no se enseña la confirmacion`() {
        val estado = UnirseUiState(invitacion = EjemploComunidad.invitacion(), normasAceptadas = false)
        banco.poner { Dialogos(estado, AccionesUnirse()) }
        assertFalse(banco.hay(ETIQUETA_UNIRSE_DIALOGO))
    }

    @Test
    fun `una invitacion no valida enseña el motivo y un aviso de datos se lee aparte`() {
        banco.poner {
            Dialogos(UnirseUiState(mensajeInvalida = "La invitación está dañada o incompleta."), AccionesUnirse())
        }
        assertTrue(banco.hay(ETIQUETA_UNIRSE_INVALIDA))
        assertTrue(banco.todosLosTextos().contains("La invitación está dañada o incompleta."))
        banco.poner { Dialogos(UnirseUiState(aviso = "Grupo actualizado: 3 nuevos."), AccionesUnirse()) }
        assertTrue(banco.hay(ETIQUETA_UNIRSE_AVISO))
    }

    @Test
    fun `el enlace web de invitacion da su texto y lo demas se ignora`() {
        val invitacion = EjemploComunidad.invitacion()
        val web = Intent(Intent.ACTION_VIEW, Uri.parse(invitacion.enlace()))
        assertEquals(invitacion.texto(), web.textoDeEnlaceWeb())
        val sinFragmento = Uri.parse(invitacion.enlace().substringBefore('#'))
        assertEquals("", Intent(Intent.ACTION_VIEW, sinFragmento).textoDeEnlaceWeb())
        assertNull(Intent(Intent.ACTION_VIEW, Uri.parse(invitacion.esquema())).textoDeEnlaceWeb())
        val ajena = Uri.parse("https://otra.web/Rally-Copilot/unirse/#rc1.x")
        assertNull(Intent(Intent.ACTION_VIEW, ajena).textoDeEnlaceWeb())
        assertNull(Intent(Intent.ACTION_SEND, Uri.parse(invitacion.enlace())).textoDeEnlaceWeb())
        assertNull(Intent(Intent.ACTION_MAIN).textoDeEnlaceWeb())
    }
}
