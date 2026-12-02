package app.trombito.rallycopilot.ui.comunidad

import app.trombito.rallycopilot.domain.comunidad.ResumenGrupo
import app.trombito.rallycopilot.motor.comunidad.MarcaCompartida
import app.trombito.rallycopilot.motor.comunidad.PasadaCompartida
import app.trombito.rallycopilot.ui.comun.BancoCompose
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
@Config(qualifiers = "w411dp-h2400dp-xxhdpi")
class GrupoScreenTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val yo = EjemploComunidad.yo
    private val ana = EjemploComunidad.ana
    private val grupo = EjemploComunidad.grupo(miembros = listOf(yo, ana))
    private val celda = "es.07.ma-10.c.001"
    private val lider = EjemploComunidad.clasificacion(celda, "Ma-10 Sóller", EjemploComunidad.puesto(1, ana, 83_400L))
    private val pasada =
        PasadaCompartida(
            celda = celda,
            huella = "h1",
            dia = "2026-11-20",
            totalMs = 83_400L,
            marcas = listOf(MarcaCompartida(0, 0), MarcaCompartida(1000, 83_400L)),
            autor = ana.autor,
            seudonimo = ana.seudonimo,
            color = ana.color,
        )
    private val resumen = ResumenGrupo(grupo, lideres = listOf(lider), ultimos = listOf(pasada))
    private val estado = GrupoUiState(cargando = false, resumen = resumen, yoAutor = yo.autor)

    private fun poner(
        estado: GrupoUiState,
        acciones: AccionesGrupo = AccionesGrupo(),
        oscuro: Boolean = true,
    ) = banco.poner { RallyCopilotTheme(darkTheme = oscuro) { GrupoScreen(estado, acciones) } }

    @Test
    fun `cargando, error y grupo inexistente tienen su estado`() {
        poner(GrupoUiState())
        assertTrue(banco.hay(ETIQUETA_GRUPO_CARGANDO))
        poner(GrupoUiState(cargando = false, error = true))
        assertTrue(banco.hay(ETIQUETA_GRUPO_ERROR))
        poner(GrupoUiState(cargando = false))
        assertTrue(banco.hay(ETIQUETA_GRUPO_NO_EXISTE))
    }

    @Test
    fun `enseña los miembros con su flecha, el lider por tramo y los ultimos records`() {
        poner(estado)
        assertTrue(banco.hay(ETIQUETA_MIEMBRO_PREFIJO + "Joan"))
        assertTrue(banco.hay(ETIQUETA_MIEMBRO_PREFIJO + "Ana"))
        assertEquals("Joan (tú)", banco.descripcion(banco.conEtiqueta(ETIQUETA_MIEMBRO_PREFIJO + "Joan")))
        val tramo = banco.conEtiqueta(ETIQUETA_GRUPO_LIDER_PREFIJO + celda)
        assertTrue(banco.textos(tramo).contains("Ma-10 Sóller"))
        assertTrue(banco.textos(tramo).contains("01:23,4"))
        assertTrue(banco.hay(ETIQUETA_GRUPO_ULTIMO_PREFIJO + 0))
        assertFalse(banco.hay(ETIQUETA_GRUPO_LIDERES_VACIO))
    }

    @Test
    fun `sin tiempos en el grupo lo dice`() {
        poner(estado.copy(resumen = resumen.copy(lideres = emptyList(), ultimos = emptyList())))
        assertTrue(banco.hay(ETIQUETA_GRUPO_LIDERES_VACIO))
        assertFalse(banco.hay(ETIQUETA_GRUPO_ULTIMO_PREFIJO + 0))
    }

    @Test
    fun `un tramo sin nombre en la rejilla sale como tramo sin nombre`() {
        val sinNombre = lider.copy(nombre = null)
        poner(estado.copy(resumen = resumen.copy(lideres = listOf(sinNombre))))
        val tramo = banco.conEtiqueta(ETIQUETA_GRUPO_LIDER_PREFIJO + celda)
        assertTrue(banco.textos(tramo).contains("Tramo sin nombre"))
    }

    @Test
    fun `las acciones llaman a sus callbacks`() {
        var enviar = 0
        var recibir = 0
        poner(estado, AccionesGrupo(onCompartirArchivo = { enviar++ }, onImportar = { recibir++ }))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPO_ENVIAR))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPO_RECIBIR))
        assertEquals(1, enviar)
        assertEquals(1, recibir)
    }

    @Test
    fun `salir juntos esta activo, se lee completo y sin ruta guiada convoca directo`() {
        val convocados = mutableListOf<Boolean>()
        poner(estado, AccionesGrupo(onSalirJuntos = { convocados += it }))
        val juntos = banco.conEtiqueta(ETIQUETA_GRUPO_SALIR_JUNTOS)
        assertTrue(banco.estaHabilitado(juntos))
        assertEquals("Salir juntos: ver en el mapa a los coches del grupo", banco.descripcion(juntos))
        // La etiqueta corta se oculta a TalkBack (clearAndSetSemantics): lo que se lee es la descripción de arriba.
        assertFalse(banco.todosLosTextos().contains("Pronto"))
        banco.pulsar(juntos)
        assertEquals(listOf(false), convocados)
    }

    @Test
    fun `con ruta guiada ofrece compartirla o salir sin ruta`() {
        val convocados = mutableListOf<Boolean>()
        poner(estado.copy(rutaGuiada = true), AccionesGrupo(onSalirJuntos = { convocados += it }))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPO_SALIR_JUNTOS))
        assertTrue(convocados.isEmpty())
        assertTrue(banco.todosLosTextos().contains("Salir juntos con Amigos"))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPO_JUNTOS_CON_RUTA))
        assertEquals(listOf(true), convocados)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPO_SALIR_JUNTOS))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPO_JUNTOS_SIN_RUTA))
        assertEquals(listOf(true, false), convocados)
    }

    @Test
    fun `con una salida en marcha el boton es terminar y pide confirmacion`() {
        var terminadas = 0
        poner(estado.copy(sesionActiva = true), AccionesGrupo(onTerminarSesion = { terminadas++ }))
        val boton = banco.conEtiqueta(ETIQUETA_GRUPO_SALIR_JUNTOS)
        assertEquals("Terminar la salida y dejar de compartir tu posición", banco.descripcion(boton))
        assertEquals("En marcha", banco.descripcionEstado(ETIQUETA_GRUPO_SALIR_JUNTOS))
        banco.pulsar(boton)
        assertEquals(0, terminadas)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_SESION_TERMINAR_CONFIRMAR))
        assertEquals(1, terminadas)
    }

    @Test
    fun `ocupado deshabilita salir juntos`() {
        poner(estado.copy(ocupado = true))
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_GRUPO_SALIR_JUNTOS)))
    }

    @Test
    fun `invitar abre el QR con el enlace y compartirlo lo entrega con el nombre`() {
        val enviados = mutableListOf<Pair<String, String>>()
        poner(estado, AccionesGrupo(onCompartirEnlace = { nombre, enlace -> enviados += nombre to enlace }))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPO_INVITAR))
        assertTrue(banco.hay(ETIQUETA_INVITAR_QR))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_INVITAR_COMPARTIR))
        assertEquals(listOf("Amigos" to grupo.invitacion.enlace()), enviados)
    }

    @Test
    fun `salir del grupo pide confirmacion antes de salir`() {
        var salidas = 0
        poner(estado, AccionesGrupo(onSalir = { salidas++ }))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPO_SALIR))
        assertEquals(0, salidas)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPO_SALIR_CONFIRMAR))
        assertEquals(1, salidas)
    }

    @Test
    fun `ocupado enseña la barra de progreso y apaga las acciones`() {
        poner(estado.copy(ocupado = true))
        assertTrue(banco.hay(ETIQUETA_GRUPO_OCUPADO))
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_GRUPO_ENVIAR)))
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_GRUPO_SALIR)))
    }

    @Test
    fun `nada pulsable queda sin nombre para TalkBack, en tema claro`() {
        poner(estado, oscuro = false)
        assertTrue(banco.pulsablesSinNombre().isEmpty())
    }
}
