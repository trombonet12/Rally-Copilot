package app.trombito.rallycopilot.ui.comunidad

import androidx.lifecycle.SavedStateHandle
import app.trombito.rallycopilot.domain.comunidad.EstadoComunidad
import app.trombito.rallycopilot.domain.comunidad.EstadoSincroWifi
import app.trombito.rallycopilot.domain.comunidad.ResumenGrupo
import app.trombito.rallycopilot.domain.navegacion.Destino
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.Polyline6
import app.trombito.rallycopilot.ui.navegacion.FalsoControlNavegacion
import app.trombito.rallycopilot.ui.navegacion.rutaDePrueba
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class GrupoViewModelTest {
    private val grupo = EjemploComunidad.grupo()
    private val resumen = ResumenGrupo(grupo, lideres = emptyList(), ultimos = emptyList())

    @Before
    fun preparar() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private val sincro = FalsoSincroWifi()
    private val sesion = FalsoSesionVivo()
    private val navegacion = FalsoControlNavegacion()

    private fun TestScope.vm(repositorio: FalsoRepositorioComunidad): GrupoViewModel {
        val vm =
            GrupoViewModel(
                SavedStateHandle(mapOf("grupoId" to grupo.id)),
                repositorio,
                sincro,
                sesion,
                navegacion,
                Dispatchers.Unconfined,
            )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    private fun repositorio(conGrupo: Boolean = true) =
        FalsoRepositorioComunidad(EstadoComunidad(true, EjemploComunidad.yo), listOf(grupo)).also {
            if (conGrupo) it.resumenes.value = mapOf(grupo.id to resumen)
        }

    @Test
    fun `enseña el resumen del grupo y quien soy`() =
        runTest {
            val vm = vm(repositorio())
            val estado = vm.uiState.value
            assertFalse(estado.cargando)
            assertEquals(resumen, estado.resumen)
            assertEquals(EjemploComunidad.yo.autor, estado.yoAutor)
            assertFalse(estado.noExiste)
        }

    @Test
    fun `un grupo que ya no esta sale como no existente`() =
        runTest {
            val vm = vm(repositorio(conGrupo = false))
            assertTrue(vm.uiState.value.noExiste)
        }

    @Test
    fun `compartir el archivo pide el paquete y entrega su contenido con un nombre limpio`() =
        runTest {
            val repo = repositorio()
            repo.paquete = "{paquete}"
            val vm = vm(repo)
            vm.onCompartirArchivo()
            val evento = vm.eventos.first()
            assertEquals(EventoGrupo.ArchivoListo("amigos.rcgrupo", "{paquete}"), evento)
            assertFalse(vm.uiState.value.ocupado)
        }

    @Test
    fun `si exportar falla avisa y no entrega archivo`() =
        runTest {
            val repo = repositorio()
            repo.fallarConDisco()
            val vm = vm(repo)
            vm.onCompartirArchivo()
            assertEquals(AvisoGrupo.FalloExportar, vm.uiState.value.aviso)
        }

    @Test
    fun `importar deja el resultado en el aviso hasta que se ve`() =
        runTest {
            val repo = repositorio()
            val vm = vm(repo)
            vm.onImportar("{archivo}")
            assertEquals(listOf("{archivo}"), repo.importados)
            assertEquals(AvisoGrupo.Importado(nuevos = 3, rechazados = 1), vm.uiState.value.aviso)
            vm.onAvisoVisto()
            assertNull(vm.uiState.value.aviso)
        }

    @Test
    fun `un archivo ilegible o un importar fallido avisan de su fallo`() =
        runTest {
            val repo = repositorio()
            val vm = vm(repo)
            vm.onFalloLeer()
            assertEquals(AvisoGrupo.FalloLeer, vm.uiState.value.aviso)
            repo.fallarConDisco()
            vm.onImportar("{archivo}")
            assertEquals(AvisoGrupo.FalloImportar, vm.uiState.value.aviso)
        }

    @Test
    fun `salir del grupo lo abandona y avisa para cerrar la pantalla`() =
        runTest {
            val repo = repositorio()
            val vm = vm(repo)
            vm.onSalir()
            assertEquals(listOf(grupo.id), repo.salidos)
            assertEquals(EventoGrupo.Salido, vm.eventos.first())
            assertTrue(vm.uiState.value.noExiste)
        }

    @Test
    fun `si salir falla se queda y avisa`() =
        runTest {
            val repo = repositorio()
            repo.fallarConDisco()
            val vm = vm(repo)
            vm.onSalir()
            assertEquals(AvisoGrupo.FalloSalir, vm.uiState.value.aviso)
            assertNotNull(vm.uiState.value.resumen)
        }

    @Test
    fun `el wifi local empieza apagado, se enciende y se apaga con el boton`() =
        runTest {
            val vm = vm(repositorio())
            assertFalse(vm.uiState.value.wifiActivo)
            assertEquals(0, sincro.activaciones)

            vm.onAlternarWifi()
            assertTrue(vm.uiState.value.wifiActivo)
            assertEquals(EstadoSincroWifi.Buscando, vm.uiState.value.wifi)

            sincro.poner(EstadoSincroWifi.Sincronizado(pares = 2, nuevos = 5))
            assertEquals(EstadoSincroWifi.Sincronizado(2, 5), vm.uiState.value.wifi)
            assertTrue(vm.uiState.value.wifiActivo)

            vm.onAlternarWifi()
            assertFalse(vm.uiState.value.wifiActivo)
            assertEquals(1, sincro.activaciones)
        }

    @Test
    fun `al salir de la pantalla o de la app el wifi local se apaga`() =
        runTest {
            val vm = vm(repositorio())
            vm.onAlternarWifi()

            vm.onPararWifi()

            assertFalse(vm.uiState.value.wifiActivo)
            assertEquals(1, sincro.desactivaciones)
        }

    @Test
    fun `un error del wifi se ve y sigue contando como encendido`() =
        runTest {
            val vm = vm(repositorio())
            vm.onAlternarWifi()
            sincro.poner(EstadoSincroWifi.Error("Sin Wi-Fi"))
            assertTrue(vm.uiState.value.wifiActivo)

            // Pulsar de nuevo lo apaga (estaba encendido, aunque con error).
            vm.onAlternarWifi()
            assertFalse(vm.uiState.value.wifiActivo)
        }

    @Test
    fun `salir juntos sin ruta guiada convoca en libre y abre el mapa`() =
        runTest {
            val vm = vm(repositorio())
            assertFalse(vm.uiState.value.rutaGuiada)
            vm.onSalirJuntos(conRuta = true)
            assertEquals(listOf(grupo.id to null), sesion.convocadas)
            assertEquals(EventoGrupo.SesionIniciada, vm.eventos.first())
            assertFalse(vm.uiState.value.ocupado)
        }

    @Test
    fun `con ruta guiada se ofrece compartirla y la polilinea viaja solo si se elige`() =
        runTest {
            val ruta = rutaDePrueba()
            navegacion.empezar(Destino("Soller", PuntoGeo(39.77, 2.71)), PerfilRuta.MAS_RAPIDA, ruta)
            val vm = vm(repositorio())
            assertTrue(vm.uiState.value.rutaGuiada)
            vm.onSalirJuntos(conRuta = true)
            vm.onSalirJuntos(conRuta = false)
            assertEquals(
                listOf(grupo.id to Polyline6.codificar(ruta.puntos), grupo.id to null),
                sesion.convocadas,
            )
        }

    @Test
    fun `con una salida en marcha el boton lo refleja y no se convoca otra`() =
        runTest {
            val vm = vm(repositorio())
            assertFalse(vm.uiState.value.sesionActiva)
            sesion.estadoMutable.value = EjemploSesion.activa()
            assertTrue(vm.uiState.value.sesionActiva)
            vm.onSalirJuntos(conRuta = false)
            assertTrue(sesion.convocadas.isEmpty())
            vm.onTerminarSesion()
            assertEquals(1, sesion.terminadas)
        }

    @Test
    fun `si convocar o terminar fallan avisa y no abre el mapa`() =
        runTest {
            val vm = vm(repositorio())
            sesion.fallarConRed()
            vm.onSalirJuntos(conRuta = false)
            assertEquals(AvisoGrupo.FalloSalirJuntos, vm.uiState.value.aviso)
            assertFalse(vm.uiState.value.ocupado)
            vm.onAvisoVisto()
            vm.onTerminarSesion()
            assertEquals(AvisoGrupo.FalloSalirJuntos, vm.uiState.value.aviso)
        }

    @Test
    fun `el nombre del archivo quita tildes, simbolos y mayusculas`() {
        assertEquals("los-de-soller.rcgrupo", nombreArchivoGrupo("Los de Sóller!"))
        assertEquals("grupo.rcgrupo", nombreArchivoGrupo("???"))
        assertTrue(nombreArchivoGrupo("a".repeat(100)).length <= 40 + ".rcgrupo".length)
    }

    @Test
    fun `bloquear a un miembro lo anota en el estado y desbloquear lo quita`() =
        runTest {
            val repo = repositorio()
            val vm = vm(repo)
            assertTrue(
                vm.uiState.value.bloqueados
                    .isEmpty(),
            )

            vm.onBloquear(EjemploComunidad.ana.autor)
            assertEquals(setOf(EjemploComunidad.ana.autor), vm.uiState.value.bloqueados)
            assertNull(vm.uiState.value.aviso)

            vm.onDesbloquear(EjemploComunidad.ana.autor)
            assertTrue(
                vm.uiState.value.bloqueados
                    .isEmpty(),
            )
        }

    @Test
    fun `si bloquear falla avisa`() =
        runTest {
            val repo = repositorio()
            repo.fallarConDisco()
            val vm = vm(repo)
            vm.onBloquear(EjemploComunidad.ana.autor)
            assertEquals(AvisoGrupo.FalloBloquear, vm.uiState.value.aviso)
            vm.onAvisoVisto()
            vm.onDesbloquear(EjemploComunidad.ana.autor)
            assertEquals(AvisoGrupo.FalloBloquear, vm.uiState.value.aviso)
        }

    @Test
    fun `regenerar la invitacion crea el grupo nuevo y recuerda a quien dárselo`() =
        runTest {
            val repo = repositorio()
            val vm = vm(repo)

            vm.onRegenerar(setOf(EjemploComunidad.ana.autor))

            assertEquals(listOf(grupo.id), repo.regenerados)
            val regenerado = vm.uiState.value.regenerado
            assertNotNull(regenerado)
            assertEquals(grupo.nombre, regenerado!!.grupo.nombre)
            assertEquals(listOf("Ana"), regenerado.invitar)
            assertFalse(vm.uiState.value.ocupado)
            // El viejo sigue ahí hasta que se abandone.
            assertNotNull(vm.uiState.value.resumen)

            vm.onCerrarRegenerado()
            assertNull(vm.uiState.value.regenerado)
        }

    @Test
    fun `si regenerar falla avisa y no hay grupo nuevo`() =
        runTest {
            val repo = repositorio()
            repo.fallarConDisco()
            val vm = vm(repo)
            vm.onRegenerar(setOf(EjemploComunidad.ana.autor))
            assertEquals(AvisoGrupo.FalloRegenerar, vm.uiState.value.aviso)
            assertNull(vm.uiState.value.regenerado)
            assertFalse(vm.uiState.value.ocupado)
        }
}
