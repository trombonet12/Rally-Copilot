package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import app.trombito.rallycopilot.domain.comunidad.EstadoRadio
import app.trombito.rallycopilot.domain.datos.DatosInstalados
import app.trombito.rallycopilot.domain.datos.EstadoDatosMapa
import app.trombito.rallycopilot.domain.datos.EstilosMapa
import app.trombito.rallycopilot.domain.navegacion.Destino
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.EstadoRuta
import app.trombito.rallycopilot.motor.ruta.Maniobra
import app.trombito.rallycopilot.motor.ruta.Ruta
import app.trombito.rallycopilot.motor.ruta.TipoManiobra
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.ConEscalaDeFuente
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.comunidad.AccionesRadio
import app.trombito.rallycopilot.ui.comunidad.EjemploComunidad
import app.trombito.rallycopilot.ui.comunidad.EjemploSesion
import app.trombito.rallycopilot.ui.comunidad.GrupoElegible
import app.trombito.rallycopilot.ui.comunidad.SalirJuntosUi
import app.trombito.rallycopilot.ui.maniobras.ETIQUETA_BANNER
import app.trombito.rallycopilot.ui.navegacion.NavegacionEnMapa
import app.trombito.rallycopilot.ui.navegacion.NavegacionUiState
import app.trombito.rallycopilot.ui.navegacion.notas.ETIQUETA_FRANJA_NOTAS
import app.trombito.rallycopilot.ui.navegacion.notas.NotasUiState
import app.trombito.rallycopilot.ui.navegacion.notas.deNota
import app.trombito.rallycopilot.ui.navegacion.notas.nota
import app.trombito.rallycopilot.ui.navegacion.notas.visible
import app.trombito.rallycopilot.ui.navegacion.panelGuiadoMapa
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import app.trombito.rallycopilot.ui.tramos.ETIQUETA_CRONO_COLUMNA
import app.trombito.rallycopilot.ui.tramos.ETIQUETA_CRONO_HUD
import app.trombito.rallycopilot.ui.tramos.cronoConocido
import app.trombito.rallycopilot.ui.tramos.sector
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * En ruta guiada con el panel del tramo y una salida en vivo, a 392 dp y 440 dpi (el móvil de Joan), en vertical y en
 * horizontal: ni la columna del tramo, ni el panel de la salida, ni la píldora de velocidad se pisan entre sí ni pisan
 * la maniobra, la hoja o los botones. Y en libre, el panel del tramo ocupa el hueco del banner, compacto y sin
 * parciales.
 */
abstract class MapaScreenSolapesBase {
    @get:Rule val limpieza = LimpiezaCompose()

    protected val banco = BancoCompose()
    private val datos = EstadoDatosMapa(instalados = DatosInstalados("2026.10.1", 1_000_000, conSatelite = false))
    private val destino = Destino("Cala Figuera", PuntoGeo(39.3, 3.1))
    private val izquierda = Maniobra(TipoManiobra.IZQUIERDA, "instrucción", listOf("Ma-10"), 0, 1, 800.0, 30.0, null)
    private val recto = Maniobra(TipoManiobra.RECTO, "instrucción", emptyList(), 0, 1, 500.0, 30.0, null)
    private val ruta =
        Ruta(
            puntos = listOf(PuntoGeo(39.0, 3.0), PuntoGeo(39.1, 3.1)),
            maniobras = listOf(izquierda, recto),
            longitudM = 1_300.0,
            tiempoS = 120.0,
        )
    private val progreso =
        EstadoRuta(
            progresoM = 100.0,
            distanciaRestanteM = 12_400.0,
            tiempoRestanteS = 3_900.0,
            llegadaMs = 1_700_000_000_000L,
            maniobraActual = izquierda,
            distanciaAManiobraM = 352.0,
            maniobraSiguiente = recto,
            distanciaALaRutaM = 3.0,
            llegado = false,
        )
    private val guiando =
        NavegacionUiState(
            control = EstadoNavegacion.Guiando(destino, PerfilRuta.MAS_RAPIDA, ruta, progreso, false),
        )
    private val libre = NavegacionUiState(control = EstadoNavegacion.Libre(0L, 0.0))
    private val notas =
        NotasUiState(listOf(visible(deNota(nota(4, siguienteM = 50)), 30.0), visible(deNota(nota(2)), 300.0)))
    private val crono = cronoConocido(parciales = listOf(sector(1, -300L), sector(2, 1_200L)))
    private val sesionActiva =
        EjemploSesion.activa(
            coches =
                listOf(
                    EjemploSesion.coche(EjemploComunidad.ana, orden = 2),
                    EjemploSesion.coche(EjemploComunidad.luis, orden = 3),
                ),
            lider = EjemploComunidad.yo,
        )

