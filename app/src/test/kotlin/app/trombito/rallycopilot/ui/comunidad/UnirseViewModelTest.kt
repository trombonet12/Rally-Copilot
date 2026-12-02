package app.trombito.rallycopilot.ui.comunidad

import android.content.Intent
import android.net.Uri
import app.trombito.rallycopilot.data.comunidad.LectorUriEntrante
import app.trombito.rallycopilot.data.comunidad.ProveedorInvitacionEntrante
import app.trombito.rallycopilot.domain.comunidad.EstadoComunidad
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import kotlinx.coroutines.CoroutineScope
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class UnirseViewModelTest {
    private val aceptadas = EstadoComunidad(normasAceptadas = true, yo = EjemploComunidad.yo)
    private val invitacion = EjemploComunidad.invitacion(nombre = "Los de Sóller")

    @Before
    fun preparar() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private fun entrante(repositorio: FalsoRepositorioComunidad) =
        ProveedorInvitacionEntrante(
            dagger.Lazy<RepositorioComunidad> { repositorio },
            CoroutineScope(Dispatchers.Unconfined),
            Dispatchers.Unconfined,
            LectorUriEntrante { null },
        )

    private fun vm(
        repositorio: FalsoRepositorioComunidad,
        entrante: ProveedorInvitacionEntrante = entrante(repositorio),
    ) = UnirseViewModel(repositorio, entrante)

    @Test
    fun `un enlace valido queda pendiente de confirmar con las normas aceptadas`() {
        val vm = vm(FalsoRepositorioComunidad(aceptadas))
        vm.recibir(invitacion.enlace())
        val estado = vm.uiState.value
        assertEquals(invitacion, estado.invitacion)
        assertTrue(estado.confirmando)
        assertFalse(estado.faltanNormas)
    }

    @Test
    fun `sin normas aceptadas la invitacion espera y se pide pasar por las normas`() {
        val repositorio = FalsoRepositorioComunidad()
        val vm = vm(repositorio)
        vm.recibir(invitacion.texto())
        assertTrue(vm.uiState.value.faltanNormas)
        assertFalse(vm.uiState.value.confirmando)
        vm.confirmar()
        assertTrue(repositorio.unidos.isEmpty())
        repositorio.estadoMutable.value = aceptadas
        assertTrue(vm.uiState.value.confirmando)
    }

    @Test
    fun `un texto que no es invitacion guarda el motivo y no deja nada pendiente`() {
        val vm = vm(FalsoRepositorioComunidad(aceptadas))
        vm.recibir("hola, esto no es nada")
        assertNull(vm.uiState.value.invitacion)
        assertNotNull(vm.uiState.value.mensajeInvalida)
        vm.invalidaVista()
        assertNull(vm.uiState.value.mensajeInvalida)
    }

    @Test
    fun `confirmar une al grupo, limpia el estado y avisa con el id`() =
        runTest {
            val repositorio = FalsoRepositorioComunidad(aceptadas)
            val vm = vm(repositorio)
            vm.recibir(invitacion.enlace())
            vm.confirmar()
            assertEquals(listOf(invitacion), repositorio.unidos)
            assertEquals(invitacion.grupo, vm.unido.first())
            assertNull(vm.uiState.value.invitacion)
            assertFalse(vm.uiState.value.uniendo)
        }

    @Test
    fun `si unirse falla la invitacion sigue pendiente con el aviso`() {
        val repositorio = FalsoRepositorioComunidad(aceptadas)
        repositorio.fallarConDisco()
        val vm = vm(repositorio)
        vm.recibir(invitacion.enlace())
        vm.confirmar()
        val estado = vm.uiState.value
        assertTrue(estado.falloAlUnirse)
        assertFalse(estado.uniendo)
        assertEquals(invitacion, estado.invitacion)
    }

    @Test
    fun `descartar olvida la invitacion`() {
        val vm = vm(FalsoRepositorioComunidad(aceptadas))
        vm.recibir(invitacion.enlace())
        vm.descartar()
        assertNull(vm.uiState.value.invitacion)
    }

    @Test
    fun `una invitacion con esquema propio que recibe la capa de datos queda pendiente y se consume`() {
        val repositorio = FalsoRepositorioComunidad(aceptadas)
        val entrante = entrante(repositorio)
        val vm = vm(repositorio, entrante)
        val llegada = Intent(Intent.ACTION_VIEW, Uri.parse(invitacion.esquema()))
        assertTrue(entrante.recibir(llegada))
        assertEquals(invitacion, vm.uiState.value.invitacion)
        assertTrue(vm.uiState.value.confirmando)
        assertNull(entrante.invitacion.value)
    }

    @Test
    fun `un aviso de la capa de datos llega a la pantalla hasta que se lee`() {
        val repositorio = FalsoRepositorioComunidad(aceptadas)
        val entrante = entrante(repositorio)
        val vm = vm(repositorio, entrante)
        entrante.recibir(Intent(Intent.ACTION_VIEW, Uri.parse("rallycopilot://unirse#rc1.roto")))
        assertNotNull(vm.uiState.value.aviso)
        assertNull(entrante.avisos.value)
        vm.avisoVisto()
        assertNull(vm.uiState.value.aviso)
    }
}
