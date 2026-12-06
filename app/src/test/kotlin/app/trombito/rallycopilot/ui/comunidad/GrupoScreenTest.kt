package app.trombito.rallycopilot.ui.comunidad

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.domain.comunidad.ResumenGrupo
import app.trombito.rallycopilot.domain.comunidad.TrazaCelda
import app.trombito.rallycopilot.motor.comunidad.MarcaCompartida
import app.trombito.rallycopilot.motor.comunidad.PasadaCompartida
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.ETIQUETA_SEGMENTO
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

/** La pantalla de un grupo con sus tres pestañas, a 440 dpi (la densidad del móvil de Joan). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2400dp-440dpi")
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
    private val rejilla =
        listOf(
            TrazaCelda(celda, listOf(PuntoGeo(39.70, 2.60), PuntoGeo(39.70, 2.80))),
            TrazaCelda("es.07.ma-10.c.002", listOf(PuntoGeo(39.60, 2.60), PuntoGeo(39.60, 2.80))),
        )
    private val resumen = ResumenGrupo(grupo, lideres = listOf(lider), ultimos = listOf(pasada), rejilla = rejilla)
    private val estado = GrupoUiState(cargando = false, resumen = resumen, yoAutor = yo.autor)

    private fun poner(
        estado: GrupoUiState,
        acciones: AccionesGrupo = AccionesGrupo(),
        oscuro: Boolean = true,
    ) = banco.poner { RallyCopilotTheme(darkTheme = oscuro) { GrupoScreen(estado, acciones) } }

    private fun pestana(pestana: PestanaGrupo) = banco.pulsar(banco.conEtiqueta(ETIQUETA_SEGMENTO + pestana.ordinal))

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
    fun `la cabecera dice el grupo, cuantos sois, cuantos tramos tienen tiempos y ofrece invitar y salir juntos`() {
        poner(estado)
        val cabecera = banco.conEtiqueta(ETIQUETA_GRUPO_CABECERA)
        val textos = banco.textos(cabecera)
        assertTrue(textos.contains("Amigos"))
        assertTrue(textos.contains("2 miembros · 1 tramo con tiempos"))
        assertTrue(banco.hay(ETIQUETA_GRUPO_INVITAR))
        assertTrue(banco.hay(ETIQUETA_GRUPO_SALIR_JUNTOS))
        assertTrue(textos.contains("Invitar"))
        assertTrue(textos.contains("Salir juntos"))
    }

    @Test
    fun `la pestana de ranking es la primera y enseña el mapa con la leyenda de lideres`() {
        poner(estado)
        assertTrue(banco.hay(ETIQUETA_GRUPO_MAPA))
        assertTrue(banco.textos(banco.conEtiqueta(ETIQUETA_GRUPO_LEYENDA)).contains("Ana · 1"))
        assertEquals(
            "Mapa del grupo: 1 tramo con tiempos, pintado del color de su líder",
            banco.descripcion(banco.conEtiqueta(ETIQUETA_GRUPO_MAPA)),
        )
        assertFalse(banco.hay(ETIQUETA_GRUPO_HOJA_CELDA))
        assertFalse(banco.hay(ETIQUETA_GRUPO_MIEMBROS))
    }

    @Test
    fun `tocar un tramo del mapa abre su clasificacion en una hoja y cerrarla la quita`() {
        poner(estado)
        // La celda con tiempos es la de arriba (norte): el toque cae sobre su punto medio, no sobre la de abajo.
        val mapa = banco.conEtiqueta(ETIQUETA_GRUPO_MAPA).boundsInRoot
        val densidad =
            ApplicationProvider
                .getApplicationContext<Context>()
                .resources.displayMetrics.density
        val caja = checkNotNull(CajaMapa.de(celdasDelMapa(resumen)))
        val punto = caja.proyector(mapa.width, mapa.height, 16f * densidad).offset(PuntoGeo(39.70, 2.70))
        banco.tocarEn(mapa.left + punto.x, mapa.top + punto.y)
        assertTrue(banco.hay(ETIQUETA_GRUPO_HOJA_CELDA))
        val textos = banco.todosLosTextos()
        assertTrue(textos.contains("Ma-10 Sóller"))
        assertTrue(textos.contains("01:23,4"))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPO_HOJA_CERRAR))
        assertFalse(banco.hay(ETIQUETA_GRUPO_HOJA_CELDA))
    }

    @Test
    fun `un toque lejos de los tramos con tiempos no abre nada`() {
        poner(estado)
        val mapa = banco.conEtiqueta(ETIQUETA_GRUPO_MAPA).boundsInRoot
        banco.tocarEn(mapa.center.x, mapa.bottom - 4f)
        assertFalse(banco.hay(ETIQUETA_GRUPO_HOJA_CELDA))
    }

    @Test
    fun `sin tiempos en el grupo Trombito lo cuenta y no hay mapa`() {
        poner(estado.copy(resumen = resumen.copy(lideres = emptyList(), ultimos = emptyList())))
        assertTrue(banco.hay(ETIQUETA_GRUPO_LIDERES_VACIO))
        assertFalse(banco.hay(ETIQUETA_GRUPO_MAPA))
    }

    @Test
    fun `con tiempos pero sin la rejilla descargada salen los tramos en lista`() {
        poner(estado.copy(resumen = resumen.copy(rejilla = emptyList())))
        assertTrue(banco.hay(ETIQUETA_GRUPO_SIN_MAPA))
        assertFalse(banco.hay(ETIQUETA_GRUPO_MAPA))
        val tramo = banco.conEtiqueta(ETIQUETA_GRUPO_LIDER_PREFIJO + celda)
        assertTrue(banco.textos(tramo).contains("Ma-10 Sóller"))
        assertTrue(banco.textos(tramo).contains("01:23,4"))
        banco.pulsar(tramo)
        assertTrue(banco.hay(ETIQUETA_GRUPO_HOJA_CELDA))
    }

    @Test
    fun `un tramo sin nombre en la rejilla sale como tramo sin nombre`() {
        poner(estado.copy(resumen = resumen.copy(lideres = listOf(lider.copy(nombre = null)), rejilla = emptyList())))
        val tramo = banco.conEtiqueta(ETIQUETA_GRUPO_LIDER_PREFIJO + celda)
        assertTrue(banco.textos(tramo).contains("Tramo sin nombre"))
    }

    @Test
    fun `la pestana de miembros enseña una tarjeta por piloto con sus records y lo que lidera`() {
        poner(estado)
        pestana(PestanaGrupo.MIEMBROS)
        assertTrue(banco.hay(ETIQUETA_GRUPO_MIEMBROS))
        val tarjetaAna = banco.conEtiqueta(ETIQUETA_MIEMBRO_PREFIJO + "Ana")
        val tarjetaJoan = banco.conEtiqueta(ETIQUETA_MIEMBRO_PREFIJO + "Joan")
        assertEquals("Ana. 1 récord · lidera 1 tramo", banco.descripcion(tarjetaAna))
        assertEquals("Joan (tú). Sin tiempos todavía", banco.descripcion(tarjetaJoan))
        // A ti mismo no te bloqueas; a Ana sí.
        assertFalse(banco.hay(ETIQUETA_GRUPO_BLOQUEAR_PREFIJO + yo.autor))
        assertTrue(banco.hay(ETIQUETA_GRUPO_BLOQUEAR_PREFIJO + ana.autor))
    }

    @Test
    fun `bloquear pide confirmacion y solo entonces bloquea`() {
        val bloqueados = mutableListOf<String>()
        poner(estado, AccionesGrupo(onBloquear = { bloqueados += it }))
        pestana(PestanaGrupo.MIEMBROS)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPO_BLOQUEAR_PREFIJO + ana.autor))
        assertTrue(bloqueados.isEmpty())
        assertTrue(banco.todosLosTextos().contains("¿Bloquear a Ana?"))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPO_BLOQUEAR_CONFIRMAR))
        assertEquals(listOf(ana.autor), bloqueados)
    }

    @Test
    fun `un miembro bloqueado sale apagado al final y se desbloquea de un toque`() {
        val desbloqueados = mutableListOf<String>()
        poner(estado.copy(bloqueados = setOf(ana.autor)), AccionesGrupo(onDesbloquear = { desbloqueados += it }))
        pestana(PestanaGrupo.MIEMBROS)
        assertEquals(
            "Ana. Bloqueado en este móvil",
            banco.descripcion(banco.conEtiqueta(ETIQUETA_MIEMBRO_PREFIJO + "Ana")),
        )
        val boton = banco.conEtiqueta(ETIQUETA_GRUPO_BLOQUEAR_PREFIJO + ana.autor)
        assertEquals("Desbloquear a Ana", banco.descripcion(boton))
        banco.pulsar(boton)
        assertEquals(listOf(ana.autor), desbloqueados)
    }

    @Test
    fun `las acciones de la gestion llaman a sus callbacks`() {
        var enviar = 0
        var recibir = 0
        poner(estado, AccionesGrupo(onCompartirArchivo = { enviar++ }, onImportar = { recibir++ }))
        pestana(PestanaGrupo.MIEMBROS)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPO_ENVIAR))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPO_RECIBIR))
        assertEquals(1, enviar)
        assertEquals(1, recibir)
    }

    @Test
    fun `regenerar la invitacion deja elegir a quien y crea el grupo nuevo`() {
        val creados = mutableListOf<Set<String>>()
        val luis = EjemploComunidad.luis
        val tres = grupo.copy(miembros = listOf(yo, ana, luis))
        poner(estado.copy(resumen = resumen.copy(grupo = tres)), AccionesGrupo(onRegenerar = { creados += it }))
        pestana(PestanaGrupo.MIEMBROS)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPO_REGENERAR))
        // Tú no apareces; los demás vienen marcados. Se quita a Luis.
        assertFalse(banco.hay(ETIQUETA_GRUPO_REGENERAR_ELEGIR_PREFIJO + yo.autor))
        assertTrue(banco.hay(ETIQUETA_GRUPO_REGENERAR_ELEGIR_PREFIJO + ana.autor))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPO_REGENERAR_ELEGIR_PREFIJO + luis.autor))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPO_REGENERAR_CONFIRMAR))
        assertEquals(listOf(setOf(ana.autor)), creados)
    }

    @Test
    fun `los bloqueados no vienen marcados al regenerar`() {
        poner(estado.copy(bloqueados = setOf(ana.autor)))
        pestana(PestanaGrupo.MIEMBROS)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPO_REGENERAR))
        assertFalse(banco.hay(ETIQUETA_GRUPO_REGENERAR_ELEGIR_PREFIJO + ana.autor))
    }

    @Test
    fun `tras regenerar sale el QR del grupo nuevo con a quien dárselo y se va a el`() {
        val nuevo = EjemploComunidad.grupo(id = "fedcba9876543210", nombre = "Amigos")
        val abiertos = mutableListOf<String>()
        var cerrados = 0
        val enviados = mutableListOf<Pair<String, String>>()
        poner(
            estado.copy(regenerado = GrupoRegenerado(nuevo, listOf("Ana", "Luis"))),
            AccionesGrupo(
                onAbrirGrupo = { abiertos += it },
                onCerrarRegenerado = { cerrados++ },
                onCompartirEnlace = { n, e -> enviados += n to e },
            ),
        )
        assertTrue(banco.hay(ETIQUETA_INVITAR_QR))
        assertTrue(banco.todosLosTextos().contains("Dale esta invitación a: Ana, Luis"))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_INVITAR_COMPARTIR))
        assertEquals(listOf("Amigos" to nuevo.invitacion.enlace()), enviados)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_INVITAR_CERRAR))
        assertEquals(1, cerrados)
        assertEquals(listOf(nuevo.id), abiertos)
    }

    @Test
    fun `la pestana de actividad enseña los ultimos records con fecha y tramo, y marca el tiempo lider`() {
        poner(estado)
        pestana(PestanaGrupo.ACTIVIDAD)
        val fila = banco.conEtiqueta(ETIQUETA_GRUPO_ULTIMO_PREFIJO + 0)
        val textos = banco.textos(fila)
        assertTrue(textos.any { it.startsWith("Ana · 01:23,4 · 20 nov") })
        assertTrue(textos.contains("Ma-10 Sóller"))
        assertTrue(banco.descripcion(fila).orEmpty().endsWith("tiempo líder del tramo"))
    }

    @Test
    fun `sin actividad la pestana lo cuenta`() {
        poner(estado.copy(resumen = resumen.copy(ultimos = emptyList())))
        pestana(PestanaGrupo.ACTIVIDAD)
        assertTrue(banco.hay(ETIQUETA_GRUPO_ACTIVIDAD_VACIO))
        assertFalse(banco.hay(ETIQUETA_GRUPO_ULTIMO_PREFIJO + 0))
    }

    @Test
    fun `salir juntos esta activo, se lee completo y sin ruta guiada convoca directo`() {
        val convocados = mutableListOf<Boolean>()
        poner(estado, AccionesGrupo(onSalirJuntos = { convocados += it }))
        val juntos = banco.conEtiqueta(ETIQUETA_GRUPO_SALIR_JUNTOS)
        assertTrue(banco.estaHabilitado(juntos))
        assertEquals("Salir juntos: ver en el mapa a los coches del grupo", banco.descripcion(juntos))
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
    fun `ocupado deshabilita salir juntos, invitar y la gestion`() {
        poner(estado.copy(ocupado = true))
        assertTrue(banco.hay(ETIQUETA_GRUPO_OCUPADO))
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_GRUPO_SALIR_JUNTOS)))
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_GRUPO_INVITAR)))
        pestana(PestanaGrupo.MIEMBROS)
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_GRUPO_ENVIAR)))
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_GRUPO_SALIR)))
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_GRUPO_REGENERAR)))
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
        pestana(PestanaGrupo.MIEMBROS)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPO_SALIR))
        assertEquals(0, salidas)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_GRUPO_SALIR_CONFIRMAR))
        assertEquals(1, salidas)
    }

    @Test
    fun `nada pulsable queda sin nombre para TalkBack en ninguna pestana, en tema claro`() {
        poner(estado, oscuro = false)
        assertTrue(banco.pulsablesSinNombre().isEmpty())
        pestana(PestanaGrupo.MIEMBROS)
        assertTrue(banco.pulsablesSinNombre().isEmpty())
        pestana(PestanaGrupo.ACTIVIDAD)
        assertTrue(banco.pulsablesSinNombre().isEmpty())
    }
}
