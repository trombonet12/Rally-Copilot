package app.trombito.rallycopilot.ui.ajustes

import app.trombito.rallycopilot.domain.ajustes.AjustesConduccion
import app.trombito.rallycopilot.domain.ajustes.ColorMarcador
import app.trombito.rallycopilot.domain.ajustes.ContornoMarcador
import app.trombito.rallycopilot.domain.ajustes.IconoPosicion
import app.trombito.rallycopilot.domain.ajustes.OpcionesMarcador
import app.trombito.rallycopilot.domain.ajustes.PreferenciasMarcadorMemoria
import app.trombito.rallycopilot.domain.ajustes.TamanoMarcador
import app.trombito.rallycopilot.ui.comun.FalsoRepositorioAjustesConduccion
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IconoPosicionViewModelTest {
    private val repositorio = FalsoRepositorioAjustesConduccion()
    private val marcador = PreferenciasMarcadorMemoria()

    @Before
    fun preparar() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private fun TestScope.crear(): IconoPosicionViewModel {
        val vm = IconoPosicionViewModel(repositorio, marcador)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    @Test
    fun `el estado junta el icono de los ajustes y las opciones del marcador`() =
        runTest {
            repositorio.mutable.value = AjustesConduccion(icono = IconoPosicion.KART)
            marcador.guardar(OpcionesMarcador(halo = true, dorsal = "7"))
            val vm = crear()
            assertEquals(IconoPosicion.KART, vm.uiState.value.icono)
            assertEquals(OpcionesMarcador(halo = true, dorsal = "7"), vm.uiState.value.opciones)
        }

    @Test
    fun `elegir un icono lo guarda en los ajustes y devuelve los colores a los de fabrica`() =
        runTest {
            marcador.guardar(
                OpcionesMarcador(principal = ColorMarcador.VERDE, acento = ColorMarcador.AZUL, halo = true),
            )
            val vm = crear()
            vm.onIcono(IconoPosicion.MONOPLAZA)
            assertEquals(IconoPosicion.MONOPLAZA, repositorio.mutable.value.icono)
            assertEquals(IconoPosicion.MONOPLAZA, vm.uiState.value.icono)
            val opciones = vm.uiState.value.opciones
            assertEquals(null, opciones.principal)
            assertEquals(null, opciones.acento)
            // El resto de la personalización se conserva al cambiar de icono.
            assertTrue(opciones.halo)
        }

    @Test
    fun `volver a elegir el mismo icono no toca los colores elegidos`() =
        runTest {
            repositorio.mutable.value = AjustesConduccion(icono = IconoPosicion.GOTA)
            marcador.guardar(OpcionesMarcador(principal = ColorMarcador.NARANJA))
            val vm = crear()
            vm.onIcono(IconoPosicion.GOTA)
            assertEquals(ColorMarcador.NARANJA, vm.uiState.value.opciones.principal)
            assertTrue(repositorio.guardados.isEmpty())
        }

    @Test
    fun `cada ajuste del marcador se guarda al momento`() =
        runTest {
            val vm = crear()
            vm.onPrincipal(ColorMarcador.AZUL)
            vm.onAcento(ColorMarcador.NARANJA)
            vm.onContorno(ContornoMarcador.CLARO)
            vm.onHalo(true)
            vm.onTamano(TamanoMarcador.GRANDE)
            vm.onDorsal("j7")
            assertEquals(
                OpcionesMarcador(
                    principal = ColorMarcador.AZUL,
                    acento = ColorMarcador.NARANJA,
                    contorno = ContornoMarcador.CLARO,
                    halo = true,
                    tamano = TamanoMarcador.GRANDE,
                    dorsal = "J7",
                ),
                marcador.opciones.value,
            )
            assertEquals(marcador.opciones.value, vm.uiState.value.opciones)
        }

    @Test
    fun `el dorsal se limpia antes de guardarlo`() =
        runTest {
            val vm = crear()
            vm.onDorsal("<12345>")
            assertEquals("12", marcador.opciones.value.dorsal)
            vm.onDorsal("   ")
            assertEquals("", marcador.opciones.value.dorsal)
        }

    @Test
    fun `restablecer vuelve a la flecha de fabrica con las opciones por defecto`() =
        runTest {
            repositorio.mutable.value = AjustesConduccion(icono = IconoPosicion.CLASICO)
            marcador.guardar(
                OpcionesMarcador(
                    principal = ColorMarcador.ROJO,
                    contorno = ContornoMarcador.NINGUNO,
                    halo = true,
                    tamano = TamanoMarcador.PEQUENO,
                    dorsal = "9",
                ),
            )
            val vm = crear()
            vm.onRestablecer()
            assertEquals(IconoPosicion.FLECHA, repositorio.mutable.value.icono)
            assertEquals(OpcionesMarcador(), marcador.opciones.value)
            assertEquals(IconoPosicionUiState(), vm.uiState.value)
        }
}
