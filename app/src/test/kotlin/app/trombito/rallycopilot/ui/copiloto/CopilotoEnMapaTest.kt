package app.trombito.rallycopilot.ui.copiloto

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import app.trombito.rallycopilot.domain.datos.DatosInstalados
import app.trombito.rallycopilot.domain.datos.EstadoDatosMapa
import app.trombito.rallycopilot.domain.datos.EstilosMapa
import app.trombito.rallycopilot.domain.datos.ProgresoDescarga
import app.trombito.rallycopilot.domain.navegacion.Destino
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.voz.VozCopiloto
import app.trombito.rallycopilot.motor.voz.CanalVoz
import app.trombito.rallycopilot.motor.voz.ModoCopiloto
import app.trombito.rallycopilot.ui.ajustes.ETIQUETA_VOZ_DESCARGAR_PREFIJO
import app.trombito.rallycopilot.ui.ajustes.ETIQUETA_VOZ_ESTADO_PREFIJO
import app.trombito.rallycopilot.ui.ajustes.ETIQUETA_VOZ_PROBAR_PRIMERO
import app.trombito.rallycopilot.ui.ajustes.EstadoVozDescarga
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.mapa.AccionesMapa
import app.trombito.rallycopilot.ui.mapa.ETIQUETA_CAPAS_BOTON
import app.trombito.rallycopilot.ui.mapa.ETIQUETA_CAPAS_PANEL
import app.trombito.rallycopilot.ui.mapa.ETIQUETA_COLUMNA_BOTONES
import app.trombito.rallycopilot.ui.mapa.ETIQUETA_DESPLEGABLE_ASA
import app.trombito.rallycopilot.ui.mapa.ETIQUETA_NOTAS_GRANDES_BOTON
import app.trombito.rallycopilot.ui.mapa.ETIQUETA_ORIENTACION
import app.trombito.rallycopilot.ui.mapa.ETIQUETA_QUE_CANTA
import app.trombito.rallycopilot.ui.mapa.ETIQUETA_VELOCIDAD
import app.trombito.rallycopilot.ui.mapa.EstadoVistaMapa
import app.trombito.rallycopilot.ui.mapa.MapaScreen
import app.trombito.rallycopilot.ui.mapa.MapaUiState
import app.trombito.rallycopilot.ui.navegacion.AccionesNavegacion
import app.trombito.rallycopilot.ui.navegacion.ETIQUETA_BUSCAR_GUIANDO
import app.trombito.rallycopilot.ui.navegacion.ETIQUETA_TERMINAR
import app.trombito.rallycopilot.ui.navegacion.NavegacionEnMapa
import app.trombito.rallycopilot.ui.navegacion.NavegacionUiState
import app.trombito.rallycopilot.ui.navegacion.SOLLER
import app.trombito.rallycopilot.ui.navegacion.rutaDePrueba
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
import org.robolectric.shadows.ShadowDialog

private const val ETIQUETA_MAPA_FALSO = "mapa-falso"
private const val ETIQUETA_PANEL = "panel"

/** Prueba el menú de modo del casco y el diálogo de voz del copiloto montados en [MapaScreen]. */
abstract class CopilotoEnMapaBase {
    @get:Rule val limpieza = LimpiezaCompose()

    protected val banco = BancoCompose()
    protected val modos = mutableListOf<ModoCopiloto>()
    protected val elegidas = mutableListOf<VozCopiloto>()
    protected val probadas = mutableListOf<VozCopiloto>()
    protected val descargadas = mutableListOf<VozCopiloto>()
    protected var pospuestas = 0

    private val datos = EstadoDatosMapa(instalados = DatosInstalados("2026.10.1", 1_000_000, conSatelite = false))
    protected var vozSharvard by mutableStateOf(EstadoVozDescarga())
    protected var copiloto by mutableStateOf(CopilotoUiState(cargado = true, voz = VozCopiloto.DAVEFX))

