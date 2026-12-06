package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import app.trombito.rallycopilot.domain.datos.DatosInstalados
import app.trombito.rallycopilot.domain.datos.EstadoDatosMapa
import app.trombito.rallycopilot.domain.datos.EstilosMapa
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.ui.alertas.AlertasUiState
import app.trombito.rallycopilot.ui.alertas.AvisoAlerta
import app.trombito.rallycopilot.ui.alertas.ClaseRadar
import app.trombito.rallycopilot.ui.alertas.ETIQUETA_ALERTA_BANNER
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.copiloto.AccionesCopiloto
import app.trombito.rallycopilot.ui.copiloto.CopilotoEnMapa
import app.trombito.rallycopilot.ui.copiloto.CopilotoUiState
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_MODO_BOTON
import app.trombito.rallycopilot.ui.mapa.cuaderno.ETIQUETA_CUADERNO
import app.trombito.rallycopilot.ui.mapa.cuaderno.ETIQUETA_CUADERNO_ACTUAL
import app.trombito.rallycopilot.ui.mapa.cuaderno.ETIQUETA_CUADERNO_RENGLON_PREFIJO
import app.trombito.rallycopilot.ui.mapa.cuaderno.ETIQUETA_ROADBOOK_CRONO
import app.trombito.rallycopilot.ui.mapa.cuaderno.ETIQUETA_ROADBOOK_MANIOBRA
import app.trombito.rallycopilot.ui.mapa.cuaderno.ETIQUETA_ROADBOOK_SALIR
import app.trombito.rallycopilot.ui.mapa.cuaderno.guiandoConManiobra
import app.trombito.rallycopilot.ui.navegacion.NavegacionEnMapa
import app.trombito.rallycopilot.ui.navegacion.NavegacionUiState
import app.trombito.rallycopilot.ui.navegacion.notas.ETIQUETA_FRANJA_NOTAS
import app.trombito.rallycopilot.ui.navegacion.notas.NotasUiState
import app.trombito.rallycopilot.ui.navegacion.notas.deNota
import app.trombito.rallycopilot.ui.navegacion.notas.nota
import app.trombito.rallycopilot.ui.navegacion.notas.visible
import app.trombito.rallycopilot.ui.navegacion.panelGuiadoMapa
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import app.trombito.rallycopilot.ui.tramos.cronoConocido
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val ETIQUETA_MAPA_FALSO = "mapa-falso"

/** El modo de notas grandes (roadbook) en [MapaScreen]: sustituye al mapa, se activa desde el panel y se recuerda. */
abstract class NotasGrandesBase {
    @get:Rule val limpieza = LimpiezaCompose()

    protected val banco = BancoCompose()
    protected var copiloto by mutableStateOf(CopilotoUiState(cargado = true, notasGrandes = true))
    protected val pedidas = mutableListOf<Boolean>()

    /** Se va deprisa (más de 20 km/h): no cambia ninguno de los botones. */
    protected var marcha by mutableStateOf(false)

    private val datos = EstadoDatosMapa(instalados = DatosInstalados("2026.10.1", 1_000_000, conSatelite = false))
    protected val notas =
        NotasUiState(
            listOf(
                visible(deNota(nota(4, siguienteM = 50)), 120.0, activa = true),
                visible(deNota(nota(2)), 300.0),
                visible(deNota(nota(6)), 450.0),
            ),
        )

    protected val guiando = NavegacionUiState(control = guiandoConManiobra())

    protected fun poner(
        navegacion: NavegacionUiState = NavegacionUiState(control = EstadoNavegacion.Libre(0L, 0.0)),
        notas: NotasUiState = this.notas,
        crono: CronoEnCurso? = null,
        alertas: AlertasUiState = AlertasUiState(),
    ) = banco.poner {
        RallyCopilotTheme {
            MapaScreen(
                estado =
                    MapaUiState(
                        cargando = false,
                        datos = datos,
                        estilos = EstilosMapa("{}", null),
                        velocidadKmh = 0,
                    ),
                vista = EstadoVistaMapa(),
                acciones = AccionesMapa(),
                mapa = { _, m -> Box(m.fillMaxSize().testTag(ETIQUETA_MAPA_FALSO)) },
                navegacion = NavegacionEnMapa(navegacion, panelGuiado = panelGuiadoMapa(), notas = notas),
                copiloto =
                    CopilotoEnMapa(
                        copiloto,
                        AccionesCopiloto(onNotasGrandes = {
                            pedidas += it
                            copiloto = copiloto.copy(notasGrandes = it)
                        }),
                    ),
                alertas = alertas,
                crono = crono,
                enMarcha = marcha,
            )
        }
    }

    protected fun bounds(etiqueta: String) = banco.conEtiqueta(etiqueta).boundsInRoot

