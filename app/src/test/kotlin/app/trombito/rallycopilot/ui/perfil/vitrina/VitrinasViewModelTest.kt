package app.trombito.rallycopilot.ui.perfil.vitrina

import android.database.sqlite.SQLiteException
import app.trombito.rallycopilot.domain.perfil.CalculoMedallas
import app.trombito.rallycopilot.domain.perfil.CalculoTemporada
import app.trombito.rallycopilot.domain.perfil.ConduccionPerfil
import app.trombito.rallycopilot.domain.perfil.TemporadaPiloto
import app.trombito.rallycopilot.motor.perfil.Medallas
import app.trombito.rallycopilot.motor.perfil.ResumenConduccion
import app.trombito.rallycopilot.ui.perfil.temporadaDePrueba
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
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
import java.time.ZoneId

/** Temporada en memoria: emite la de prueba o lanza [fallo] al observarla. */
private class TemporadaEnMemoria(
    private val fallo: Throwable? = null,
) : CalculoTemporada {
    override fun observar(): Flow<TemporadaPiloto> =
        if (fallo == null) flowOf(temporadaDePrueba()) else flow { throw fallo }
}

/** Medallas en memoria: por cada temporada que llega, emite la [conduccion] dada. */
private class MedallasEnMemoria(
    private val conduccion: ConduccionPerfil,
) : CalculoMedallas {
    override fun observar(
        temporada: Flow<TemporadaPiloto>,
        zona: () -> ZoneId,
    ): Flow<ConduccionPerfil> = temporada.map { conduccion }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class VitrinasViewModelTest {
    @Before
    fun preparar() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private fun conduccion(resumen: ResumenConduccion) = ConduccionPerfil(resumen, Medallas.evaluar(resumen))

    private fun TestScope.crear(
        conduccion: ConduccionPerfil,
        fallo: Throwable? = null,
    ): VitrinasViewModel {
        val vm = VitrinasViewModel(TemporadaEnMemoria(fallo), MedallasEnMemoria(conduccion))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    @Test
    fun `empieza cargando y luego ensena todos los trofeos con los km con G`() =
        runTest {
            val vm = VitrinasViewModel(TemporadaEnMemoria(), MedallasEnMemoria(conduccion(resumenPrueba())))
            assertTrue(vm.uiState.value.cargando)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
            val estado = vm.uiState.value
            assertFalse(estado.cargando)
            assertFalse(estado.error)
            assertEquals(25, estado.medallas.size)
            assertEquals(120.0, checkNotNull(estado.kmConG), 1e-9)
        }

    @Test
    fun `sin estilo no hay km con G`() =
        runTest {
            val vm = crear(conduccion(ResumenConduccion(10.0, 1, 0.5)))
            assertFalse(vm.uiState.value.cargando)
            assertNull(vm.uiState.value.kmConG)
        }

    @Test
    fun `un fallo de lectura de la base de datos pasa a estado de error en vez de cerrar la app`() =
        runTest {
            val vm = crear(conduccion(resumenPrueba()), fallo = SQLiteException("rota"))
            assertFalse(vm.uiState.value.cargando)
            assertTrue(vm.uiState.value.error)
            assertTrue(
                vm.uiState.value.medallas
                    .isEmpty(),
            )
        }
}
