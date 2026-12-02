package app.trombito.rallycopilot.ui.comunidad

import app.trombito.rallycopilot.domain.comunidad.EstadoComunidad
import app.trombito.rallycopilot.domain.comunidad.EstadoSesion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SesionViewModelTest {
    private val grupo = EjemploComunidad.grupo()
    private val sesion = FalsoSesionVivo()
    private val repositorio = FalsoRepositorioComunidad(EstadoComunidad(true, EjemploComunidad.yo), listOf(grupo))

    @Before
    fun preparar() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private fun TestScope.vm(): SesionViewModel {
        val vm = SesionViewModel(sesion, repositorio)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.global.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.activa.collect {} }
        return vm
    }

    @Test
    fun `sin salida ni convocatoria no hay nada que ensenar`() =
        runTest {
            val vm = vm()
            assertEquals(SesionGlobalUi(), vm.global.value)
            assertNull(vm.activa.value)
        }

    @Test
    fun `una convocatoria de mi grupo se ofrece con el nombre del grupo`() =
        runTest {
            val vm = vm()
            val convocatoria = EjemploSesion.convocatoria(conRuta = true)
            sesion.convocatoriasMutable.value = listOf(convocatoria)
            assertEquals(ConvocatoriaUi(convocatoria, "Amigos"), vm.global.value.convocatoria)
        }

    @Test
    fun `una convocatoria de un grupo que no conozco no se ofrece`() =
        runTest {
            val vm = vm()
            sesion.convocatoriasMutable.value = listOf(EjemploSesion.convocatoria(grupoId = "ffffffffffffffff"))
            assertNull(vm.global.value.convocatoria)
        }

    @Test
    fun `con una salida en marcha no se ofrece otra y se ve con quien se comparte`() =
        runTest {
            val vm = vm()
            sesion.convocatoriasMutable.value = listOf(EjemploSesion.convocatoria())
            assertNotNull(vm.global.value.convocatoria)
            val activa = EjemploSesion.activa()
            sesion.estadoMutable.value = activa
            assertNull(vm.global.value.convocatoria)
            assertEquals("Amigos", vm.global.value.grupoNombre)
            assertEquals(activa, vm.activa.value)
            sesion.estadoMutable.value = EstadoSesion.Inactiva
            assertNull(vm.global.value.grupoNombre)
            assertNull(vm.activa.value)
        }

    @Test
    fun `unirse llama a la sesion con la convocatoria ofrecida`() =
        runTest {
            val vm = vm()
            val convocatoria = EjemploSesion.convocatoria()
            sesion.convocatoriasMutable.value = listOf(convocatoria)
            vm.onUnirse()
            assertEquals(listOf(convocatoria), sesion.unidas)
            assertFalse(vm.global.value.uniendo)
            assertFalse(vm.global.value.fallo)
        }

    @Test
    fun `si unirse falla lo dice y la convocatoria sigue ofrecida`() =
        runTest {
            val vm = vm()
            sesion.convocatoriasMutable.value = listOf(EjemploSesion.convocatoria())
            sesion.fallarConRed()
            vm.onUnirse()
            assertTrue(vm.global.value.fallo)
            assertFalse(vm.global.value.uniendo)
            assertNotNull(vm.global.value.convocatoria)
            vm.onFalloVisto()
            assertFalse(vm.global.value.fallo)
        }

    @Test
    fun `ahora no descarta esa convocatoria pero no la siguiente`() =
        runTest {
            val vm = vm()
            val primera = EjemploSesion.convocatoria(sesionId = "uno")
            val segunda = EjemploSesion.convocatoria(sesionId = "dos")
            sesion.convocatoriasMutable.value = listOf(primera)
            vm.onAhoraNo()
            assertNull(vm.global.value.convocatoria)
            assertTrue(sesion.unidas.isEmpty())
            sesion.convocatoriasMutable.value = listOf(primera, segunda)
            assertEquals(
                segunda,
                vm.global.value.convocatoria
                    ?.convocatoria,
            )
        }

    @Test
    fun `unirse sin convocatoria no hace nada`() =
        runTest {
            val vm = vm()
            vm.onUnirse()
            vm.onAhoraNo()
            assertTrue(sesion.unidas.isEmpty())
        }

    @Test
    fun `terminar y reordenar se delegan en la sesion`() =
        runTest {
            val vm = vm()
            vm.onReordenar(listOf("b", "a"))
            vm.onTerminar()
            assertEquals(listOf(listOf("b", "a")), sesion.reordenadas)
            assertEquals(1, sesion.terminadas)
            assertFalse(vm.global.value.fallo)
        }

    @Test
    fun `si terminar o reordenar fallan se avisa`() =
        runTest {
            val vm = vm()
            sesion.fallarConRed()
            vm.onReordenar(listOf("a"))
            assertTrue(vm.global.value.fallo)
            vm.onFalloVisto()
            vm.onTerminar()
            assertTrue(vm.global.value.fallo)
        }
}