    /** El botón de notas grandes está en el desplegable de la hoja: se abre tocando su asa. */
    protected fun abrirDesplegable() = banco.pulsar(banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA))

    protected fun comprobarRoadbookEntero() {
        val raiz = banco.raiz().boundsInRoot
        listOf(ETIQUETA_CUADERNO, ETIQUETA_CUADERNO_ACTUAL, ETIQUETA_CUADERNO_RENGLON_PREFIJO + 2).forEach {
            val b = bounds(it)
            assertTrue("$it sale de la pantalla: $b vs $raiz", b.left >= raiz.left && b.right <= raiz.right)
            assertTrue("$it sale de la pantalla: $b vs $raiz", b.top >= raiz.top && b.bottom <= raiz.bottom)
            assertFalse("$it tapa la velocidad", b.overlaps(bounds(ETIQUETA_VELOCIDAD)))
        }
        assertFalse(
            "los renglones se pisan",
            bounds(ETIQUETA_CUADERNO_RENGLON_PREFIJO + 0).overlaps(bounds(ETIQUETA_CUADERNO_RENGLON_PREFIJO + 1)),
        )
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class NotasGrandesVerticalTest : NotasGrandesBase() {
    @Test
    fun `con notas grandes no hay mapa ni franja pequena y sale el cuaderno con las tres notas`() {
        poner()
        assertTrue(banco.hay(ETIQUETA_ROADBOOK))
        assertTrue(banco.hay(ETIQUETA_CUADERNO))
        assertFalse(banco.hay(ETIQUETA_MAPA_FALSO))
        assertFalse(banco.hay(ETIQUETA_FRANJA_NOTAS))
        val actual = banco.textos(banco.conEtiqueta(ETIQUETA_CUADERNO_RENGLON_PREFIJO + 0))
        assertTrue("DER 4" in actual.joinToString(" ").replace(' ', ' '))
        assertEquals(3, banco.etiquetas(ETIQUETA_CUADERNO_RENGLON_PREFIJO).size)
    }

    @Test
    fun `la nota actual lleva el subrayado en su renglon y las siguientes no`() {
        poner()
        assertEquals(1, banco.etiquetas(ETIQUETA_CUADERNO_ACTUAL).size)
        assertTrue(bounds(ETIQUETA_CUADERNO_ACTUAL).overlaps(bounds(ETIQUETA_CUADERNO_RENGLON_PREFIJO + 0)))
        assertFalse(bounds(ETIQUETA_CUADERNO_ACTUAL).overlaps(bounds(ETIQUETA_CUADERNO_RENGLON_PREFIJO + 1)))
    }

    @Test
    fun `la velocidad sigue en el panel y la pantalla de notas entra entera en vertical`() {
        poner()
        assertTrue(banco.hay(ETIQUETA_VELOCIDAD))
        comprobarRoadbookEntero()
    }

    @Test
    fun `guiando salen la maniobra y el crono en una linea fina, la alerta y todo entra`() {
        poner(
            navegacion = guiando,
            crono = cronoConocido(),
            alertas = AlertasUiState(aviso = AvisoAlerta.Radar(ClaseRadar.FIJO, 500, 50)),
        )
        assertTrue(banco.hay(ETIQUETA_ROADBOOK_MANIOBRA))
        assertTrue(banco.hay(ETIQUETA_ROADBOOK_CRONO))
        assertTrue(banco.hay(ETIQUETA_ALERTA_BANNER))
        assertTrue(bounds(ETIQUETA_ROADBOOK_CRONO).bottom <= bounds(ETIQUETA_CUADERNO).top + 1f)
        comprobarRoadbookEntero()
    }

    @Test
    fun `sin notas por delante sale el estado vacio y no una tarjeta`() {
        poner(notas = NotasUiState())
        assertTrue(banco.hay(ETIQUETA_ROADBOOK_VACIO))
        assertFalse(banco.hay(ETIQUETA_CUADERNO))
        assertTrue("Sin notas por delante" in banco.todosLosTextos())
    }

    @Test
    fun `en este modo no hay columna de botones, ni hoja de conduccion ni desplegable`() {
        poner()
        assertFalse(banco.hay(ETIQUETA_COLUMNA_BOTONES))
        assertFalse(banco.hay(ETIQUETA_CAPAS_BOTON))
        assertFalse(banco.hay(ETIQUETA_ORIENTACION))
        assertFalse(banco.hay(ETIQUETA_MODO_BOTON))
        assertFalse(banco.hay(ETIQUETA_NOTAS_GRANDES_BOTON))
        assertFalse(banco.hay(ETIQUETA_HOJA))
        assertFalse(banco.hay(ETIQUETA_DESPLEGABLE_ASA))
    }

    @Test
    fun `el boton discreto de la cabecera pide volver al mapa, que reaparece con sus botones`() {
        poner()
        assertTrue(banco.esPulsable(banco.conEtiqueta(ETIQUETA_ROADBOOK_SALIR)))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_ROADBOOK_SALIR))
        assertEquals(listOf(false), pedidas)
        assertTrue(banco.hay(ETIQUETA_MAPA_FALSO))
        assertFalse(banco.hay(ETIQUETA_ROADBOOK))
        assertTrue(banco.hay(ETIQUETA_CAPAS_BOTON))
        abrirDesplegable()
        assertEquals("Desactivadas", banco.descripcionEstado(ETIQUETA_NOTAS_GRANDES_BOTON))
    }

    @Test
    fun `con el mapa, el boton lo pasa a notas grandes`() {
        copiloto = copiloto.copy(notasGrandes = false)
        poner()
        assertTrue(banco.hay(ETIQUETA_MAPA_FALSO))
        abrirDesplegable()
        banco.pulsar(banco.conEtiqueta(ETIQUETA_NOTAS_GRANDES_BOTON))
        assertEquals(listOf(true), pedidas)
        assertTrue(banco.hay(ETIQUETA_ROADBOOK))
        assertFalse(banco.hay(ETIQUETA_MAPA_FALSO))
    }

    @Test
    fun `navegando y en marcha rapida el boton de notas grandes sigue en el desplegable, alterna y las capas siguen`() {
        copiloto = copiloto.copy(notasGrandes = false)
        marcha = true
        poner(navegacion = guiando)
        abrirDesplegable()
        assertTrue(banco.hay(ETIQUETA_NOTAS_GRANDES_BOTON))
        assertTrue("las capas siguen a la vista en marcha", banco.hay(ETIQUETA_CAPAS_BOTON))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_NOTAS_GRANDES_BOTON))
        assertEquals(listOf(true), pedidas)
        assertTrue(banco.hay(ETIQUETA_ROADBOOK))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_ROADBOOK_SALIR))
        assertEquals(listOf(true, false), pedidas)
        assertTrue(banco.hay(ETIQUETA_MAPA_FALSO))
    }

    @Test
    fun `en libre y en marcha rapida el boton de notas grandes tambien esta y no se mueve al parar`() {
        copiloto = copiloto.copy(notasGrandes = false)
        marcha = true
        poner()
        abrirDesplegable()
        assertTrue(banco.hay(ETIQUETA_NOTAS_GRANDES_BOTON))
        val deprisa = bounds(ETIQUETA_NOTAS_GRANDES_BOTON)
        marcha = false
        banco.reposo()
        assertTrue(banco.hay(ETIQUETA_CAPAS_BOTON))
        assertEquals(deprisa, bounds(ETIQUETA_NOTAS_GRANDES_BOTON))
    }

    @Test
    fun `sin navegacion el boton de notas grandes tambien esta y en marcha no cambia`() {
        copiloto = copiloto.copy(notasGrandes = false)
        marcha = true
        poner(navegacion = NavegacionUiState())
        abrirDesplegable()
        assertTrue(banco.hay(ETIQUETA_NOTAS_GRANDES_BOTON))
        marcha = false
        banco.reposo()
        assertTrue(banco.hay(ETIQUETA_NOTAS_GRANDES_BOTON))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
class NotasGrandesHorizontalTest : NotasGrandesBase() {
    @Test
    fun `en horizontal el cuaderno ocupa la derecha y todo entra`() {
        poner()
        assertTrue(bounds(ETIQUETA_CUADERNO).left > bounds(ETIQUETA_CUADERNO).width / 4)
        comprobarRoadbookEntero()
    }

    @Test
    fun `en horizontal guiando con alerta y cronometro tampoco se sale nada`() {
        poner(
            navegacion = guiando,
            crono = cronoConocido(),
            alertas = AlertasUiState(aviso = AvisoAlerta.Radar(ClaseRadar.FIJO, 500, 50)),
        )
        assertTrue(banco.hay(ETIQUETA_ROADBOOK_CRONO))
        assertTrue(bounds(ETIQUETA_ROADBOOK_CRONO).right <= bounds(ETIQUETA_CUADERNO).left + 1f)
        comprobarRoadbookEntero()
    }
}

/** En el móvil de Joan (392 dp, 440 dpi) el cuaderno ocupa casi toda la pantalla, con y sin ruta guiada. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class NotasGrandesMovilDeJoanTest : NotasGrandesBase() {
    private fun comprobarOcupacion() {
        val pantalla = banco.raiz().boundsInRoot
        val cuaderno = bounds(ETIQUETA_CUADERNO)
        assertTrue("alto: ${cuaderno.height} de ${pantalla.height}", cuaderno.height >= 0.8f * pantalla.height)
        assertTrue("ancho: ${cuaderno.width} de ${pantalla.width}", cuaderno.width >= 0.9f * pantalla.width)
        assertFalse(banco.hay(ETIQUETA_COLUMNA_BOTONES))
        assertFalse(bounds(ETIQUETA_VELOCIDAD).overlaps(cuaderno))
    }

    @Test
    fun `en libre el cuaderno ocupa casi toda la pantalla`() {
        poner()
        comprobarOcupacion()
    }

    @Test
    fun `guiando con crono el cuaderno sigue ocupando casi toda la pantalla`() {
        poner(navegacion = guiando, crono = cronoConocido())
        comprobarOcupacion()
        assertTrue(bounds(ETIQUETA_ROADBOOK_MANIOBRA).bottom <= bounds(ETIQUETA_CUADERNO).top + 1f)
    }
}
