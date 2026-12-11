package app.trombito.rallycopilot.ui.perfil

import android.database.sqlite.SQLiteException
import app.trombito.rallycopilot.domain.perfil.AnalisisPerfil
import app.trombito.rallycopilot.domain.perfil.CalculoTablero
import app.trombito.rallycopilot.domain.perfil.CalculoTemporada
import app.trombito.rallycopilot.domain.perfil.MesPerfil
import app.trombito.rallycopilot.domain.perfil.TableroPiloto
import app.trombito.rallycopilot.domain.perfil.TemporadaPiloto
import app.trombito.rallycopilot.domain.perfil.UltimoViaje
import app.trombito.rallycopilot.motor.analisis.CurvasPorGrado
import app.trombito.rallycopilot.motor.analisis.RitmoViaje
import app.trombito.rallycopilot.motor.analisis.VelocidadPorGrado
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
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
import java.io.IOException
import java.time.YearMonth

/** Cálculo en memoria: emite lo que se le ponga en [tablero], o lanza [fallo] al observarlo. */
private class CalculoTableroFalso(
    inicial: TableroPiloto = TableroPiloto(),
    private val fallo: Throwable? = null,
) : CalculoTablero {
    val tablero = MutableStateFlow(inicial)

    override fun observar(): Flow<TableroPiloto> =
        if (fallo == null) {
            tablero
        } else {
            flow { throw fallo }
        }
}

