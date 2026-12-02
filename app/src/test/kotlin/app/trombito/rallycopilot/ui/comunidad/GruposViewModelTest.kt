package app.trombito.rallycopilot.ui.comunidad

import app.trombito.rallycopilot.domain.comunidad.EstadoComunidad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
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
class GruposViewModelTest {
    private val aceptadas = EstadoComunidad(normasAceptadas = true, yo = EjemploComunidad.yo)

    @Before
    fun preparar() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    /** Con un colector activo, que es lo que hace la pantalla (el estado se comparte mientras alguien lo mira). */
    private fun TestScope.vm(repositorio: FalsoRepositorioComunidad): GruposViewModel {
        val vm = GruposViewModel(repositorio)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    @Test
    fun `sin normas aceptadas la lista invita a leerlas`() =
        runTest {
            val vm = vm(FalsoRepositorioComunidad())
            assertFalse(vm.uiState.value.cargando)
            assertFalse(vm.uiState.value.normasAceptadas)
        }

    @Test
    fun `con normas enseña mi identidad y mis grupos`() =
        runTest {
            val grupo = EjemploComunidad.grupo()
            val vm = vm(FalsoRepositorioComunidad(aceptadas, listOf(grupo)))
            val estado = vm.uiState.value
            assertTrue(estado.normasAceptadas)
            assertEquals(EjemploComunidad.yo, estado.yo)
            assertEquals(listOf(grupo), estado.grupos)
        }

    @Test
    fun `crear un grupo lo crea con el nombre recortado, cierra el dialogo y avisa con su id`() =
        runTest {
            val repositorio = FalsoRepositorioComunidad(aceptadas)
            val vm = vm(repositorio)
            vm.onAbrirCrear()
            assertEquals(DialogoGrupos.CREAR, vm.uiState.value.dialogo)
            vm.onCrear("  Los de Sóller ")
            assertEquals(listOf("Los de Sóller"), repositorio.creados)
            assertEquals(repositorio.gruposMutable.value.single().id, vm.creado.first())
            assertEquals(DialogoGrupos.NINGUNO, vm.uiState.value.dialogo)
        }

    @Test
    fun `un nombre vacio no crea nada`() =
        runTest {
            val repositorio = FalsoRepositorioComunidad(aceptadas)
            val vm = vm(repositorio)
            vm.onCrear("   ")
            assertTrue(repositorio.creados.isEmpty())
        }

    @Test
    fun `si crear falla el dialogo sigue abierto con el aviso y se cierra al cancelar`() =
        runTest {
            val repositorio = FalsoRepositorioComunidad(aceptadas)
            repositorio.fallarConDisco()
            val vm = vm(repositorio)
            vm.onAbrirCrear()
            vm.onCrear("Amigos")
            assertTrue(vm.uiState.value.falloAlCrear)
            assertEquals(DialogoGrupos.CREAR, vm.uiState.value.dialogo)
            assertFalse(vm.uiState.value.creando)
            vm.onCerrarDialogo()
            assertFalse(vm.uiState.value.falloAlCrear)
            assertEquals(DialogoGrupos.NINGUNO, vm.uiState.value.dialogo)
        }

    @Test
    fun `abrir unirse abre su dialogo`() =
        runTest {
            val vm = vm(FalsoRepositorioComunidad(aceptadas))
            vm.onAbrirUnirse()
            assertEquals(DialogoGrupos.UNIRSE, vm.uiState.value.dialogo)
        }
}
