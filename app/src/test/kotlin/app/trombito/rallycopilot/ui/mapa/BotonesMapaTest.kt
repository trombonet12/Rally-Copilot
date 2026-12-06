package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import app.trombito.rallycopilot.domain.datos.DatosInstalados
import app.trombito.rallycopilot.domain.datos.EstadoDatosMapa
import app.trombito.rallycopilot.domain.datos.EstilosMapa
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.motor.voz.ModoCopiloto
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.comun.fijacion
import app.trombito.rallycopilot.ui.copiloto.AccionesCopiloto
import app.trombito.rallycopilot.ui.copiloto.CopilotoEnMapa
import app.trombito.rallycopilot.ui.copiloto.CopilotoUiState
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_MICROFONO_BOTON
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_MODO_BOTON
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_SILENCIO_BOTON
import app.trombito.rallycopilot.ui.copiloto.modoAlAlternarSilencio
import app.trombito.rallycopilot.ui.navegacion.NavegacionEnMapa
import app.trombito.rallycopilot.ui.navegacion.NavegacionUiState
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val ETIQUETA_MAPA_FALSO = "mapa-falso"
private const val DESLIZAR_PX = 300f

class LogicaBotonesMapaTest {
    @Test
    fun `la velocidad cae en rapida, intermedia o lenta con histeresis entre 10 y 20`() {
        assertEquals(ZonaVelocidad.RAPIDA, zonaDeVelocidad(21))
        assertEquals(ZonaVelocidad.INTERMEDIA, zonaDeVelocidad(20))
        assertEquals(ZonaVelocidad.INTERMEDIA, zonaDeVelocidad(15))
        assertEquals(ZonaVelocidad.INTERMEDIA, zonaDeVelocidad(10))
        assertEquals(ZonaVelocidad.LENTA, zonaDeVelocidad(9))
        assertEquals(ZonaVelocidad.LENTA, zonaDeVelocidad(0))
        assertEquals("sin dato cuenta como parado", ZonaVelocidad.LENTA, zonaDeVelocidad(null))
    }

    @Test
    fun `silenciar alterna entre el silencio y el modo anterior`() {
        assertEquals(ModoCopiloto.SILENCIO, modoAlAlternarSilencio(ModoCopiloto.NOTAS, ModoCopiloto.COMPLETO))
        assertEquals(ModoCopiloto.NOTAS, modoAlAlternarSilencio(ModoCopiloto.SILENCIO, ModoCopiloto.NOTAS))
    }

    @Test
    fun `si no hay modo anterior con voz se vuelve al modo por defecto`() {
        assertEquals(
            ModoCopiloto.POR_DEFECTO,
            modoAlAlternarSilencio(ModoCopiloto.SILENCIO, ModoCopiloto.SILENCIO),
        )
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class BotonesMapaTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private var copiloto by mutableStateOf(CopilotoUiState(cargado = true, modo = ModoCopiloto.NOTAS))
    private val datos = EstadoDatosMapa(instalados = DatosInstalados("2026.10.1", 1_000_000, conSatelite = false))

    private var velocidad by mutableStateOf<Int?>(0)

    private fun poner(velocidadKmh: Int?) {
        velocidad = velocidadKmh
        banco.poner {
            RallyCopilotTheme {
                MapaScreen(
                    estado =
                        MapaUiState(
                            cargando = false,
                            datos = datos,
                            estilos = EstilosMapa("{}", null),
                            velocidadKmh = velocidad,
                        ),
                    vista = EstadoVistaMapa(),
                    acciones = AccionesMapa(),
                    mapa = { _, m -> Box(m.fillMaxSize().testTag(ETIQUETA_MAPA_FALSO)) },
                    navegacion = NavegacionEnMapa(NavegacionUiState(control = EstadoNavegacion.Libre(0L, 0.0))),
                    copiloto =
                        CopilotoEnMapa(
                            copiloto,
                            AccionesCopiloto(onModo = { copiloto = copiloto.copy(modo = it) }),
                        ),
                )
            }
        }
    }

    private fun conVelocidad(kmh: Int?) {
        velocidad = kmh
        banco.reposo()
    }

    /** Sube la hoja tocando su asa: sube hasta que cabe lo que lleva debajo de su fila. */
    private fun abrirDesplegable() {
        banco.pulsar(banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA))
    }

