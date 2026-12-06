package app.trombito.rallycopilot.ui.comunidad

import app.trombito.rallycopilot.domain.comunidad.EstadoComunidad
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.ResumenGrupo
import app.trombito.rallycopilot.motor.comunidad.PaletaMiembros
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
            assertEquals(
                repositorio.gruposMutable.value
                    .single()
                    .id,
                vm.creado.first(),
            )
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
    fun `abrir la identidad parte de mi seudonimo y color y guardar la cambia`() =
        runTest {
            val repositorio = FalsoRepositorioComunidad(aceptadas)
            val vm = vm(repositorio)
            vm.onAbrirIdentidad()
            val estado = vm.uiState.value
            assertEquals(DialogoGrupos.IDENTIDAD, estado.dialogo)
            assertEquals(EjemploComunidad.yo.seudonimo, estado.seudonimoEdicion)
            assertEquals(EjemploComunidad.yo.color, estado.colorEdicion)

            val otroColor = PaletaMiembros.colores.first { it != EjemploComunidad.yo.color }
            vm.onSeudonimo("  Joan R  ")
            vm.onColor(otroColor)
            vm.onGuardarIdentidad()

            assertEquals(listOf("Joan R" to otroColor), repositorio.aceptadas)
            assertEquals(DialogoGrupos.NINGUNO, vm.uiState.value.dialogo)
            assertEquals(
                "Joan R",
                vm.uiState.value.yo
                    ?.seudonimo,
            )
            assertEquals(
                otroColor,
                vm.uiState.value.yo
                    ?.color,
            )
        }

    @Test
    fun `un color fuera de la paleta o un seudonimo vacio no se guardan`() =
        runTest {
            val repositorio = FalsoRepositorioComunidad(aceptadas)
            val vm = vm(repositorio)
            vm.onAbrirIdentidad()
            vm.onColor(0x123456)
            assertEquals(EjemploComunidad.yo.color, vm.uiState.value.colorEdicion)

            vm.onSeudonimo("   ")
            assertFalse(vm.uiState.value.puedeGuardarIdentidad)
            vm.onGuardarIdentidad()
            assertTrue(repositorio.aceptadas.isEmpty())
        }

    @Test
    fun `si guardar la identidad falla el dialogo sigue abierto con el aviso`() =
        runTest {
            val repositorio = FalsoRepositorioComunidad(aceptadas)
            repositorio.fallarConDisco()
            val vm = vm(repositorio)
            vm.onAbrirIdentidad()
            vm.onSeudonimo("Otro")
            vm.onGuardarIdentidad()
            assertTrue(vm.uiState.value.falloIdentidad)
            assertFalse(vm.uiState.value.guardandoIdentidad)
            assertEquals(DialogoGrupos.IDENTIDAD, vm.uiState.value.dialogo)
            vm.onSeudonimo("Otro 2")
            assertFalse(vm.uiState.value.falloIdentidad)
        }

    @Test
    fun `abrir unirse abre su dialogo`() =
        runTest {
            val vm = vm(FalsoRepositorioComunidad(aceptadas))
            vm.onAbrirUnirse()
            assertEquals(DialogoGrupos.UNIRSE, vm.uiState.value.dialogo)
        }

    @Test
    fun `cada grupo con tiempos enseña su lider y el que no tiene tiempos no`() =
        runTest {
            val ana = EjemploComunidad.ana
            val yo = EjemploComunidad.yo
            val conTiempos = EjemploComunidad.grupo(id = "0123456789abcdef", nombre = "Amigos")
            val sinTiempos = EjemploComunidad.grupo(id = "fedcba9876543210", nombre = "Vacío")
            val repo = FalsoRepositorioComunidad(aceptadas, listOf(conTiempos, sinTiempos))

            fun lider(
                celda: String,
                miembro: Miembro,
                total: Long,
            ) = EjemploComunidad.clasificacion(celda, "Tramo", EjemploComunidad.puesto(1, miembro, total))
            repo.resumenes.value =
                mapOf(
                    conTiempos.id to
                        ResumenGrupo(
                            conTiempos,
                            lideres =
                                listOf(
                                    lider("c1", ana, 80_000L),
                                    lider("c2", ana, 90_000L),
                                    lider("c3", yo, 70_000L),
                                ),
                            ultimos = emptyList(),
                        ),
                    sinTiempos.id to ResumenGrupo(sinTiempos, lideres = emptyList(), ultimos = emptyList()),
                )

            val vm = vm(repo)

            assertEquals(setOf(conTiempos.id), vm.uiState.value.lideres.keys)
            assertEquals(
                LiderGrupo(ana, lidera = 2, tramos = 3),
                vm.uiState.value.lideres
                    .getValue(conTiempos.id),
            )
        }

    @Test
    fun `sin grupos no hay lideres`() =
        runTest {
            val vm = vm(FalsoRepositorioComunidad(aceptadas, emptyList()))
            assertTrue(
                vm.uiState.value.lideres
                    .isEmpty(),
            )
        }
}