    private val acciones =
        AccionesCopiloto(
            onModo = { modos += it },
            onElegirVoz = { elegidas += it },
            onProbarVoz = { probadas += it },
            onDescargarVoz = { descargadas += it },
            onPosponerVoz = { pospuestas++ },
        )

    protected fun poner(guiando: Boolean = false) {
        val navegacion =
            if (guiando) {
                NavegacionUiState(
                    control =
                        EstadoNavegacion.Guiando(
                            Destino("Sóller", SOLLER),
                            PerfilRuta.MAS_RAPIDA,
                            rutaDePrueba(),
                            null,
                            false,
                        ),
                )
            } else {
                NavegacionUiState()
            }
        banco.poner {
            // El menú del casco es un popup (otra ventana que el banco no lee): las pruebas lo dibujan en línea.
            CompositionLocalProvider(LocalMenuModoEnLinea provides true) {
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
                        mapa = { _, m -> Box(m.testTag(ETIQUETA_MAPA_FALSO)) },
                        navegacion = NavegacionEnMapa(navegacion, AccionesNavegacion(onTerminar = {})),
                        copiloto = CopilotoEnMapa(copiloto, acciones, vozSharvard),
                    )
                }
            }
        }
    }

    /** Los tres botones redondos de la columna derecha, siempre a la vista. */
    protected fun botonesDeLaColumna(): List<String> =
        listOf(ETIQUETA_CAPAS_BOTON, ETIQUETA_MODO_BOTON, ETIQUETA_ORIENTACION)

    /** Los botones redondos caben sin tapar la píldora ni la hoja, y la ✕ y el micrófono están en la hoja. */
    protected fun comprobarQueCabenSinTaparLaVelocidad() {
        val raiz = banco.raiz().boundsInRoot
        val hoja = banco.conEtiqueta(ETIQUETA_PANEL).boundsInRoot
        val velocidad = banco.conEtiqueta(ETIQUETA_VELOCIDAD).boundsInRoot
        botonesDeLaColumna().forEach { etiqueta ->
            val boton = banco.conEtiqueta(etiqueta).boundsInRoot
            val dentro =
                boton.left >= raiz.left && boton.right <= raiz.right && boton.top >= raiz.top &&
                    boton.bottom <= raiz.bottom
            assertTrue("$etiqueta dentro de la pantalla: $boton vs $raiz", dentro)
            assertFalse("$etiqueta tapa la velocidad: $boton vs $velocidad", boton.overlaps(velocidad))
            assertFalse("$etiqueta tapa la hoja: $boton vs $hoja", boton.overlaps(hoja))
        }
        listOf(ETIQUETA_MICROFONO_BOTON, ETIQUETA_TERMINAR).forEach { etiqueta ->
            val boton = banco.conEtiqueta(etiqueta).boundsInRoot
            val dentro =
                boton.left >= hoja.left && boton.right <= hoja.right && boton.top >= hoja.top &&
                    boton.bottom <= hoja.bottom
            assertTrue("$etiqueta dentro de la hoja: $boton vs $hoja", dentro)
        }
        comprobarQueElDesplegableNoTapaNada(raiz, velocidad)
    }

    /**
     * Con la hoja subida sus botones están dentro de ella, caben en pantalla y no pisan la velocidad ni la columna de
     * la derecha (que se esconde cuando la hoja sube tanto que ya no cabe).
     */
    private fun comprobarQueElDesplegableNoTapaNada(
        raiz: Rect,
        velocidad: Rect,
    ) {
        banco.pulsar(banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA))
        val hoja = banco.conEtiqueta(ETIQUETA_PANEL).boundsInRoot
        val columna =
            if (banco.hay(ETIQUETA_COLUMNA_BOTONES)) banco.conEtiqueta(ETIQUETA_COLUMNA_BOTONES).boundsInRoot else null
        // Guiando, buscar es una acción más del desplegable (en libre es la barra «¿A dónde?»).
        val enElDesplegable = listOf(ETIQUETA_NOTAS_GRANDES_BOTON, ETIQUETA_BUSCAR_GUIANDO).filter { banco.hay(it) }
        assertTrue("las notas grandes están en el desplegable", ETIQUETA_NOTAS_GRANDES_BOTON in enElDesplegable)
        (listOf(ETIQUETA_MICROFONO_BOTON) + enElDesplegable).forEach { etiqueta ->
            val boton = banco.conEtiqueta(etiqueta).boundsInRoot
            val dentro =
                boton.left >= raiz.left && boton.right <= raiz.right && boton.top >= raiz.top &&
                    boton.bottom <= raiz.bottom
            assertTrue("$etiqueta (desplegable) dentro de la pantalla: $boton vs $raiz", dentro)
            assertTrue("$etiqueta (desplegable) dentro de la hoja: $boton vs $hoja", hoja.contains(boton.center))
            assertFalse("$etiqueta (desplegable) tapa la velocidad: $boton vs $velocidad", boton.overlaps(velocidad))
            columna?.let {
                assertFalse("$etiqueta (desplegable) tapa la columna: $boton vs $it", boton.overlaps(it))
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class CopilotoEnMapaVerticalTest : CopilotoEnMapaBase() {
    @Test
    fun `el panel muestra un boton con el modo actual, sin texto y con descripcion para TalkBack`() {
        poner()
        val boton = banco.conEtiqueta(ETIQUETA_MODO_BOTON)
        assertTrue(banco.textos(boton).isEmpty())
        assertEquals("Copiloto: Completo. Pulsa para elegir qué te dice", banco.descripcion(boton))
        assertTrue("Objetivo táctil de 48 dp", boton.size.width >= 48 * 3 && boton.size.height >= 48 * 3)
    }

    @Test
    fun `la descripcion del boton sigue al modo`() {
        copiloto = copiloto.copy(modo = ModoCopiloto.SILENCIO)
        poner()
        assertEquals(
            "Copiloto: Silencio. Pulsa para elegir qué te dice",
            banco.descripcion(banco.conEtiqueta(ETIQUETA_MODO_BOTON)),
        )
        copiloto = copiloto.copy(modo = ModoCopiloto.SOLO_NOTAS)
        banco.reposo()
        assertEquals(
            "Copiloto: Notas. Pulsa para elegir qué te dice",
            banco.descripcion(banco.conEtiqueta(ETIQUETA_MODO_BOTON)),
        )
    }

    @Test
    fun `el boton muestra siempre el icono del estado actual, tambien en silencio`() {
        val ejemplos =
            listOf(
                ModoCopiloto.SILENCIO,
                ModoCopiloto.SOLO_ALERTAS,
                ModoCopiloto.SOLO_NOTAS,
                ModoCopiloto.SOLO_RUTA,
                ModoCopiloto.ALERTAS_Y_RUTA,
                ModoCopiloto.COMPLETO,
            )
        ejemplos.forEach { modo ->
            copiloto = copiloto.copy(modo = modo)
            poner()
            val esperado = listOf(ETIQUETA_MODO_ICONO_PREFIJO + modo.clave())
            assertEquals("un solo icono con $modo", esperado, banco.etiquetas(ETIQUETA_MODO_ICONO_PREFIJO))
        }
    }

    @Test
    fun `tocar el boton abre un menu pequeno con las cinco opciones, icono y nombre, y no la hoja de ajustes`() {
        poner()
        assertFalse(banco.hay(ETIQUETA_MODO_MENU))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_MODO_BOTON))
        assertTrue(banco.hay(ETIQUETA_MODO_MENU))
        assertEquals(
            listOf("Silencio", "Alertas", "Notas", "Ruta", "Completo"),
            banco.textos(banco.conEtiqueta(ETIQUETA_MODO_MENU)),
        )
        val opciones = banco.etiquetas(ETIQUETA_MODO_PREFIJO)
        assertEquals(5, opciones.size)
        val nombres = opciones.map { banco.descripcion(banco.conEtiqueta(it)) }
        assertEquals(listOf("Silencio", "Alertas", "Notas", "Ruta", "Completo"), nombres)
        opciones.forEach {
            val nodo = banco.conEtiqueta(it)
            assertTrue("$it mide ${nodo.size}", nodo.size.height >= 48 * 3)
        }
        assertFalse("la hoja de ajustes rápidos ya no existe", banco.hay("mapa-rapidos-panel"))
        assertFalse("ni lo que cantaba, que está en la hoja de abajo", banco.hay(ETIQUETA_QUE_CANTA))
        assertTrue(banco.pulsablesSinNombre().isEmpty())
    }

    @Test
    fun `el menu marca los canales activos como interruptores con su estado`() {
        copiloto = copiloto.copy(modo = ModoCopiloto.SOLO_NOTAS)
        poner()
        banco.pulsar(banco.conEtiqueta(ETIQUETA_MODO_BOTON))
        val activo = banco.conEtiqueta(ETIQUETA_MODO_PREFIJO + "notas")
        assertEquals("Activado", activo.config.getOrNull(SemanticsProperties.StateDescription))
        assertEquals(ToggleableState.On, activo.config.getOrNull(SemanticsProperties.ToggleableState))
        assertEquals(Role.Switch, activo.config.getOrNull(SemanticsProperties.Role))
        val otro = banco.conEtiqueta(ETIQUETA_MODO_PREFIJO + "ruta")
        assertEquals("Desactivado", otro.config.getOrNull(SemanticsProperties.StateDescription))
        assertEquals(ToggleableState.Off, otro.config.getOrNull(SemanticsProperties.ToggleableState))
        val atajo = banco.conEtiqueta(ETIQUETA_MODO_PREFIJO + "silencio")
        assertNull(atajo.config.getOrNull(SemanticsProperties.StateDescription))
    }

    @Test
    fun `un interruptor aplica el canal y deja abierto el menu y un atajo lo cierra`() {
        poner()
        banco.pulsar(banco.conEtiqueta(ETIQUETA_MODO_BOTON))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_MODO_PREFIJO + "ruta"))
        assertEquals(listOf(ModoCopiloto.de(CanalVoz.ALERTAS, CanalVoz.NOTAS)), modos)
        assertTrue(banco.hay(ETIQUETA_MODO_MENU))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_MODO_PREFIJO + "silencio"))
        assertEquals(ModoCopiloto.SILENCIO, modos.last())
        assertFalse(banco.hay(ETIQUETA_MODO_MENU))
    }

    @Test
    fun `el silencio se elige desde el menu y no hay otro boton de silencio en la hoja`() {
        poner()
        banco.pulsar(banco.conEtiqueta(ETIQUETA_MODO_BOTON))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_MODO_PREFIJO + "silencio"))
        assertEquals(listOf(ModoCopiloto.SILENCIO), modos)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA))
        assertFalse(banco.hay("copiloto-silencio-boton"))
    }

    @Test
    fun `hay un solo boton para el modo y las notas grandes estan en el desplegable`() {
        poner()
        assertTrue(banco.hay(ETIQUETA_MODO_BOTON))
        assertFalse("las notas grandes ya no van a la derecha", banco.hay(ETIQUETA_NOTAS_GRANDES_BOTON))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA))
        assertTrue("las notas grandes están en el desplegable", banco.hay(ETIQUETA_NOTAS_GRANDES_BOTON))
    }

    @Test
    fun `volver a tocar el boton cierra el menu sin cambiar nada`() {
        poner()
        banco.pulsar(banco.conEtiqueta(ETIQUETA_MODO_BOTON))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_MODO_BOTON))
        assertFalse(banco.hay(ETIQUETA_MODO_MENU))
        assertTrue(modos.isEmpty())
    }

    @Test
    fun `el menu del casco y el panel de capas no estan abiertos a la vez`() {
        poner()
        banco.pulsar(banco.conEtiqueta(ETIQUETA_CAPAS_BOTON))
        assertTrue(banco.hay(ETIQUETA_CAPAS_PANEL))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_MODO_BOTON))
        assertTrue(banco.hay(ETIQUETA_MODO_MENU))
        assertFalse(banco.hay(ETIQUETA_CAPAS_PANEL))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_CAPAS_BOTON))
        assertTrue(banco.hay(ETIQUETA_CAPAS_PANEL))
        assertFalse(banco.hay(ETIQUETA_MODO_MENU))
    }

    @Test
    fun `en vertical todos los botones caben en el panel sin tapar la velocidad`() {
        poner(guiando = true)
        comprobarQueCabenSinTaparLaVelocidad()
    }

    @Test
    fun `con la voz elegida no sale el dialogo`() {
        poner()
        assertFalse(banco.hay(ETIQUETA_VOZ_DIALOGO))
    }

    @Test
    fun `mientras no se han leido los ajustes no sale el dialogo`() {
        copiloto = CopilotoUiState(cargado = false, voz = null)
        poner()
        assertFalse(banco.hay(ETIQUETA_VOZ_DIALOGO))
    }

    @Test
    fun `con la voz sin elegir sale el dialogo con las dos voces y sin nombres tecnicos`() {
        copiloto = copiloto.copy(voz = null)
        poner()
        assertTrue(banco.hay(ETIQUETA_VOZ_DIALOGO))
        val textos = banco.todosLosTextos()
        assertTrue("Elige la voz del copiloto" in textos)
        assertTrue("Dave" in textos)
        assertTrue("Sharvard" in textos)
        assertEquals(VozCopiloto.entries.size, banco.etiquetas(ETIQUETA_VOZ_OPCION_PREFIJO).size)
    }

    @Test
    fun `elegir guarda la voz marcada y por defecto es la primera`() {
        copiloto = copiloto.copy(voz = null)
        poner()
        banco.pulsar(banco.conEtiqueta(ETIQUETA_VOZ_ELEGIR))
        assertEquals(listOf(VozCopiloto.DAVEFX), elegidas)
    }

    @Test
    fun `se puede marcar la segunda voz y elegirla`() {
        copiloto = copiloto.copy(voz = null)
        poner()
        banco.pulsar(banco.conEtiqueta(ETIQUETA_VOZ_OPCION_PREFIJO + "sharvard"))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_VOZ_ELEGIR))
        assertEquals(listOf(VozCopiloto.SHARVARD), elegidas)
    }

    @Test
    fun `probar suena la voz sin elegirla`() {
        copiloto = copiloto.copy(voz = null)
        poner()
        val probar = banco.conEtiqueta(ETIQUETA_VOZ_PROBAR_PREFIJO + "sharvard")
        assertEquals("Probar Sharvard", banco.descripcion(probar))
        assertTrue(banco.textos(probar).isEmpty())
        banco.pulsar(probar)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_VOZ_PROBAR_PREFIJO + "davefx"))
        assertEquals(listOf(VozCopiloto.SHARVARD, VozCopiloto.DAVEFX), probadas)
        assertTrue(elegidas.isEmpty())
    }

    @Test
    fun `marcar sharvard sin tenerla lanza su descarga y enseña el tamano y el boton`() {
        copiloto = copiloto.copy(voz = null)
        vozSharvard = EstadoVozDescarga(instalada = false, bytes = 21_993_140)
        poner()
        assertFalse("Dave no se descarga", banco.hay(ETIQUETA_VOZ_ESTADO_PREFIJO + "davefx"))
        assertTrue(banco.hay(ETIQUETA_VOZ_DESCARGAR_PREFIJO + "sharvard"))
        assertTrue(descargadas.isEmpty())
        banco.pulsar(banco.conEtiqueta(ETIQUETA_VOZ_OPCION_PREFIJO + "sharvard"))
        assertEquals(listOf(VozCopiloto.SHARVARD), descargadas)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_VOZ_DESCARGAR_PREFIJO + "sharvard"))
        assertEquals(listOf(VozCopiloto.SHARVARD, VozCopiloto.SHARVARD), descargadas)
    }

    @Test
    fun `marcar sharvard mientras ya se descarga no pide otra descarga y se ve el progreso`() {
        copiloto = copiloto.copy(voz = null)
        vozSharvard = EstadoVozDescarga(instalada = false, progreso = ProgresoDescarga(25, 100, false))
        poner()
        banco.pulsar(banco.conEtiqueta(ETIQUETA_VOZ_OPCION_PREFIJO + "sharvard"))
        assertTrue(descargadas.isEmpty())
        assertTrue("Descargando… 25 %" in banco.todosLosTextos())
    }

    @Test
    fun `con sharvard instalada el dialogo dice que esta lista y su play suena`() {
        copiloto = copiloto.copy(voz = null)
        vozSharvard = EstadoVozDescarga(instalada = true)
        poner()
        assertTrue("Lista, funciona sin conexión" in banco.todosLosTextos())
        banco.pulsar(banco.conEtiqueta(ETIQUETA_VOZ_PROBAR_PREFIJO + "sharvard"))
        assertEquals(listOf(VozCopiloto.SHARVARD), probadas)
    }

    @Test
    fun `el play de sharvard sin descargar pide descargar primero y no suena con dave`() {
        copiloto = copiloto.copy(voz = null)
        vozSharvard = EstadoVozDescarga(instalada = false)
        poner()
        assertFalse(banco.hay(ETIQUETA_VOZ_PROBAR_PRIMERO))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_VOZ_PROBAR_PREFIJO + "sharvard"))
        assertTrue(probadas.isEmpty())
        assertTrue(banco.hay(ETIQUETA_VOZ_PROBAR_PRIMERO))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_VOZ_PROBAR_PREFIJO + "davefx"))
        assertEquals(listOf(VozCopiloto.DAVEFX), probadas)
    }

    @Suppress("DEPRECATION") // Dialog.onBackPressed es la forma de simular «atrás» en un diálogo de Robolectric
    @Test
    fun `atras pospone el dialogo y no elige nada`() {
        copiloto = copiloto.copy(voz = null)
        poner()
        ShadowDialog.getLatestDialog().onBackPressed()
        banco.reposo()
        assertEquals(1, pospuestas)
        assertTrue(elegidas.isEmpty())
    }

    @Test
    fun `una vez pospuesto el dialogo desaparece`() {
        copiloto = copiloto.copy(voz = null)
        poner()
        assertTrue(banco.hay(ETIQUETA_VOZ_DIALOGO))
        copiloto = copiloto.copy(vozPospuesta = true)
        banco.reposo()
        assertFalse(banco.hay(ETIQUETA_VOZ_DIALOGO))
    }

    @Test
    fun `el selector sigue ahi mientras el dialogo esta abierto`() {
        copiloto = copiloto.copy(voz = null)
        poner()
        assertTrue(banco.hay(ETIQUETA_MODO_BOTON))
        assertEquals(1, ShadowDialog.getShownDialogs().count { it.isShowing })
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
class CopilotoEnMapaHorizontalTest : CopilotoEnMapaBase() {
    @Test
    fun `en horizontal todos los botones caben en el panel lateral sin tapar la velocidad`() {
        poner(guiando = true)
        comprobarQueCabenSinTaparLaVelocidad()
    }

    @Test
    fun `en horizontal el casco abre su menu con las cinco opciones`() {
        poner()
        banco.pulsar(banco.conEtiqueta(ETIQUETA_MODO_BOTON))
        assertTrue(banco.hay(ETIQUETA_MODO_MENU))
        assertEquals(5, banco.etiquetas(ETIQUETA_MODO_PREFIJO).size)
    }
}