    /** Baja la hoja arrastrando su asa hacia abajo. */
    private fun plegarDesplegable() {
        banco.deslizarVertical(banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA), 2 * DESLIZAR_PX)
    }

    @Test
    fun `el estado en marcha que llega de fuera no esconde ninguno de los tres botones de la derecha`() {
        banco.poner {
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
                    navegacion = NavegacionEnMapa(NavegacionUiState(control = EstadoNavegacion.Libre(0L, 0.0))),
                    copiloto = CopilotoEnMapa(copiloto, AccionesCopiloto()),
                    enMarcha = true,
                )
            }
        }
        derecha.forEach { assertTrue("$it sigue a la vista en marcha", banco.hay(it)) }
    }

    /** Los tres de la derecha: capas, modo del copiloto y brújula. */
    private val derecha = listOf(ETIQUETA_CAPAS_BOTON, ETIQUETA_MODO_BOTON, ETIQUETA_ORIENTACION)

    /** Los del desplegable: silencio, micrófono y notas grandes. */
    private val acciones = listOf(ETIQUETA_SILENCIO_BOTON, ETIQUETA_MICROFONO_BOTON, ETIQUETA_NOTAS_GRANDES_BOTON)

    private fun arriba(etiqueta: String) = banco.conEtiqueta(etiqueta).boundsInRoot.top

    @Test
    fun `a la derecha solo hay tres botones y el resto esta en el desplegable plegado`() {
        poner(velocidadKmh = 0)
        derecha.forEach { assertTrue("falta $it", banco.hay(it)) }
        acciones.forEach { assertFalse("$it no va a la derecha ni plegado", banco.hay(it)) }
        assertEquals(3, banco.conEtiqueta(ETIQUETA_COLUMNA_BOTONES).children.size)
    }

    @Test
    fun `los tres botones de la derecha siguen a la vista a cualquier velocidad`() {
        poner(velocidadKmh = 60)
        derecha.forEach { assertTrue("$it se esconde deprisa", banco.hay(it)) }
        conVelocidad(15)
        banco.esperar(5_000)
        derecha.forEach { assertTrue(banco.hay(it)) }
        conVelocidad(0)
        banco.esperar(3_500)
        derecha.forEach { assertTrue(banco.hay(it)) }
    }

    @Test
    fun `arrastrar la hoja hacia arriba abre el desplegable con las acciones y hacia abajo lo pliega`() {
        poner(velocidadKmh = 0)
        banco.deslizarVertical(banco.conEtiqueta(ETIQUETA_HOJA), -DESLIZAR_PX)
        assertTrue(banco.hay(ETIQUETA_DESPLEGABLE_ACCIONES))
        acciones.forEach { assertTrue("falta $it en el desplegable", banco.hay(it)) }
        derecha.forEach { assertTrue("$it sigue a la derecha", banco.hay(it)) }
        plegarDesplegable()
        assertFalse(banco.hay(ETIQUETA_DESPLEGABLE_ACCIONES))
        acciones.forEach { assertFalse("$it sigue tras plegar", banco.hay(it)) }
    }

    @Test
    fun `tocar el asa tambien abre y tocar el mapa cierra`() {
        poner(velocidadKmh = 0)
        assertTrue(banco.hay(ETIQUETA_DESPLEGABLE_ASA))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA))
        assertTrue(banco.hay(ETIQUETA_DESPLEGABLE_ACCIONES))
        val mapa = banco.conEtiqueta(ETIQUETA_DESPLEGABLE_FONDO).boundsInRoot
        banco.tocarEn(mapa.center.x, mapa.top + 200f)
        banco.esperar(600L) // la hoja baja con una animación
        assertFalse(banco.hay(ETIQUETA_DESPLEGABLE_ACCIONES))
    }

    @Test
    fun `en marcha el desplegable tambien se abre y sus botones siguen ahi`() {
        poner(velocidadKmh = 60)
        abrirDesplegable()
        acciones.forEach { assertTrue("$it en marcha", banco.hay(it)) }
        derecha.forEach { assertTrue("$it en marcha", banco.hay(it)) }
    }

    @Test
    fun `el boton de silenciar activa el silencio y devuelve el modo anterior`() {
        poner(velocidadKmh = 0)
        abrirDesplegable()
        val boton = banco.conEtiqueta(ETIQUETA_SILENCIO_BOTON)
        assertEquals("Silenciar el copiloto", banco.descripcion(boton))
        assertEquals(false, boton.config.getOrNull(SemanticsProperties.Selected))
        banco.pulsar(boton)
        assertEquals(ModoCopiloto.SILENCIO, copiloto.modo)
        banco.reposo()
        val activo = banco.conEtiqueta(ETIQUETA_SILENCIO_BOTON)
        assertEquals(true, activo.config.getOrNull(SemanticsProperties.Selected))
        assertEquals("En silencio", banco.descripcionEstado(ETIQUETA_SILENCIO_BOTON))
        banco.pulsar(activo)
        assertEquals(ModoCopiloto.NOTAS, copiloto.modo)
    }

    @Test
    fun `con el desplegable plegado el silencio se recuerda con el altavoz tachado en el asa`() {
        poner(velocidadKmh = 0)
        assertFalse(banco.hay(ETIQUETA_DESPLEGABLE_SILENCIO))
        abrirDesplegable()
        banco.pulsar(banco.conEtiqueta(ETIQUETA_SILENCIO_BOTON))
        plegarDesplegable()
        assertTrue(banco.hay(ETIQUETA_DESPLEGABLE_SILENCIO))
    }

    @Test
    fun `los tres de la derecha no llevan texto y miden 56 dp`() {
        poner(velocidadKmh = 0)
        derecha.forEach {
            val nodo = banco.conEtiqueta(it)
            val lado = 56 * 3
            assertTrue("$it con texto", banco.textos(nodo).isEmpty())
            assertTrue("$it sin descripcion", !banco.descripcion(nodo).isNullOrBlank())
            assertTrue("$it mide ${nodo.size}", nodo.size.width == lado && nodo.size.height == lado)
        }
    }

    @Test
    fun `los botones del desplegable llevan icono y etiqueta y miden 48 dp o mas`() {
        poner(velocidadKmh = 0)
        abrirDesplegable()
        acciones.forEach {
            val nodo = banco.conEtiqueta(it)
            assertTrue("$it sin descripcion", !banco.descripcion(nodo).isNullOrBlank())
            assertTrue("$it mide ${nodo.size}", nodo.size.width >= 48 * 3 && nodo.size.height >= 48 * 3)
            // Icono de 48 dp y, debajo, su etiqueta (que TalkBack no repite: ya lo dice la descripción).
            assertTrue("$it sin etiqueta debajo: ${nodo.size}", nodo.size.height >= 60 * 3)
        }
        assertTrue(banco.pulsablesSinNombre().isEmpty())
    }

    @Test
    fun `el orden de abajo arriba a la derecha es recentrar, modo y capas`() {
        poner(velocidadKmh = 0)
        derecha.reversed().zipWithNext().forEach { (abajo, encima) ->
            assertTrue("$encima sobre $abajo", arriba(encima) < arriba(abajo))
        }
    }

    @Test
    fun `al abrir la hoja los de la derecha suben con ella, sin pisarla y en el mismo orden`() {
        poner(velocidadKmh = 0)
        val plegado = derecha.associateWith { arriba(it) }
        abrirDesplegable()
        val hoja = banco.conEtiqueta(ETIQUETA_HOJA).boundsInRoot
        derecha.forEach {
            assertTrue("$it no sube con la hoja", arriba(it) < plegado.getValue(it))
            assertTrue("$it pisa la hoja", banco.conEtiqueta(it).boundsInRoot.bottom <= hoja.top + 1f)
        }
        derecha.reversed().zipWithNext().forEach { (abajo, encima) ->
            assertTrue("$encima sobre $abajo", arriba(encima) < arriba(abajo))
        }
    }

    @Test
    fun `entre botones hay al menos 12 dp`() {
        poner(velocidadKmh = 0)
        val cajas = derecha.map { banco.conEtiqueta(it).boundsInRoot }.sortedBy { it.top }
        cajas.zipWithNext().forEach { (a, b) ->
            assertTrue("hueco ${b.top - a.bottom}", b.top - a.bottom >= 12 * 3f - 1f)
        }
    }

    @Test
    fun `con el mapa movido y deprisa recentrar y capas se ven`() {
        velocidad = 60
        banco.poner {
            RallyCopilotTheme {
                MapaScreen(
                    estado =
                        MapaUiState(
                            cargando = false,
                            datos = datos,
                            estilos = EstilosMapa("{}", null),
                            posicion = fijacion(1_000),
                            velocidadKmh = velocidad,
                        ),
                    vista = EstadoVistaMapa(siguiendo = false),
                    acciones = AccionesMapa(),
                    mapa = { _, m -> Box(m.fillMaxSize().testTag(ETIQUETA_MAPA_FALSO)) },
                )
            }
        }
        assertTrue(banco.hay(ETIQUETA_RECENTRAR))
        assertTrue("capas se ve tambien deprisa", banco.hay(ETIQUETA_CAPAS_BOTON))
        conVelocidad(0)
        banco.esperar(3_500)
        assertTrue(banco.hay(ETIQUETA_RECENTRAR))
        assertTrue(banco.hay(ETIQUETA_CAPAS_BOTON))
    }

    @Test
    fun `con el mapa movido la brujula pasa a ser mi ubicacion`() {
        banco.poner {
            RallyCopilotTheme {
                MapaScreen(
                    estado =
                        MapaUiState(
                            cargando = false,
                            datos = datos,
                            estilos = EstilosMapa("{}", null),
                            posicion = fijacion(1_000),
                        ),
                    vista = EstadoVistaMapa(siguiendo = false),
                    acciones = AccionesMapa(),
                    mapa = { _, m -> Box(m.fillMaxSize().testTag(ETIQUETA_MAPA_FALSO)) },
                )
            }
        }
        assertTrue(banco.hay(ETIQUETA_RECENTRAR))
        assertFalse(banco.hay(ETIQUETA_ORIENTACION))
    }
}
