package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.domain.comunidad.AvisoSesion
import app.trombito.rallycopilot.domain.comunidad.EstadoSesion
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.comunidad.ETIQUETA_SESION_TERMINAR_CONFIRMAR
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

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class PanelSesionMapaTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val yo = EjemploComunidad.yo
    private val ana = EjemploComunidad.ana
    private val luis = EjemploComunidad.luis

    private val conRuta =
        EjemploSesion.activa(
            coches =
                listOf(
                    EjemploSesion.coche(ana, orden = 2, intervaloMs = 12_300L),
                    EjemploSesion.coche(luis, orden = 3, intervaloMs = 4_500L, estimada = true),
                ),
            lider = yo,
        )

    private fun poner(
        activa: EstadoSesion.Activa = conRuta,
        parado: Boolean = true,
        fallo: Boolean = false,
        acciones: AccionesPanelSesion = AccionesPanelSesion(),
    ) = banco.poner {
        RallyCopilotTheme(darkTheme = true) {
            DesplegableDePrueba(SesionEnMapa(activa, acciones = acciones, fallo = fallo), parado = parado)
        }
    }

    private fun abrir() = banco.pulsar(banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA))

    @Test
    fun `plegado es solo un chip en la barrita con el grupo y los coches, sin tarjeta, y TalkBack la lee`() {
        poner()
        val asa = banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA)
        assertEquals("Compartiendo posición con Amigos, 3 coches", banco.descripcion(asa))
        assertTrue(banco.hay(ETIQUETA_PANEL_SESION_CHIP))
        assertEquals(listOf("3"), banco.textos(banco.conEtiqueta(ETIQUETA_PANEL_SESION_COCHES)))
        assertTrue("la barrita ocupa todo el ancho: ${asa.size}", asa.size.width >= 48 * 3)
        assertFalse("plegado no hay tarjeta de la salida", banco.hay(ETIQUETA_PANEL_SESION))
        assertFalse("plegado no lista a nadie", banco.hay(ETIQUETA_PANEL_SESION_FILA + "Joan"))
        assertFalse(banco.hay(ETIQUETA_PANEL_SESION_TERMINAR))
        assertEquals("Lista cerrada", banco.descripcionEstado(ETIQUETA_DESPLEGABLE_ASA))
        assertFalse(banco.hay(ETIQUETA_PANEL_SESION_FILA + "Ana"))
        abrir()
        assertTrue(banco.hay(ETIQUETA_PANEL_SESION))
        assertEquals("Lista abierta", banco.descripcionEstado(ETIQUETA_DESPLEGABLE_ASA))
    }

    @Test
    fun `con un solo coche el numero es uno`() {
        poner(EjemploSesion.activa(coches = emptyList()))
        assertEquals(listOf("1"), banco.textos(banco.conEtiqueta(ETIQUETA_PANEL_SESION_COCHES)))
        val asa = banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA)
        assertEquals("Compartiendo posición con Amigos, 1 coche", banco.descripcion(asa))
    }

    @Test
    fun `desplegado dice la ruta, la del lider se sigue y sin ruta es libre`() {
        poner(EjemploSesion.activa(coches = listOf(EjemploSesion.coche(ana)), lider = ana))
        abrir()
        assertTrue(banco.textos(banco.conEtiqueta(ETIQUETA_PANEL_SESION_RUTA)).contains("Sigues la ruta del líder"))
        poner(EjemploSesion.activa(coches = listOf(EjemploSesion.coche(ana, orden = null)), conRuta = false))
        abrir()
        assertTrue(banco.textos(banco.conEtiqueta(ETIQUETA_PANEL_SESION_RUTA)).contains("Salida libre, sin ruta"))
        poner()
        abrir()
        assertTrue(banco.textos(banco.conEtiqueta(ETIQUETA_PANEL_SESION_RUTA)).contains("Eres el líder"))
    }

    @Test
    fun `el lider cede el liderazgo al siguiente de la fila parado y en marcha el boton se explica y no se pulsa`() {
        val cedidas = mutableListOf<String>()
        poner(acciones = AccionesPanelSesion(onCeder = { cedidas += it }))
        abrir()
        val ceder = banco.conEtiqueta(ETIQUETA_PANEL_SESION_CEDER)
        assertTrue(banco.estaHabilitado(ceder))
        assertTrue(ceder.size.height >= 48 * 3)
        assertEquals("Ceder el liderazgo a Ana", banco.descripcion(ceder))
        banco.pulsar(ceder)
        assertEquals(listOf(ana.autor), cedidas)
        assertFalse(banco.hay(ETIQUETA_PANEL_SESION_CEDER_PARADO))
        poner(parado = false, acciones = AccionesPanelSesion(onCeder = { cedidas += it }))
        abrir()
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_PANEL_SESION_CEDER)))
        assertTrue(banco.hay(ETIQUETA_PANEL_SESION_CEDER_PARADO))
        assertEquals(listOf(ana.autor), cedidas)
    }

    @Test
    fun `tras ceder el distintivo de lider y el color del chip siguen al lider de ahora`() {
        poner(conRuta.copy(liderActual = ana))
        abrir()
        // «Líder» va primero en el detalle; detrás sigue el intervalo con el coche anterior de la fila.
        assertTrue(banco.descripcion(banco.conEtiqueta(ETIQUETA_PANEL_SESION_FILA + "Ana"))!!.contains("Líder"))
        assertFalse(banco.descripcion(banco.conEtiqueta(ETIQUETA_PANEL_SESION_FILA + "Joan"))!!.contains("Líder"))
        assertFalse("ya no soy el líder: no puedo ceder", banco.hay(ETIQUETA_PANEL_SESION_CEDER))
        assertTrue(banco.textos(banco.conEtiqueta(ETIQUETA_PANEL_SESION_RUTA)).contains("Sigues la ruta del líder"))
    }

    @Test
    fun `quien no es el lider no puede ceder`() {
        poner(EjemploSesion.activa(coches = listOf(EjemploSesion.coche(ana)), lider = ana))
        abrir()
        assertFalse(banco.hay(ETIQUETA_PANEL_SESION_CEDER))
    }

    @Test
    fun `abierto lista a todos con su puesto, color y nombre, y TalkBack los lee`() {
        poner()
        abrir()
        assertEquals(
            "Puesto 1, Joan (tú), Líder",
            banco.descripcion(banco.conEtiqueta(ETIQUETA_PANEL_SESION_FILA + "Joan")),
        )
        assertEquals(
            "Puesto 2, Ana, a 12,3 s del anterior",
            banco.descripcion(banco.conEtiqueta(ETIQUETA_PANEL_SESION_FILA + "Ana")),
        )
        assertEquals(
            "Puesto 3, Luis, a 4,5 s del anterior · posición estimada",
            banco.descripcion(banco.conEtiqueta(ETIQUETA_PANEL_SESION_FILA + "Luis")),
        )
    }

    @Test
    fun `un coche congelado dice hace cuanto no da señal`() {
        val congelado =
            EjemploSesion.activa(
                coches = listOf(EjemploSesion.coche(ana, congelada = true, edadMs = 75_000L, estimada = true)),
            )
        poner(congelado)
        abrir()
        assertTrue(banco.todosLosTextos().any { it.contains("hace 75 s") })
        val larga =
            EjemploSesion.activa(coches = listOf(EjemploSesion.coche(ana, congelada = true, edadMs = 300_000L)))
        banco.poner { RallyCopilotTheme(darkTheme = true) { DesplegableDePrueba(SesionEnMapa(larga)) } }
        abrir() // la composición nueva arranca con la lista cerrada
        assertTrue(banco.todosLosTextos().any { it.contains("hace 5 min") })
    }

    @Test
    fun `sin ruta no hay puestos ni flechas de orden`() {
        val libre = listOf(EjemploSesion.coche(ana, orden = null, intervaloMs = null))
        poner(EjemploSesion.activa(coches = libre, conRuta = false))
        abrir()
        assertTrue(banco.hay(ETIQUETA_PANEL_SESION_FILA + "Ana"))
        assertFalse(banco.hay(ETIQUETA_PANEL_SESION_SUBIR + "Ana"))
        assertFalse(banco.hay(ETIQUETA_PANEL_SESION_ORDEN_PARADO))
    }

    @Test
    fun `parado se reordena con flechas de 48 dp que nombran al piloto y llaman a reordenar`() {
        val ordenes = mutableListOf<List<String>>()
        poner(acciones = AccionesPanelSesion(onReordenar = { ordenes += it }))
        abrir()
        val subirAna = banco.conEtiqueta(ETIQUETA_PANEL_SESION_SUBIR + "Ana")
        assertEquals("Subir un puesto a Ana", banco.descripcion(subirAna))
        assertTrue(subirAna.size.height >= 48 * 3 && subirAna.size.width >= 48 * 3)
        banco.pulsar(subirAna)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PANEL_SESION_BAJAR + "Joan"))
        assertEquals(listOf(listOf(ana.autor, yo.autor, luis.autor), listOf(ana.autor, yo.autor, luis.autor)), ordenes)
        assertFalse(banco.hay(ETIQUETA_PANEL_SESION_ORDEN_PARADO))
    }

    @Test
    fun `los extremos de la fila no tienen flecha util`() {
        poner()
        abrir()
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_PANEL_SESION_SUBIR + "Joan")))
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_PANEL_SESION_BAJAR + "Luis")))
        assertTrue(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_PANEL_SESION_BAJAR + "Joan")))
    }

    @Test
    fun `en marcha no se reordena y avisa de que hay que pararse`() {
        poner(parado = false)
        abrir()
        assertFalse(banco.hay(ETIQUETA_PANEL_SESION_SUBIR + "Ana"))
        assertFalse(banco.hay(ETIQUETA_PANEL_SESION_BAJAR + "Ana"))
        assertTrue(banco.hay(ETIQUETA_PANEL_SESION_ORDEN_PARADO))
        assertTrue(banco.todosLosTextos().contains("Para cambiar el orden, párate."))
    }

    @Test
    fun `los avisos de la fila se ven aunque la lista este cerrada`() {
        val avisos =
            mapOf(
                AvisoSesion.LIDER_PARADO to "Líder parado",
                AvisoSesion.REAGRUPAR to "Reagrupad",
                AvisoSesion.ALGUIEN_SIN_SENAL to "Alguien sin señal",
            )
        avisos.forEach { (aviso, texto) ->
            poner(EjemploSesion.activa(aviso = aviso))
            assertTrue(texto, banco.textos(banco.conEtiqueta(ETIQUETA_PANEL_SESION_AVISO)).contains(texto))
        }
    }

    @Test
    fun `sin aviso ni problemas no hay lineas de estado`() {
        poner()
        assertFalse(banco.hay(ETIQUETA_PANEL_SESION_AVISO))
        assertFalse(banco.hay(ETIQUETA_PANEL_SESION_SIN_CONEXION))
        assertFalse(banco.hay(ETIQUETA_PANEL_SESION_FALLO))
    }

    @Test
    fun `sin conexion y fallo se dicen`() {
        poner(EjemploSesion.activa(sinConexion = true), fallo = true)
        val linea = banco.conEtiqueta(ETIQUETA_PANEL_SESION_SIN_CONEXION)
        assertTrue(banco.textos(linea).contains("Sin conexión con el grupo"))
        assertTrue(banco.hay(ETIQUETA_PANEL_SESION_FALLO))
    }

    @Test
    fun `solo yo con conexion dice esperando al grupo y no sin conexion, con 1 coche`() {
        poner(EjemploSesion.activa(coches = emptyList(), sinConexion = false))
        assertTrue(banco.textos(banco.conEtiqueta(ETIQUETA_PANEL_SESION_ESPERANDO)).contains("Esperando al grupo"))
        assertFalse(banco.hay(ETIQUETA_PANEL_SESION_SIN_CONEXION))
        assertEquals(listOf("1"), banco.textos(banco.conEtiqueta(ETIQUETA_PANEL_SESION_COCHES)))
    }

    @Test
    fun `con otros coches o sin conexion no se dice esperando al grupo`() {
        poner()
        assertFalse(banco.hay(ETIQUETA_PANEL_SESION_ESPERANDO))
    }

    @Test
    fun `terminar pide confirmacion y solo entonces termina`() {
        var terminadas = 0
        poner(acciones = AccionesPanelSesion(onTerminar = { terminadas++ }))
        abrir()
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PANEL_SESION_TERMINAR))
        assertEquals(0, terminadas)
        assertTrue(banco.todosLosTextos().contains("¿Terminar la salida?"))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_SESION_TERMINAR_CONFIRMAR))
        assertEquals(1, terminadas)
    }

    @Test
    fun `todo lo pulsable tiene nombre para TalkBack`() {
        poner(EjemploSesion.activa(aviso = AvisoSesion.REAGRUPAR, sinConexion = true), fallo = true)
        abrir()
        assertTrue(banco.pulsablesSinNombre().isEmpty())
        assertTrue(banco.conEtiqueta(ETIQUETA_PANEL_SESION_TERMINAR).size.height >= 48 * 3)
    }
}
