package app.trombito.rallycopilot.ui.comunidad

import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.ETIQUETA_MASCOTA_VACIO
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1600dp-440dpi")
class GruposScreenTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val yo = EjemploComunidad.yo
    private val grupo = EjemploComunidad.grupo(miembros = listOf(yo, EjemploComunidad.ana, EjemploComunidad.luis))
    private val activo = GruposUiState(cargando = false, normasAceptadas = true, yo = yo, grupos = listOf(grupo))

    private fun poner(
        estado: GruposUiState,
        acciones: AccionesGrupos = AccionesGrupos(),
        oscuro: Boolean = true,
    ) = banco.poner { RallyCopilotTheme(darkTheme = oscuro) { GruposScreen(estado, acciones) } }

    @Test
    fun `mientras carga enseña esqueletos y ni botones ni lista`() {
        poner(GruposUiState())
        assertTrue(banco.hay(ETIQUETA_GRUPOS_CARGANDO))
        assertFalse(banco.hay(ETIQUETA_GRUPOS_CREAR))
    }

    @Test
    fun `sin normas invita a leerlas y el boton lleva a ellas`() {
        var vistas = 0
        poner(GruposUiState(cargando = false), AccionesGrupos(onVerNormas = { vistas++ }))
        assertTrue(banco.hay(ETIQUETA_GRUPOS_SIN_NORMAS))
        assertTrue(banco.hay(ETIQUETA_MASCOTA_VACIO))
        assertFalse(banco.hay(ETIQUETA_GRUPOS_CREAR))
        banco.pulsar(banco.pulsableConTexto("Ver las normas"))
        assertEquals(1, vistas)
    }

    @Test
    fun `sin grupos Trombito saluda y quedan crear y unirse`() {
        poner(activo.copy(grupos = emptyList()))
        assertTrue(banco.hay(ETIQUETA_GRUPOS_VACIO))
        assertTrue(banco.hay(ETIQUETA_GRUPOS_CREAR))
        assertTrue(banco.hay(ETIQUETA_GRUPOS_UNIRSE))
    }

    @Test
    fun `la lista enseña mi seudonimo, cada grupo con sus miembros y abre el pulsado`() {
        val abiertos = mutableListOf<String>()
        poner(activo, AccionesGrupos(onAbrirGrupo = { abiertos += it }))
        assertTrue(banco.todosLosTextos().any { it == "Tú: Joan" })
        val fila = banco.conEtiqueta(ETIQUETA_GRUPO_PREFIJO + grupo.id)
        assertEquals("Grupo Amigos, 3 miembros", banco.descripcion(fila))
        banco.pulsar(fila)
        assertEquals(listOf(grupo.id), abiertos)
    }

    @Test
    fun `cada grupo es una tarjeta con las flechas de sus miembros y su lider`() {
        val lider = LiderGrupo(EjemploComunidad.ana, lidera = 2, tramos = 3)
        poner(activo.copy(lideres = mapOf(grupo.id to lider)))
        val tarjeta = banco.conEtiqueta(ETIQUETA_GRUPO_PREFIJO + grupo.id)
        assertEquals("Grupo Amigos, 3 miembros, líder Ana", banco.descripcion(tarjeta))
        val textos = banco.textos(tarjeta)
        assertTrue(textos.contains("Amigos"))
        assertTrue(textos.contains("3 miembros"))
        assertTrue(textos.contains("Líder: Ana · 2 de 3 tramos"))
    }

    @Test
    fun `un grupo sin tiempos lo dice en su tarjeta`() {
        poner(activo)
        val tarjeta = banco.conEtiqueta(ETIQUETA_GRUPO_PREFIJO + grupo.id)
        assertTrue(banco.textos(tarjeta).contains("Sin tiempos todavía"))
    }

    @Test
    fun `crear y unirse piden abrir su dialogo`() {
        var crear = 0
        var unirse = 0
        poner(activo, AccionesGrupos(onAbrirCrear = { crear++ }, onAbrirUnirse = { unirse++ }))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPOS_CREAR))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPOS_UNIRSE))
        assertEquals(1, crear)
        assertEquals(1, unirse)
    }

    @Test
    fun `el dialogo de crear tiene el campo, esta apagado sin nombre y avisa del fallo`() {
        poner(activo.copy(dialogo = DialogoGrupos.CREAR, falloAlCrear = true))
        assertTrue(banco.hay(ETIQUETA_CREAR_CAMPO))
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_CREAR_CONFIRMAR)))
        assertTrue(banco.hay(ETIQUETA_CREAR_FALLO))
    }

    @Test
    fun `el dialogo de unirse ofrece escanear el QR o pegar el enlace`() {
        var escaneos = 0
        poner(activo.copy(dialogo = DialogoGrupos.UNIRSE), AccionesGrupos(onEscanear = { escaneos++ }))
        assertTrue(banco.hay(ETIQUETA_UNIRSE_CAMPO))
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_UNIRSE_CONTINUAR)))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_UNIRSE_ESCANEAR))
        assertEquals(1, escaneos)
    }

    @Test
    fun `nada pulsable queda sin nombre para TalkBack, en tema claro`() {
        poner(activo, oscuro = false)
        assertTrue(banco.pulsablesSinNombre().isEmpty())
    }
}