    protected fun poner(
        enMarcha: Boolean = false,
        conSesion: Boolean = true,
        navegacion: NavegacionUiState = guiando,
        conGrupos: Boolean = false,
        escala: Float = 1f,
    ) {
        val sesion =
            SesionEnMapa(
                activa = sesionActiva.takeIf { conSesion },
                radio = EstadoRadio(disponible = true),
                accionesRadio = AccionesRadio(),
                salirJuntos =
                    SalirJuntosUi(
                        grupos = if (conGrupos) listOf(GrupoElegible("g1", "Amigos")) else emptyList(),
                    ),
            )
        banco.poner {
            RallyCopilotTheme(darkTheme = true) {
                ConEscalaDeFuente(escala) {
                    MapaScreen(
                        estado =
                            MapaUiState(
                                cargando = false,
                                datos = datos,
                                estilos = EstilosMapa("{}", null),
                                velocidadKmh = if (enMarcha) 63 else 0,
                            ),
                        vista = EstadoVistaMapa(),
                        acciones = AccionesMapa(),
                        mapa = { _, m -> Box(m.fillMaxSize().testTag("mapa-falso")) },
                        navegacion = NavegacionEnMapa(navegacion, panelGuiado = panelGuiadoMapa(), notas = notas),
                        crono = crono,
                        enMarcha = enMarcha,
                        sesion = sesion,
                    )
                }
            }
        }
    }

    protected fun libre() = libre

    protected fun bounds(etiqueta: String): Rect = banco.conEtiqueta(etiqueta).boundsInRoot

