package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.FalsoGestorRegiones
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.comun.regionCuadrada
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val BALEARES = regionCuadrada("es-ib", "Illes Balears", 39.0, 2.0, instalada = true)
private val CATALUNA = regionCuadrada("es-ct", "Cataluña", 41.0, 0.0, lado = 3.0)
private val ARAGON = regionCuadrada("es-ar", "Aragón", 40.0, -3.0, lado = 3.0)

/** Una ruta recta de oeste a este por la latitud 41,5 (Aragón y luego Cataluña) de [n] puntos. */
private fun rutaAragonCataluna(n: Int = 61): List<PuntoGeo> =
    (0 until n).map { PuntoGeo(41.5, -2.5 + 5.0 * it / (n - 1)) }

class RegionesEnRutaTest {
    @Test
    fun `las regiones Pronto no se ofrecen para descargar`() {
        val r = regionesSinDescargarEnRuta(rutaAragonCataluna(), listOf(CATALUNA, ARAGON.copy(disponible = false)))
        assertEquals(listOf("es-ct"), r.map { it.id })
    }

    @Test
    fun `las regiones de la ruta salen en orden de paso`() {
        val r = regionesSinDescargarEnRuta(rutaAragonCataluna(), listOf(CATALUNA, ARAGON, BALEARES))
        assertEquals(listOf("es-ar", "es-ct"), r.map { it.id })
    }

    @Test
    fun `las ya instaladas no cuentan`() {
        val r = regionesSinDescargarEnRuta(rutaAragonCataluna(), listOf(CATALUNA, ARAGON.copy(instalada = true)))
        assertEquals(listOf("es-ct"), r.map { it.id })
    }

    @Test
    fun `sin ruta o sin regiones no hay nada`() {
        assertTrue(regionesSinDescargarEnRuta(emptyList(), listOf(ARAGON)).isEmpty())
        assertTrue(regionesSinDescargarEnRuta(rutaAragonCataluna(), emptyList()).isEmpty())
    }

    @Test
    fun `una ruta larga se muestrea sin perder el final`() {
        val larga = (0 until 20_000).map { PuntoGeo(41.5, -2.9 + 0.0003 * it) }
        val ids = regionesSinDescargarEnRuta(larga, listOf(ARAGON, CATALUNA)).map { it.id }
        assertEquals(listOf("es-ar", "es-ct"), ids)
        val finEnCataluna = listOf(PuntoGeo(41.5, -2.5)) + List(3_999) { PuntoGeo(41.5, -2.4) } + PuntoGeo(41.5, 1.0)
        assertEquals(2, regionesSinDescargarEnRuta(finEnCataluna, listOf(ARAGON, CATALUNA)).size)
    }

    @Test
    fun `el aviso suma el progreso de las que bajan`() {
        val aviso = AvisoRegiones(listOf(ARAGON.copy(progreso = 0.2f), CATALUNA.copy(progreso = 0.6f)))
        assertTrue(aviso.descargando)
        assertEquals(40, aviso.porcentaje)
        assertEquals("Aragón, Cataluña", aviso.nombres)
        assertFalse(AvisoRegiones(listOf(ARAGON.copy(progreso = 0.2f), CATALUNA)).descargando)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AvisoRegionesViewModelTest {
    @Before
    fun preparar() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    @Test
    fun `avisa de las comunidades sin descargar de la ruta y se apaga al instalarlas`() =
        runTest {
            val gestor = FalsoGestorRegiones(listOf(ARAGON, CATALUNA, BALEARES))
            val vm = AvisoRegionesViewModel(gestor, Dispatchers.Unconfined)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.aviso.collect {} }
            assertNull(vm.aviso.value)

            vm.onRuta(rutaAragonCataluna())
            val aviso = vm.aviso.first { it != null }
            assertEquals(listOf("es-ar", "es-ct"), aviso?.sinDescargar?.map { it.id })

            val instaladas = listOf(ARAGON.copy(instalada = true), CATALUNA.copy(instalada = true))
            gestor.estadoMutable.value = gestor.estadoMutable.value.copy(regiones = instaladas)
            assertNull(vm.aviso.first { it == null })
        }

    @Test
    fun `descargar pide solo las que aun no bajan`() =
        runTest {
            val gestor = FalsoGestorRegiones(listOf(ARAGON.copy(progreso = 0.5f), CATALUNA))
            val vm = AvisoRegionesViewModel(gestor, Dispatchers.Unconfined)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.aviso.collect {} }
            vm.onRuta(rutaAragonCataluna())
            vm.aviso.first { it != null }
            vm.onDescargar()
            assertEquals(listOf("es-ct"), gestor.descargadas)
        }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class AvisoRegionBannerTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private fun poner(
        aviso: AvisoRegiones,
        onDescargar: () -> Unit = {},
    ) = banco.poner { RallyCopilotTheme { AvisoRegion(aviso, onDescargar) } }

    @Test
    fun `dice por que comunidades pasa la ruta y ofrece Descargar`() {
        var descargas = 0
        poner(AvisoRegiones(listOf(ARAGON, CATALUNA))) { descargas++ }
        val textos = banco.textos(banco.conEtiqueta(ETIQUETA_AVISO_REGION))
        assertTrue("La ruta pasa por Aragón, Cataluña, sin mapas descargados." in textos)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_AVISO_REGION_DESCARGAR))
        assertEquals(1, descargas)
    }

    @Test
    fun `con todas descargando ensena el progreso y no el boton`() {
        poner(AvisoRegiones(listOf(ARAGON.copy(progreso = 0.25f), CATALUNA.copy(progreso = 0.75f))))
        val textos = banco.textos(banco.conEtiqueta(ETIQUETA_AVISO_REGION))
        assertTrue("Descargando Aragón, Cataluña: 50 %" in textos)
        assertFalse(banco.hay(ETIQUETA_AVISO_REGION_DESCARGAR))
    }

    @Test
    fun `se puede cerrar con la x`() {
        poner(AvisoRegiones(listOf(ARAGON)))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_AVISO_REGION_CERRAR))
        assertFalse(banco.hay(ETIQUETA_AVISO_REGION))
    }

    @Test
    fun `los botones del aviso tienen nombre para TalkBack`() {
        poner(AvisoRegiones(listOf(ARAGON)))
        assertEquals(0, banco.pulsablesSinNombre().size)
    }
}
