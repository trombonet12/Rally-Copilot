package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import app.trombito.rallycopilot.domain.datos.DatosInstalados
import app.trombito.rallycopilot.domain.datos.EstadoDatosMapa
import app.trombito.rallycopilot.domain.datos.EstilosMapa
import app.trombito.rallycopilot.domain.fuerzas.FuerzaG
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.fuerzas.ETIQUETA_MEDIDOR_G
import app.trombito.rallycopilot.ui.fuerzas.ETIQUETA_MEDIDOR_G_AMPLIADO
import app.trombito.rallycopilot.ui.fuerzas.LocalFuerzaG
import app.trombito.rallycopilot.ui.navegacion.AccionesNavegacion
import app.trombito.rallycopilot.ui.navegacion.ETIQUETA_BUSCADOR
import app.trombito.rallycopilot.ui.navegacion.ETIQUETA_SALIR_MAPA
import app.trombito.rallycopilot.ui.navegacion.NavegacionEnMapa
import app.trombito.rallycopilot.ui.navegacion.NavegacionUiState
import app.trombito.rallycopilot.ui.navegacion.panelGuiadoMapa
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * La bandera verde de salida (el mapa en reposo no empieza a conducir solo) y el medidor G ampliado sobre la hoja,
 * a 392 dp y 440 dpi (el móvil de Joan), en tema oscuro y claro.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class BanderaYMedidorAmpliadoTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val datos = EstadoDatosMapa(instalados = DatosInstalados("2026.10.1", 1_000_000, conSatelite = true))
    private val mapa = MapaUiState(cargando = false, datos = datos, estilos = EstilosMapa("{\"v\":1}", null))
    private val fuerza = FuerzaG(longitudinalG = -0.5f, lateralG = 0.2f, instanteMs = 0L)
    private var salidas = 0
    private var permisosPedidos = 0
    private var ajustesAbiertos = 0

    private fun poner(
        control: EstadoNavegacion,
        conBandera: Boolean,
        oscuro: Boolean = true,
        conFuerza: Boolean = true,
        permiso: EstadoPermisoUbicacion = EstadoPermisoUbicacion.CONCEDIDO,
    ) = banco.poner {
        RallyCopilotTheme(darkTheme = oscuro) {
            CompositionLocalProvider(
                LocalFuerzaG provides remember { mutableStateOf(if (conFuerza) fuerza else null) },
            ) {
                MapaScreen(
                    estado = mapa,
                    vista = EstadoVistaMapa(permiso = permiso),
                    acciones =
                        AccionesMapa(
                            onPedirPermiso = { permisosPedidos++ },
                            onAbrirAjustes = { ajustesAbiertos++ },
                        ),
                    mapa = { _, modificador -> Box(modificador.fillMaxSize().testTag("mapa-falso")) },
                    navegacion =
                        NavegacionEnMapa(
                            NavegacionUiState(control = control),
                            AccionesNavegacion(onEmpezarLibre = if (conBandera) ({ salidas++ }) else null),
                            panelGuiado = panelGuiadoMapa(),
                        ),
                )
            }
        }
    }

    private fun caja(etiqueta: String): Rect = banco.conEtiqueta(etiqueta).boundsInRoot

    @Test
    fun `en reposo solo hay la barra y la bandera, sin hoja ni boton de modo`() {
        listOf(true, false).forEach { oscuro ->
            poner(EstadoNavegacion.Inactiva, conBandera = true, oscuro = oscuro)
            assertTrue("oscuro=$oscuro: falta la bandera", banco.hay(ETIQUETA_BANDERA_VERDE))
            assertTrue("oscuro=$oscuro: falta la barra", banco.hay(ETIQUETA_BUSCADOR))
            assertFalse("oscuro=$oscuro: no debe haber hoja", banco.hay(ETIQUETA_HOJA))
            val bandera = caja(ETIQUETA_BANDERA_VERDE)
            assertTrue("oscuro=$oscuro: bandera menor de 48 dp", bandera.width >= 48f && bandera.height >= 48f)
        }
    }

    @Test
    fun `en reposo no hay boton de salir y el gesto atras no lo captura la pantalla`() {
        poner(EstadoNavegacion.Inactiva, conBandera = true)
        assertFalse("no hay boton de salir", banco.hay(ETIQUETA_SALIR_MAPA))
        assertFalse("el atras sigue a la navegacion", banco.hayAtrasCapturado())
    }

    @Test
    fun `tocar la bandera avisa para empezar a conducir libre`() {
        poner(EstadoNavegacion.Inactiva, conBandera = true)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_BANDERA_VERDE))
        assertEquals(1, salidas)
    }

    @Test
    fun `sin permiso de ubicacion la bandera pide el permiso en vez de callar`() {
        poner(EstadoNavegacion.Inactiva, conBandera = true, permiso = EstadoPermisoUbicacion.EXPLICAR)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_BANDERA_VERDE))
        assertEquals(0, salidas)
        assertEquals(1, permisosPedidos)
    }

    @Test
    fun `con el permiso bloqueado la bandera lleva a los ajustes`() {
        poner(EstadoNavegacion.Inactiva, conBandera = true, permiso = EstadoPermisoUbicacion.DENEGADO_PERMANENTE)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_BANDERA_VERDE))
        assertEquals(0, salidas)
        assertEquals(1, ajustesAbiertos)
    }

    @Test
    fun `sin callback de salida el mapa en reposo conserva la hoja y no hay bandera`() {
        poner(EstadoNavegacion.Inactiva, conBandera = false)
        assertFalse(banco.hay(ETIQUETA_BANDERA_VERDE))
        assertTrue(banco.hay(ETIQUETA_HOJA))
    }

    @Test
    fun `en libre no hay bandera aunque haya callback`() {
        poner(EstadoNavegacion.Libre(0L, 0.0), conBandera = true)
        assertFalse(banco.hay(ETIQUETA_BANDERA_VERDE))
        assertTrue(banco.hay(ETIQUETA_HOJA))
    }

    @Test
    fun `tocar el medidor lo agranda sobre la hoja sin salirse de la pantalla y otro toque lo devuelve`() {
        listOf(true, false).forEach { oscuro ->
            poner(EstadoNavegacion.Libre(0L, 0.0), conBandera = false, oscuro = oscuro)
            assertFalse(banco.hay(ETIQUETA_MEDIDOR_G_AMPLIADO))
            banco.pulsar(banco.conEtiqueta(ETIQUETA_MEDIDOR_G))
            banco.esperar(600)
            assertTrue("oscuro=$oscuro: no se amplió", banco.hay(ETIQUETA_MEDIDOR_G_AMPLIADO))
            val grande = caja(ETIQUETA_MEDIDOR_G_AMPLIADO)
            val hoja = caja(ETIQUETA_HOJA)
            val raiz = banco.raiz().boundsInRoot
            assertTrue("oscuro=$oscuro: $grande pisa la hoja $hoja", grande.bottom <= hoja.top + 1f)
            assertTrue("oscuro=$oscuro: $grande fuera de $raiz", grande.left >= raiz.left && grande.right <= raiz.right)
            assertTrue("oscuro=$oscuro: demasiado alto", grande.top >= raiz.top + raiz.height * 0.3f)
            banco.pulsar(banco.conEtiqueta(ETIQUETA_MEDIDOR_G_AMPLIADO))
            banco.esperar(600)
            assertFalse("oscuro=$oscuro: no se redujo", banco.hay(ETIQUETA_MEDIDOR_G_AMPLIADO))
        }
    }

    @Test
    fun `sin fuerza no hay medidor que ampliar`() {
        poner(EstadoNavegacion.Libre(0L, 0.0), conBandera = false, conFuerza = false)
        assertFalse(banco.hay(ETIQUETA_MEDIDOR_G))
        assertFalse(banco.hay(ETIQUETA_MEDIDOR_G_AMPLIADO))
    }
}