    protected fun abrirPanel() {
        banco.pulsar(banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA))
        asentar()
    }

    /**
     * Un fotograma más: la altura de la zona de abajo se mide al colocarla y el hueco del tramo se ajusta en el
     * siguiente, como en el móvil; sin él, el último cambio se queda sin aplicar en la JVM.
     */
    protected fun asentar() = repeat(2) { banco.reposo() }

    /** Sube la hoja de conducción tocando su asa: sube hasta que cabe lo que lleva debajo de su fila. */
    protected fun abrirDesplegable() {
        banco.pulsar(banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA))
        asentar()
    }

    /**
     * La columna del tramo y la velocidad no se pisan entre sí ni pisan lo demás. Con la hoja subida ([panel]) lo que
     * descubre crece desde la propia hoja: empieza dentro de ella, bajo su fila. Plegada ([panel] nulo) no hay ninguna
     * tarjeta de la salida: solo su chip dentro de la hoja.
     */
    protected fun comprobarSinSolapes(panel: String? = null) {
        val propios = listOf(ETIQUETA_CRONO_COLUMNA, ETIQUETA_VELOCIDAD)
        // Con la hoja subida (con Qué canta no cabe junto a ella) la columna de la derecha se esconde: solo si está.
        val columna = listOf(ETIQUETA_COLUMNA_BOTONES).filter { banco.hay(it) }
        // Con la hoja casi arriba del todo el banner se funde (ya lo tapa): solo si está.
        val resto = listOf(ETIQUETA_BANNER).filter { banco.hay(it) } + ETIQUETA_HOJA + columna
        val raiz = banco.raiz().boundsInRoot
        if (panel == null) {
            assertFalse("no hay tarjeta de la salida flotando", banco.hay(ETIQUETA_PANEL_SESION))
            assertFalse(banco.hay(ETIQUETA_DESPLEGABLE))
        }
        (propios + resto).forEach { etiqueta ->
            val b = bounds(etiqueta)
            assertTrue("$etiqueta sale de la pantalla: $b vs $raiz", b.left >= raiz.left && b.right <= raiz.right)
            assertTrue("$etiqueta sale de la pantalla: $b vs $raiz", b.top >= raiz.top && b.bottom <= raiz.bottom)
        }
        propios.forEach { a ->
            (propios + resto).filter { it != a }.forEach { b ->
                assertFalse("$a pisa a $b: ${bounds(a)} vs ${bounds(b)}", bounds(a).overlaps(bounds(b)))
            }
        }
        panel?.let {
            val hoja = bounds(ETIQUETA_HOJA)
            val contenido = bounds(it)
            assertTrue("$it empieza dentro de la hoja: $contenido vs $hoja", contenido.top >= hoja.top)
            assertTrue("$it empieza dentro de la hoja: $contenido vs $hoja", contenido.top < hoja.bottom)
            assertFalse("$it no pisa la velocidad", contenido.overlaps(bounds(ETIQUETA_VELOCIDAD)))
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class MapaScreenSolapesVerticalTest : MapaScreenSolapesBase() {
    @Test
    fun `parado y plegado nada se pisa`() {
        poner()
        comprobarSinSolapes()
    }

    @Test
    fun `en marcha nada se pisa`() {
        poner(enMarcha = true)
        comprobarSinSolapes()
    }

    @Test
    fun `con el panel de la salida desplegado nada se pisa`() {
        poner()
        abrirPanel()
        comprobarSinSolapes(ETIQUETA_PANEL_SESION)
    }

    @Test
    fun `la columna del tramo va a la izquierda y es minima`() {
        poner()
        val columna = bounds(ETIQUETA_CRONO_COLUMNA)
        assertTrue("pegada a la izquierda: $columna", columna.left < 24 * 2.75f)
        assertTrue("minima, bajo la maniobra: $columna", columna.width < 392 * 2.75f / 3)
        assertTrue(columna.top >= bounds(ETIQUETA_BANNER).bottom)
        assertFalse("en guiado no hay HUD ancho", banco.hay(ETIQUETA_CRONO_HUD))
    }

    @Test
    fun `con salida el chip va en la barrita de la hoja y no hay tarjeta sobre la velocidad`() {
        poner()
        assertFalse("sin tarjeta flotante", banco.hay(ETIQUETA_PANEL_SESION))
        val chip = bounds(ETIQUETA_PANEL_SESION_CHIP)
        val hoja = bounds(ETIQUETA_HOJA)
        assertTrue("el chip dentro de la hoja: $chip vs $hoja", hoja.contains(chip.center))
        assertTrue("el chip es pequeno: $chip", chip.height < 32 * 2.75f && chip.width < 180 * 2.75f)
        assertTrue("el chip bajo la velocidad: $chip", chip.top >= bounds(ETIQUETA_VELOCIDAD).bottom)
    }

    @Test
    fun `en libre el panel del tramo es el HUD compacto sin parciales y bajo las notas`() {
        poner(conSesion = false, navegacion = libre())
        val hud = bounds(ETIQUETA_CRONO_HUD)
        assertFalse(banco.hay(ETIQUETA_CRONO_COLUMNA))
        assertTrue("sin parciales", banco.etiquetas("crono-parcial-").isEmpty())
        assertTrue("compacto: $hud", hud.height < 100 * 2.75f)
    }

    @Test
    fun `con grupos y sin salida el boton de salir juntos esta en el desplegable sin pisar nada`() {
        poner(conSesion = false, conGrupos = true)
        assertFalse("plegado no hay botones de acción", banco.hay(ETIQUETA_SALIR_JUNTOS_BOTON))
        abrirDesplegable()
        val boton = bounds(ETIQUETA_SALIR_JUNTOS_BOTON)
        val acciones = bounds(ETIQUETA_DESPLEGABLE_ACCIONES)
        assertTrue("dentro de las acciones: $boton vs $acciones", acciones.contains(boton.center))
        if (banco.hay(ETIQUETA_COLUMNA_BOTONES)) {
            assertFalse("ya no va en la columna de la derecha", bounds(ETIQUETA_COLUMNA_BOTONES).overlaps(boton))
        }
        assertTrue("objetivo de 48 dp", boton.width >= 48 * 2.75f && boton.height >= 48 * 2.75f)
        assertFalse(banco.hay(ETIQUETA_PANEL_SESION))
        comprobarSinSolapes(ETIQUETA_DESPLEGABLE)
    }

    @Test
    fun `sin salida y abierto el desplegable no pisa nada en marcha ni parado`() {
        poner(conSesion = false, conGrupos = true, enMarcha = true)
        abrirDesplegable()
        comprobarSinSolapes(ETIQUETA_DESPLEGABLE)
    }

    @Test
    fun `en marcha el boton de salir juntos se abre con el desplegable`() {
        poner(enMarcha = true, conSesion = false, conGrupos = true)
        abrirDesplegable()
        assertTrue(banco.hay(ETIQUETA_SALIR_JUNTOS_BOTON))
    }

    @Test
    fun `sin grupos no hay boton de salir juntos`() {
        poner(conSesion = false, conGrupos = false)
        assertFalse(banco.hay(ETIQUETA_SALIR_JUNTOS_BOTON))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w851dp-h392dp-land-440dpi")
class MapaScreenSolapesHorizontalTest : MapaScreenSolapesBase() {
    @Test
    fun `parado y plegado nada se pisa`() {
        poner()
        comprobarSinSolapes()
    }

    @Test
    fun `en marcha nada se pisa`() {
        poner(enMarcha = true)
        comprobarSinSolapes()
    }

    @Test
    fun `con el panel de la salida desplegado la hoja ocupa su lado y la velocidad sigue sobre ella`() {
        poner()
        abrirPanel()
        val raiz = banco.raiz().boundsInRoot
        val hoja = bounds(ETIQUETA_HOJA)
        val velocidad = bounds(ETIQUETA_VELOCIDAD)
        assertTrue("la salida está en la hoja", banco.hay(ETIQUETA_PANEL_SESION))
        assertTrue("la hoja cabe en la pantalla: $hoja vs $raiz", hoja.top >= raiz.top && hoja.bottom <= raiz.bottom)
        assertTrue("la velocidad sobre la hoja: $velocidad vs $hoja", velocidad.bottom <= hoja.top + 1f)
        assertFalse("los botones de la derecha no la pisan", bounds(ETIQUETA_COLUMNA_BOTONES).overlaps(hoja))
    }

    @Test
    fun `con grupos y sin salida el desplegable abierto cabe en la pantalla y no pisa nada`() {
        poner(conSesion = false, conGrupos = true)
        abrirDesplegable()
        val boton = bounds(ETIQUETA_SALIR_JUNTOS_BOTON)
        val raiz = banco.raiz().boundsInRoot
        assertTrue("cabe: $boton vs $raiz", boton.top >= raiz.top && boton.bottom <= raiz.bottom)
        assertFalse(boton.overlaps(bounds(ETIQUETA_VELOCIDAD)))
        assertTrue("el boton esta en la hoja que sube", bounds(ETIQUETA_HOJA).contains(boton.center))
        comprobarSinSolapes(ETIQUETA_DESPLEGABLE)
    }
}

/**
 * Con la letra del sistema a 1,3 (el móvil de Joan en grande), en vertical a 440 dpi: con la hoja a media altura los
 * botones de la derecha no suben sobre el banner ni el carrete de notas, y con la hoja arriba del todo la píldora de
 * velocidad no recorta el cartel de la ruta (que se funde mientras tanto y vuelve al plegarla).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class MapaScreenSolapesFuenteGrandeTest : MapaScreenSolapesBase() {
    private fun asa() = banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA)

    private fun noTapanLoDeArriba() {
        if (!banco.hay(ETIQUETA_COLUMNA_BOTONES)) return
        val columna = bounds(ETIQUETA_COLUMNA_BOTONES)
        listOf(ETIQUETA_BANNER, ETIQUETA_FRANJA_NOTAS).filter { banco.hay(it) }.forEach {
            assertFalse("los botones tapan $it: $columna vs ${bounds(it)}", columna.overlaps(bounds(it)))
        }
    }

    @Test
    fun `plegada y a media altura los botones no tapan el banner ni el carrete`() {
        poner(escala = 1.3f, conSesion = false, conGrupos = true)
        assertTrue("plegada la columna está", banco.hay(ETIQUETA_COLUMNA_BOTONES))
        noTapanLoDeArriba()
        abrirDesplegable()
        noTapanLoDeArriba()
    }

    @Test
    fun `con la hoja arriba del todo la velocidad no pisa el cartel y al plegarla vuelve`() {
        poner(escala = 1.3f)
        val raiz = banco.raiz().boundsInRoot
        banco.deslizarVertical(asa(), -raiz.height)
        val velocidad = bounds(ETIQUETA_VELOCIDAD)
        assertTrue("la velocidad sigue a la vista: $velocidad", velocidad.top >= raiz.top - 1f)
        if (banco.hay(ETIQUETA_BANNER)) {
            assertFalse("la velocidad recorta el cartel", velocidad.overlaps(bounds(ETIQUETA_BANNER)))
        }
        assertFalse("sin cartel bajo la velocidad", banco.hay(ETIQUETA_BANNER))
        banco.deslizarVertical(asa(), raiz.height)
        assertTrue("al plegarla el cartel vuelve", banco.hay(ETIQUETA_BANNER))
        noTapanLoDeArriba()
    }
}
