package app.trombito.rallycopilot.ui.navegacion

import app.trombito.rallycopilot.domain.diagnostico.NivelRegistro
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.domain.navegacion.Destino
import app.trombito.rallycopilot.domain.ruta.Enrutador
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.ruta.ProveedorCaminoHabitual
import app.trombito.rallycopilot.domain.ruta.ResultadoRuta
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.CaminoHabitual
import app.trombito.rallycopilot.ui.comun.FalsoRepositorioAjustesConduccion
import kotlinx.coroutines.CompletableDeferred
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

/** El enrutador falso de siempre y, además, «Tu camino»: guarda los puntos de paso que se le piden. */
private class EnrutadorConCamino(
    private val base: FalsoEnrutador,
    var camino: ResultadoRuta = ResultadoRuta.SinDatos,
) : Enrutador by base {
    val pasos = mutableListOf<List<PuntoGeo>>()

    override suspend fun rutaPorCamino(
        origen: PuntoGeo,
        pasoPor: List<PuntoGeo>,
        destino: PuntoGeo,
        rumboOrigenGrados: Double?,
    ): ResultadoRuta {
        pasos += pasoPor
        return camino
    }
}

/** Responde con [camino] (tras [espera], si se da) y apunta la ruta rápida que recibe. */
private class FalsoCamino(
    var camino: CaminoHabitual?,
    val espera: CompletableDeferred<Unit>? = null,
) : ProveedorCaminoHabitual {
    val rapidas = mutableListOf<List<PuntoGeo>?>()

    override suspend fun camino(
        origen: PuntoGeo,
        destino: PuntoGeo,
        rapida: List<PuntoGeo>?,
    ): CaminoHabitual? {
        rapidas += rapida
        espera?.await()
        return camino
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class NavegacionViewModelHabitualTest {
    private val base = FalsoEnrutador()
    private val enrutador = EnrutadorConCamino(base)
    private val control = FalsoControlNavegacion()
    private val destino = Destino("Sóller", SOLLER)
    private val pasos = listOf(PuntoGeo(39.66, 2.70), PuntoGeo(39.70, 2.71), PuntoGeo(39.74, 2.72))
    private val habitual = CaminoHabitual(4, pasos, pasos)
    private val rutaHabitual = rutaDePruebaDistinta(17_000.0, 1_300.0, 0.03)

    @Before
    fun preparar() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        base.respuestas[PerfilRuta.MAS_RAPIDA] = ResultadoRuta.Ok(rutaDePrueba(18_400.0, 1_380.0), 10)
        base.respuestas[PerfilRuta.EQUILIBRADA] = ResultadoRuta.Ok(rutaDePruebaDistinta(20_000.0, 1_600.0, 0.01), 10)
        base.respuestas[PerfilRuta.SINUOSA] = ResultadoRuta.Ok(rutaDePruebaDistinta(24_000.0, 2_100.0, 0.05), 10)
        enrutador.camino = ResultadoRuta.Ok(rutaHabitual, 10)
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    /** Las líneas que el ViewModel anota en el registro de diagnóstico. */
    private class RegistroFalso : RegistroDiagnostico {
        val lineas = mutableListOf<String>()

        override fun registrar(
            nivel: NivelRegistro,
            etiqueta: String,
            mensaje: String,
        ) {
            lineas += mensaje
        }

        override fun registrarSincrono(
            nivel: NivelRegistro,
            etiqueta: String,
            mensaje: String,
        ) = registrar(nivel, etiqueta, mensaje)
    }

    private val registro = RegistroFalso()

    private fun crear(proveedor: ProveedorCaminoHabitual) =
        NavegacionViewModel(
            FalsoBuscador(),
            enrutador,
            control,
            FalsoResolvedor(),
            FalsoGuiadoPendiente(),
            FalsoRepositorioAjustesConduccion(),
            caminoHabitual = proveedor,
            registro = registro,
        )

    private fun TestScope.recoger(vm: NavegacionViewModel) =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

    @Test
    fun `con camino habitual sale primero, elegido por defecto y con sus puntos de paso`() =
        runTest {
            val proveedor = FalsoCamino(habitual)
            val vm = crear(proveedor)
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            val previa = vm.uiState.value.vistaPrevia!!
            assertEquals(rutaHabitual, previa.habitual?.ruta)
            assertEquals(17_000.0, previa.habitual?.distanciaM ?: 0.0, 1.0)
            assertTrue(previa.habitualElegida)
            assertEquals(rutaHabitual, previa.rutaElegida)
            assertEquals(listOf(pasos), enrutador.pasos)
            // Los desvíos se miden contra la rápida de la vista previa.
            val rapida = (base.respuestas.getValue(PerfilRuta.MAS_RAPIDA) as ResultadoRuta.Ok).ruta.puntos
            assertEquals(rapida, proveedor.rapidas.single())
            vm.empezar()
            assertEquals(rutaHabitual, control.empezadas.single().third)
            // El guiado lleva los puntos de paso: un recálculo los conserva.
            assertEquals(listOf(pasos), control.pasoPorAlEmpezar)
        }

    @Test
    fun `si se empieza con otro chip el guiado no lleva puntos de paso`() =
        runTest {
            val vm = crear(FalsoCamino(habitual))
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            vm.elegirPerfil(PerfilRuta.SINUOSA)
            vm.empezar()
            assertEquals(1, control.empezadas.size)
            assertTrue(control.pasoPorAlEmpezar.isEmpty())
        }

    @Test
    fun `sin camino habitual la vista previa queda como siempre`() =
        runTest {
            val vm = crear(FalsoCamino(null))
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            val previa = vm.uiState.value.vistaPrevia!!
            assertNull(previa.habitual)
            assertFalse(previa.habitualElegida)
            assertEquals(PerfilRuta.entries, previa.perfilesVisibles)
            assertTrue(enrutador.pasos.isEmpty())
        }

    @Test
    fun `si la ruta por el camino falla no hay tu camino`() =
        runTest {
            enrutador.camino = ResultadoRuta.Error("sin ruta")
            val vm = crear(FalsoCamino(habitual))
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            assertNull(
                vm.uiState.value.vistaPrevia!!
                    .habitual,
            )
            assertTrue(
                vm.uiState.value.vistaPrevia!!
                    .puedeEmpezar,
            )
            assertEquals(listOf("habitual error=sin_ruta"), registro.lineas)
        }

    @Test
    fun `si Valhalla no tiene datos para tu camino lo anota`() =
        runTest {
            enrutador.camino = ResultadoRuta.SinDatos
            val vm = crear(FalsoCamino(habitual))
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            assertEquals(listOf("habitual error=sin_datos"), registro.lineas)
        }

    @Test
    fun `un fallo leyendo los recorridos no rompe la vista previa y se anota sin coordenadas`() =
        runTest {
            val roto =
                object : ProveedorCaminoHabitual {
                    override suspend fun camino(
                        origen: PuntoGeo,
                        destino: PuntoGeo,
                        rapida: List<PuntoGeo>?,
                    ): CaminoHabitual? = error("base de datos cerrada")
                }
            val vm = crear(roto)
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            assertTrue(
                vm.uiState.value.vistaPrevia!!
                    .puedeEmpezar,
            )
            assertEquals(listOf("habitual error=IllegalStateException"), registro.lineas)
        }

    @Test
    fun `con paradas intermedias no se ofrece tu camino`() =
        runTest {
            val proveedor = FalsoCamino(habitual)
            val vm = crear(proveedor)
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            vm.anadirParada(Destino("Deià", PuntoGeo(39.75, 2.65)))
            val previa = vm.uiState.value.vistaPrevia!!
            assertNull(previa.habitual)
            assertFalse(previa.habitualElegida)
        }

    @Test
    fun `si Joan ya tocó otro chip, tu camino llega sin quitarle la eleccion`() =
        runTest {
            val espera = CompletableDeferred<Unit>()
            val vm = crear(FalsoCamino(habitual, espera))
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            vm.elegirPerfil(PerfilRuta.SINUOSA)
            espera.complete(Unit)
            val previa = vm.uiState.value.vistaPrevia!!
            assertNotNull(previa.habitual)
            assertFalse(previa.habitualElegida)
            assertEquals(PerfilRuta.SINUOSA, previa.perfil)
            vm.elegirHabitual()
            assertEquals(
                rutaHabitual,
                vm.uiState.value.vistaPrevia!!
                    .rutaElegida,
            )
            vm.elegirPerfil(PerfilRuta.MAS_RAPIDA)
            assertFalse(
                vm.uiState.value.vistaPrevia!!
                    .habitualElegida,
            )
        }

    @Test
    fun `si tu camino es la misma ruta que un perfil, ese chip se oculta`() =
        runTest {
            enrutador.camino = base.respuestas.getValue(PerfilRuta.MAS_RAPIDA)
            val vm = crear(FalsoCamino(habitual))
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            val previa = vm.uiState.value.vistaPrevia!!
            assertEquals(listOf(PerfilRuta.EQUILIBRADA, PerfilRuta.SINUOSA), previa.perfilesVisibles)
            assertTrue(previa.habitualElegida)
        }
}
