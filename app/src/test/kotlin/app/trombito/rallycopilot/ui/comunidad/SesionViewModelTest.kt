package app.trombito.rallycopilot.ui.comunidad

import app.trombito.rallycopilot.domain.comunidad.EstadoComunidad
import app.trombito.rallycopilot.domain.comunidad.EstadoSesion
import app.trombito.rallycopilot.domain.comunidad.SesionVivo
import app.trombito.rallycopilot.domain.navegacion.Destino
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.Polyline6
import app.trombito.rallycopilot.ui.navegacion.FalsoControlNavegacion
import app.trombito.rallycopilot.ui.navegacion.rutaDePrueba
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

/** La sesión de prueba que además anota a quién se cede el liderazgo. */
private class SesionQueCede(
    val base: FalsoSesionVivo,
) : SesionVivo by base {
    val cedidas = mutableListOf<String>()

    override suspend fun ceder(autor: String) {
        base.fallo?.let { throw it }
        cedidas += autor
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SesionViewModelTest {
    private val grupo = EjemploComunidad.grupo()
    private val sesion = FalsoSesionVivo()
    private val repositorio = FalsoRepositorioComunidad(EstadoComunidad(true, EjemploComunidad.yo), listOf(grupo))
    private val navegacion = FalsoControlNavegacion()
    private var ultimoGuardado: String? = null
    private val almacen = AlmacenUltimoGrupo({ ultimoGuardado }, { ultimoGuardado = it })

    @Before
    fun preparar() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private fun TestScope.vm(): SesionViewModel {
        val vm = SesionViewModel(sesion, repositorio, navegacion, almacen)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.global.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.activa.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.salirJuntos.collect {} }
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

    @Test
    fun `salir juntos ofrece los grupos y el primero hasta que se sale con otro`() =
        runTest {
            val vm = vm()
            assertTrue(vm.salirJuntos.value.visible)
            assertEquals(listOf(GrupoElegible(grupo.id, "Amigos")), vm.salirJuntos.value.grupos)
            assertEquals(
                grupo.id,
                vm.salirJuntos.value.ultimo
                    ?.id,
            )
            assertFalse(vm.salirJuntos.value.conRutaGuiada)
        }

    @Test
    fun `sin grupos o con una salida en marcha no hay boton de salir juntos`() =
        runTest {
            val vm = vm()
            sesion.estadoMutable.value = EjemploSesion.activa()
            assertFalse(vm.salirJuntos.value.visible)
            sesion.estadoMutable.value = EstadoSesion.Inactiva
            assertTrue(vm.salirJuntos.value.visible)
        }

    @Test
    fun `salir juntos en libre convoca sin ruta y recuerda el grupo`() =
        runTest {
            val vm = vm()
            vm.onSalirJuntos(grupo.id)
            assertEquals(listOf(grupo.id to null), sesion.convocadas)
            assertEquals(grupo.id, vm.salirJuntos.value.ultimoId)
            assertFalse(vm.salirJuntos.value.ocupado)
            assertFalse(vm.salirJuntos.value.fallo)
        }

    @Test
    fun `salir juntos guiando comparte la ruta y el boton lo sabe`() =
        runTest {
            val vm = vm()
            val ruta = rutaDePrueba()
            navegacion.empezar(Destino("Soller", PuntoGeo(39.77, 2.71)), PerfilRuta.MAS_RAPIDA, ruta)
            assertTrue(vm.salirJuntos.value.conRutaGuiada)
            vm.onSalirJuntos(grupo.id)
            assertEquals(listOf(grupo.id to Polyline6.codificar(ruta.puntos)), sesion.convocadas)
        }

    @Test
    fun `el ultimo grupo se guarda al salir y se recuerda en el siguiente arranque`() =
        runTest {
            vm().onSalirJuntos(grupo.id)
            assertEquals(grupo.id, ultimoGuardado)
            assertEquals(grupo.id, vm().salirJuntos.value.ultimoId)
        }

    @Test
    fun `si salir juntos falla lo dice y no recuerda el grupo`() =
        runTest {
            val vm = vm()
            sesion.fallarConRed()
            vm.onSalirJuntos(grupo.id)
            assertTrue(vm.salirJuntos.value.fallo)
            assertNull(vm.salirJuntos.value.ultimoId)
            assertNull(ultimoGuardado)
            assertFalse(vm.salirJuntos.value.ocupado)
            vm.onFalloVisto()
            assertFalse(vm.salirJuntos.value.fallo)
        }

    @Test
    fun `con una salida en marcha salir juntos no convoca otra`() =
        runTest {
            val vm = vm()
            sesion.estadoMutable.value = EjemploSesion.activa()
            vm.onSalirJuntos(grupo.id)
            assertTrue(sesion.convocadas.isEmpty())
        }

    @Test
    fun `ceder el liderazgo se delega en la sesion con el coche elegido y falla con aviso`() =
        runTest {
            val cede = SesionQueCede(sesion)
            val vm = SesionViewModel(cede, repositorio, navegacion, almacen)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.global.collect {} }
            vm.onCeder("autor-ana")
            assertEquals(listOf("autor-ana"), cede.cedidas)
            assertFalse(vm.global.value.fallo)
            sesion.fallarConRed()
            vm.onCeder("autor-luis")
            assertTrue(vm.global.value.fallo)
            assertEquals(listOf("autor-ana"), cede.cedidas)
        }
}
