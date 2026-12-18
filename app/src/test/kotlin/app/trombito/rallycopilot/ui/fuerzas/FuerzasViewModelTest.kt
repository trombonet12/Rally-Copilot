package app.trombito.rallycopilot.ui.fuerzas

import androidx.lifecycle.SavedStateHandle
import app.trombito.rallycopilot.domain.fuerzas.FuerzaG
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class FuerzasViewModelTest {
    @Before
    fun preparar() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    @Test
    fun `la fuerza de ahora llega tal cual del contrato`() {
        val fuerzas = FuerzasEnVivoFalso()
        val vm = FuerzasViewModel(fuerzas)
        assertNull(vm.actual.value)
        val g = FuerzaG(-0.4f, 0.1f, 5L)
        fuerzas.flujo.value = g
        assertEquals(g, vm.actual.value)
    }

    @Test
    fun `el estilo total sigue al repositorio y empieza sin datos`() =
        runTest {
            val repositorio = RepositorioEstiloFalso()
            val vm = EstiloTotalViewModel(repositorio)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.estilo.collect {} }
            assertNull(vm.estilo.value)
            repositorio.totalFlujo.value = estiloDePrueba()
            assertEquals(estiloDePrueba(), vm.estilo.value)
        }

    @Test
    fun `el estilo del viaje pide el recorrido de la ruta`() =
        runTest {
            val repositorio = RepositorioEstiloFalso(porViaje = mapOf(42L to estiloDePrueba(suavidad = 40)))
            val vm = EstiloViajeViewModel(SavedStateHandle(mapOf("recorridoId" to 42L)), repositorio)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.estilo.collect {} }
            assertEquals(listOf(42L), repositorio.pedidos)
            assertEquals(40, vm.estilo.value?.suavidad)
        }
}
