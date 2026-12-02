package app.trombito.rallycopilot.ui.comunidad

import androidx.lifecycle.SavedStateHandle
import app.trombito.rallycopilot.domain.comunidad.CeldasCubiertas
import app.trombito.rallycopilot.domain.comunidad.EstadoComunidad
import app.trombito.rallycopilot.domain.comunidad.PuestoCelda
import app.trombito.rallycopilot.domain.comunidad.claveRival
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Celdas fijas para las pruebas: ids de rejilla de ejemplo. */
private class CeldasFalsas(
    var deTramo: List<String>? = emptyList(),
    var deViaje: List<String>? = emptyList(),
) : CeldasCubiertas {
    override suspend fun deTramo(tramoId: String) = deTramo

    override suspend fun deViaje(recorridoId: Long) = deViaje
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ClasificacionEstadoTest {
    private val yo = EjemploComunidad.yo
    private val ana = EjemploComunidad.ana
    private val grupo = EjemploComunidad.grupo()
    private val otroGrupo = EjemploComunidad.grupo(id = "fedcba9876543210", nombre = "Peñistas")

    private val celdaA = "es.07.ma-10.c.001"
    private val celdaB = "es.07.ma-10.c.002"

    private val clasA =
        EjemploComunidad.clasificacion(
            celdaA,
            "Ma-10 Sóller",
            EjemploComunidad.puesto(1, ana, 60_000L),
            EjemploComunidad.puesto(2, yo, 61_500L),
        )
    private val clasB =
        EjemploComunidad.clasificacion(celdaB, null, EjemploComunidad.puesto(1, yo, 40_000L, lider = 40_000L))

    @Before
    fun preparar() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    @Test
    fun `agrupar junta las celdas de cada grupo en orden y descarta las clasificaciones vacias`() {
        val vacia = EjemploComunidad.clasificacion("es.07.ma-10.c.003", "Vacía")
        val grupos =
            agruparPorGrupo(
                listOf(
                    mapOf(grupo to clasA, otroGrupo to clasA),
                    mapOf(grupo to clasB),
                    mapOf(grupo to vacia),
                ),
            )
        assertEquals(listOf(grupo.id, otroGrupo.id), grupos.map { it.grupo.id })
        assertEquals(listOf(celdaA, celdaB), grupos[0].celdas.map { it.celdaId })
        assertEquals(listOf(celdaA), grupos[1].celdas.map { it.celdaId })
    }

    @Test
    fun `los puestos visibles son los tres primeros y mi fila si estoy mas abajo`() {
        val pilotos = (1..6).map { EjemploComunidad.ana.copy(autor = "%016x".format(it), seudonimo = "P$it") }
        val puestos = pilotos.mapIndexed { i, m -> EjemploComunidad.puesto(i + 1, m, 60_000L + i * 1_000L) }
        assertEquals(listOf(1, 2, 3), puestosVisibles(puestos, yoAutor = null).map { it.puesto })
        assertEquals(listOf(1, 2, 3), puestosVisibles(puestos, pilotos[1].autor).map { it.puesto })
        assertEquals(listOf(1, 2, 3, 5), puestosVisibles(puestos, pilotos[4].autor).map { it.puesto })
        assertTrue(puestosVisibles(emptyList<PuestoCelda>(), yo.autor).isEmpty())
    }

    @Test
    fun `mis puestos en el viaje cuentan en cuantas lidero y se saltan los grupos sin mis tiempos`() {
        val sinMi = EjemploComunidad.clasificacion(celdaA, "Ma-10", EjemploComunidad.puesto(1, ana, 60_000L))
        val conjuntos =
            listOf(
                GrupoConClasificacion(grupo, listOf(clasA, clasB)),
                GrupoConClasificacion(otroGrupo, listOf(sinMi)),
            )
        val puestos = puestosEnViaje(conjuntos, yo.autor)
        assertEquals(1, puestos.size)
        assertEquals(grupo, puestos.single().grupo)
        assertEquals(2, puestos.single().filas.size)
        assertEquals(1, puestos.single().lidero)
        assertTrue(puestosEnViaje(conjuntos, null).isEmpty())
    }

    private fun TestScope.conTramo(
        repositorio: FalsoRepositorioComunidad,
        celdas: CeldasFalsas,
        rivales: FalsoRivalesFijados = FalsoRivalesFijados(),
    ): GrupoTramoViewModel {
        val vm = GrupoTramoViewModel(SavedStateHandle(mapOf("tramoId" to "t1")), repositorio, celdas, rivales)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    private fun repositorio() =
        FalsoRepositorioComunidad(EstadoComunidad(true, yo), listOf(grupo)).also {
            it.clasificaciones.value = mapOf(celdaA to mapOf(grupo to clasA), celdaB to mapOf(grupo to clasB))
        }

    @Test
    fun `la ficha del tramo enseña la clasificacion de las celdas que cubre`() =
        runTest {
            val vm = conTramo(repositorio(), CeldasFalsas(deTramo = listOf(celdaA, celdaB)))
            val estado = vm.uiState.value
            assertFalse(estado.cargando)
            assertFalse(estado.sinRejilla)
            assertEquals(yo.autor, estado.yoAutor)
            assertEquals(
                listOf(celdaA, celdaB),
                estado.grupos
                    .single()
                    .celdas
                    .map { it.celdaId },
            )
            assertTrue(estado.visible)
        }

    @Test
    fun `correr contra un miembro lo fija como rival de esa celda y del grupo y quitarlo lo suelta`() =
        runTest {
            val rivales = FalsoRivalesFijados()
            val vm = conTramo(repositorio(), CeldasFalsas(deTramo = listOf(celdaA)), rivales)
            assertTrue(
                vm.uiState.value.rivales
                    .isEmpty(),
            )

            vm.onCorrerContra(celdaA, grupo.id, ana.autor)
            assertEquals(ana.autor, vm.uiState.value.rivales[claveRival(celdaA, grupo.id)])
            assertEquals(ana.autor, rivales.fijados.value[claveRival(celdaA, grupo.id)])

            vm.onCorrerContra(celdaA, grupo.id, null)
            assertTrue(
                vm.uiState.value.rivales
                    .isEmpty(),
            )
        }

    @Test
    fun `sin rejilla descargada la ficha solo avisa`() =
        runTest {
            val vm = conTramo(repositorio(), CeldasFalsas(deTramo = null))
            assertTrue(vm.uiState.value.sinRejilla)
            assertTrue(vm.uiState.value.visible)
            assertTrue(
                vm.uiState.value.grupos
                    .isEmpty(),
            )
        }

    @Test
    fun `un tramo sin celdas no enseña nada`() =
        runTest {
            val vm = conTramo(repositorio(), CeldasFalsas(deTramo = emptyList()))
            assertFalse(vm.uiState.value.cargando)
            assertFalse(vm.uiState.value.visible)
        }

    @Test
    fun `cuando llega un tiempo nuevo la clasificacion se actualiza`() =
        runTest {
            val repo = repositorio()
            repo.clasificaciones.value = emptyMap()
            val vm = conTramo(repo, CeldasFalsas(deTramo = listOf(celdaA)))
            assertFalse(vm.uiState.value.visible)
            repo.clasificaciones.value = mapOf(celdaA to mapOf(grupo to clasA))
            assertTrue(vm.uiState.value.visible)
        }

    @Test
    fun `el resumen del viaje usa las celdas recorridas`() =
        runTest {
            val celdas = CeldasFalsas(deViaje = listOf(celdaB))
            val vm = GrupoViajeViewModel(SavedStateHandle(mapOf("recorridoId" to 7L)), repositorio(), celdas)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
            val puestos = puestosEnViaje(vm.uiState.value.grupos, vm.uiState.value.yoAutor)
            assertEquals(1, puestos.single().filas.size)
            assertEquals(1, puestos.single().lidero)
            assertNull(
                vm.uiState.value.grupos
                    .single()
                    .celdas
                    .single()
                    .nombre,
            )
        }

    @Test
    fun `un fallo de lectura de las celdas se queda en nada que enseñar`() =
        runTest {
            val fallo =
                object : CeldasCubiertas {
                    override suspend fun deTramo(tramoId: String): List<String>? = throw java.io.IOException("disco")

                    override suspend fun deViaje(recorridoId: Long): List<String>? = null
                }
            val estado = clasificacionDe(repositorio()) { fallo.deTramo("t1") }.first()
            assertFalse(estado.cargando)
            assertFalse(estado.visible)
        }
}