/** Temporada en memoria: emite lo que se le ponga en [temporada], o lanza [fallo] al observarla. */
private class CalculoTemporadaFalso(
    inicial: TemporadaPiloto = temporadaDePrueba(),
    private val fallo: Throwable? = null,
) : CalculoTemporada {
    val temporada = MutableStateFlow(inicial)

    override fun observar(): Flow<TemporadaPiloto> =
        if (fallo == null) {
            temporada
        } else {
            flow { throw fallo }
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PerfilViewModelTest {
    private val tablero =
        TableroPiloto(
            viajes = 3,
            kmTotales = 42.5,
            primerViajeMs = 1_000L,
            ultimoViaje = UltimoViaje(7L, 3_000L, 12_000.0, "Sóller"),
        )

    @Before
    fun preparar() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private fun TestScope.crear(
        calculo: CalculoTablero,
        temporada: CalculoTemporada = CalculoTemporadaFalso(),
    ): PerfilViewModel {
        val vm = PerfilViewModel(calculo, temporada, medallasFalsas(), UnconfinedTestDispatcher(testScheduler))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    @Test
    fun `empieza cargando y luego ensena el tablero`() =
        runTest {
            val vm =
                PerfilViewModel(
                    CalculoTableroFalso(tablero),
                    CalculoTemporadaFalso(),
                    medallasFalsas(),
                    UnconfinedTestDispatcher(testScheduler),
                )
            assertTrue(vm.uiState.value.cargando)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
            val estado = vm.uiState.value
            assertFalse(estado.cargando)
            assertFalse(estado.error)
            assertEquals(3, estado.tablero.viajes)
            assertEquals(42.5, estado.tablero.kmTotales, 1e-9)
            assertEquals(7L, estado.tablero.ultimoViaje?.id)
        }

    @Test
    fun `sin viajes el perfil esta vacio`() =
        runTest {
            val vm = crear(CalculoTableroFalso())
            assertFalse(vm.uiState.value.cargando)
            assertTrue(vm.uiState.value.vacio)
        }

    @Test
    fun `con un viaje pero sin analisis no esta vacio`() =
        runTest {
            val vm = crear(CalculoTableroFalso(TableroPiloto(viajes = 1, kmTotales = 2.0)))
            assertFalse(vm.uiState.value.vacio)
        }

    @Test
    fun `se actualiza cuando termina un viaje mas`() =
        runTest {
            val calculo = CalculoTableroFalso(tablero)
            val vm = crear(calculo)
            calculo.tablero.value = tablero.copy(viajes = 4, kmTotales = 50.0)
            assertEquals(4, vm.uiState.value.tablero.viajes)
            assertEquals(50.0, vm.uiState.value.tablero.kmTotales, 1e-9)
        }

    @Test
    fun `un fallo de la base pasa a error sin cerrar la pantalla`() =
        runTest {
            val vm = crear(CalculoTableroFalso(fallo = SQLiteException("disco")))
            assertTrue(vm.uiState.value.error)
            assertFalse(vm.uiState.value.cargando)
            assertFalse(vm.uiState.value.vacio)
        }

    @Test
    fun `un fallo de lectura de puntos tambien pasa a error`() =
        runTest {
            val vm = crear(CalculoTableroFalso(fallo = IOException("puntos")))
            assertTrue(vm.uiState.value.error)
        }

    @Test
    fun `la temporada llega con el tablero y se actualiza`() =
        runTest {
            val calculoTemporada = CalculoTemporadaFalso()
            val vm = crear(CalculoTableroFalso(tablero), calculoTemporada)
            val primera = vm.uiState.value.temporada
            assertEquals(3, primera?.temporada?.viajes)
            assertFalse(vm.uiState.value.temporadaError)
            calculoTemporada.temporada.value = temporadaDePrueba().let { it.copy(carne = it.carne.take(1)) }
            assertEquals(
                1,
                vm.uiState.value.temporada
                    ?.carne
                    ?.size,
            )
        }

    @Test
    fun `la temporada tarda mas que el tablero y mientras tanto no hay temporada`() =
        runTest {
            val lenta = MutableSharedFlow<TemporadaPiloto>()
            val vm =
                crear(
                    CalculoTableroFalso(tablero),
                    object : CalculoTemporada {
                        override fun observar(): Flow<TemporadaPiloto> = lenta
                    },
                )
            val estado = vm.uiState.value
            assertFalse(estado.cargando)
            assertEquals(3, estado.tablero.viajes)
            assertNull(estado.temporada)
            assertFalse(estado.temporadaError)
            lenta.emit(temporadaDePrueba())
            assertEquals(
                3,
                vm.uiState.value.temporada
                    ?.temporada
                    ?.viajes,
            )
        }

    @Test
    fun `un fallo solo de la temporada deja el tablero y lo avisa`() =
        runTest {
            val vm = crear(CalculoTableroFalso(tablero), CalculoTemporadaFalso(fallo = IOException("puntos")))
            val estado = vm.uiState.value
            assertFalse(estado.error)
            assertTrue(estado.temporadaError)
            assertNull(estado.temporada)
            assertEquals(3, estado.tablero.viajes)
        }

    @Test
    fun `la conduccion con medallas llega con la temporada y no depende del tablero`() =
        runTest {
            val lenta = MutableSharedFlow<TemporadaPiloto>()
            val vm =
                crear(
                    CalculoTableroFalso(tablero),
                    object : CalculoTemporada {
                        override fun observar(): Flow<TemporadaPiloto> = lenta
                    },
                )
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.conduccion.collect {} }
            assertNull(vm.conduccion.value)
            lenta.emit(temporadaDePrueba())
            val conduccion = vm.conduccion.value
            assertEquals(3, conduccion?.resumen?.viajes)
            assertTrue(conduccion?.medallas.orEmpty().any { it.medalla.id == "kilometros" })
        }

    @Test
    fun `un fallo de la temporada deja la conduccion en nada sin romper el perfil`() =
        runTest {
            val vm = crear(CalculoTableroFalso(tablero), CalculoTemporadaFalso(fallo = IOException("puntos")))
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.conduccion.collect {} }
            assertNull(vm.conduccion.value)
            assertFalse(vm.uiState.value.error)
        }

    @Test
    fun `por defecto las cifras son las de Todo`() =
        runTest {
            val vm = crear(CalculoTableroFalso(tablero))
            assertEquals(PeriodoKpi.TODO, vm.uiState.value.periodo)
        }

    @Test
    fun `elegir Este mes cambia el periodo y volver a Todo lo deja como estaba`() =
        runTest {
            val vm = crear(CalculoTableroFalso(tablero))
            vm.elegirPeriodo(PeriodoKpi.MES)
            assertEquals(PeriodoKpi.MES, vm.uiState.value.periodo)
            vm.elegirPeriodo(PeriodoKpi.TODO)
            assertEquals(PeriodoKpi.TODO, vm.uiState.value.periodo)
        }

    @Test
    fun `el periodo elegido sobrevive a un viaje nuevo y a una temporada nueva`() =
        runTest {
            val calculo = CalculoTableroFalso(tablero)
            val calculoTemporada = CalculoTemporadaFalso()
            val vm = crear(calculo, calculoTemporada)
            vm.elegirPeriodo(PeriodoKpi.MES)
            calculo.tablero.value = tablero.copy(viajes = 4)
            calculoTemporada.temporada.value = temporadaDePrueba().let { it.copy(carne = it.carne.take(1)) }
            assertEquals(PeriodoKpi.MES, vm.uiState.value.periodo)
            assertEquals(4, vm.uiState.value.tablero.viajes)
        }

    @Test
    fun `sin datos de analisis el estado trae el analisis vacio`() =
        runTest {
            val vm = crear(CalculoTableroFalso(tablero))
            assertEquals(AnalisisPerfil(), vm.uiState.value.analisis)
        }

    @Test
    fun `sin elegir mes el poster es el del mes en curso y los meses salen de la temporada`() =
        runTest {
            val vm = crear(CalculoTableroFalso(tablero), CalculoTemporadaFalso(temporadaDosMeses()))
            val estado = vm.uiState.value
            assertNull(estado.mesPoster)
            assertEquals(listOf(YearMonth.of(2026, 10), YearMonth.of(2026, 11)), estado.mesesPoster)
            assertEquals(YearMonth.of(2026, 11), estado.resumenPoster?.mes)
            assertEquals(2, estado.resumenPoster?.viajes)
        }

    @Test
    fun `elegir un mes pasado da su resumen y se puede volver al actual`() =
        runTest {
            val vm = crear(CalculoTableroFalso(tablero), CalculoTemporadaFalso(temporadaDosMeses()))
            vm.elegirMesPoster(2026, 10)
            val octubre = vm.uiState.value.resumenPoster
            assertEquals(YearMonth.of(2026, 10), octubre?.mes)
            assertEquals(1, octubre?.viajes)
            assertEquals(100.0, octubre?.km ?: 0.0, 1e-9)
            vm.elegirMesPoster(2026, 11)
            assertEquals(
                YearMonth.of(2026, 11),
                vm.uiState.value.resumenPoster
                    ?.mes,
            )
        }

    @Test
    fun `un mes fuera de rango se ignora y uno sin datos cae en el mes en curso`() =
        runTest {
            val vm = crear(CalculoTableroFalso(tablero), CalculoTemporadaFalso(temporadaDosMeses()))
            vm.elegirMesPoster(2026, 13)
            vm.elegirMesPoster(2026, 0)
            assertNull(vm.uiState.value.mesPoster)
            vm.elegirMesPoster(2025, 3)
            assertEquals(
                YearMonth.of(2026, 11),
                vm.uiState.value.resumenPoster
                    ?.mes,
            )
        }

    @Test
    fun `el mes del poster sobrevive a un viaje nuevo y sin temporada no hay resumen`() =
        runTest {
            val calculo = CalculoTableroFalso(tablero)
            val lenta = MutableSharedFlow<TemporadaPiloto>()
            val vm =
                crear(
                    calculo,
                    object : CalculoTemporada {
                        override fun observar(): Flow<TemporadaPiloto> = lenta
                    },
                )
            vm.elegirMesPoster(2026, 10)
            assertNull(vm.uiState.value.resumenPoster)
            assertTrue(
                vm.uiState.value.mesesPoster
                    .isEmpty(),
            )
            lenta.emit(temporadaDosMeses())
            calculo.tablero.value = tablero.copy(viajes = 4)
            assertEquals(
                YearMonth.of(2026, 10),
                vm.uiState.value.resumenPoster
                    ?.mes,
            )
        }

    @Test
    fun `el analisis y los ritmos del tablero llegan al estado y se actualizan con cada viaje`() =
        runTest {
            val analisis =
                AnalisisPerfil(
                    salidas = List(28) { if (it == 9) 3 else 0 },
                    curvas = CurvasPorGrado(porGrado = listOf(1, 2, 3, 4, 5, 6), escuadras = 7, horquillas = 8),
                    velocidad = VelocidadPorGrado(),
                    viajesConG = 2,
                    meses = listOf(MesPerfil(YearMonth.of(2026, 11), horas = 3.5, ritmoKmh = 66, curvas = 500)),
                )
            val ritmoUltimo = RitmoViaje(80, 70, 10)
            val conAnalisis = tablero.copy(ritmoKmh = 71, ritmoUltimoViaje = ritmoUltimo, analisis = analisis)
            val calculo = CalculoTableroFalso(conAnalisis)
            val vm = crear(calculo)
            val estado = vm.uiState.value
            assertEquals(analisis, estado.analisis)
            assertEquals(3, estado.analisis.salidas?.get(9))
            assertEquals(2, estado.analisis.viajesConG)
            assertEquals(66, estado.analisis.delMes(YearMonth.of(2026, 11))?.ritmoKmh)
            assertEquals(71, estado.tablero.ritmoKmh)
            assertEquals(10, estado.tablero.ritmoUltimoViaje?.diferenciaKmh)
            calculo.tablero.value = conAnalisis.copy(analisis = analisis.copy(viajesConG = 3))
            assertEquals(3, vm.uiState.value.analisis.viajesConG)
        }
}
