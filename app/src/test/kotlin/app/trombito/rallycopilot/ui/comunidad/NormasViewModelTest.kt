package app.trombito.rallycopilot.ui.comunidad

import app.trombito.rallycopilot.motor.comunidad.PaletaMiembros
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class NormasViewModelTest {
    private val repositorio = FalsoRepositorioComunidad()

    @Before
    fun preparar() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private fun vm() = NormasViewModel(repositorio)

    @Test
    fun `empieza en las normas y aceptarlas pasa a la identidad sin tocar el repositorio`() {
        val vm = vm()
        assertEquals(PasoNormas.NORMAS, vm.uiState.value.paso)
        vm.onAceptarNormas()
        assertEquals(PasoNormas.IDENTIDAD, vm.uiState.value.paso)
        assertTrue(repositorio.aceptadas.isEmpty())
    }

    @Test
    fun `el seudonimo se corta a 20 y sin texto no se puede empezar`() {
        val vm = vm()
        vm.onAceptarNormas()
        assertFalse(vm.uiState.value.puedeEmpezar)
        vm.onSeudonimo("   ")
        assertFalse(vm.uiState.value.puedeEmpezar)
        vm.onSeudonimo("Un seudonimo larguisimo de verdad")
        assertEquals(20, vm.uiState.value.seudonimo.length)
        assertTrue(vm.uiState.value.puedeEmpezar)
    }

    @Test
    fun `solo se admiten colores de la paleta`() {
        val vm = vm()
        vm.onColor(0xFF123456.toInt())
        assertEquals(PaletaMiembros.colores.first(), vm.uiState.value.color)
        vm.onColor(PaletaMiembros.colores[5])
        assertEquals(PaletaMiembros.colores[5], vm.uiState.value.color)
    }

    @Test
    fun `atras vuelve de la identidad a las normas y desde las normas deja salir`() {
        val vm = vm()
        vm.onAceptarNormas()
        assertTrue(vm.onAtras())
        assertEquals(PasoNormas.NORMAS, vm.uiState.value.paso)
        assertFalse(vm.onAtras())
    }

    @Test
    fun `empezar acepta las normas con el seudonimo saneado y el color y avisa una vez`() =
        runTest {
            val vm = vm()
            vm.onAceptarNormas()
            vm.onSeudonimo("  Joan   López ")
            vm.onColor(PaletaMiembros.colores[3])
            vm.onEmpezar()
            assertEquals(listOf("Joan López" to PaletaMiembros.colores[3]), repositorio.aceptadas)
            vm.listo.first()
            assertFalse(vm.uiState.value.guardando)
            assertFalse(vm.uiState.value.fallo)
        }

    @Test
    fun `si el repositorio falla se queda en la identidad con el aviso de fallo`() {
        repositorio.fallarConDisco()
        val vm = vm()
        vm.onAceptarNormas()
        vm.onSeudonimo("Joan")
        vm.onEmpezar()
        assertTrue(vm.uiState.value.fallo)
        assertFalse(vm.uiState.value.guardando)
        assertEquals(PasoNormas.IDENTIDAD, vm.uiState.value.paso)
    }
}
