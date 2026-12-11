package app.trombito.rallycopilot.ui.ajustes

import app.trombito.rallycopilot.domain.ajustes.AjustesConduccion
import app.trombito.rallycopilot.domain.repeticion.RADIO_ZONA_MAX_M
import app.trombito.rallycopilot.domain.repeticion.RADIO_ZONA_MIN_M
import app.trombito.rallycopilot.domain.repeticion.ZonaPrivadaGuardada
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.ui.comun.FalsoRepositorioAjustesConduccion
import app.trombito.rallycopilot.ui.repeticion.FalsoRepositorioZonas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ZonasPrivadasTest {
    private val casa = PuntoGeo(39.5712, 2.6502)
    private val trabajo = PuntoGeo(39.6, 2.7)

    @Before
    fun preparar() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private fun borrador(
        nombre: String = "Casa",
        lat: String = "39,5712",
        lon: String = "2.6502",
        radio: Int = 300,
        id: String? = null,
    ) = BorradorZona(id, nombre, lat, lon, radio)

    // Validación

    @Test
    fun `un borrador correcto da la zona con coordenadas con coma o con punto`() {
        val resultado = validarZona(borrador(), semilla = 9L, id = "abc") as ResultadoZona.Valida
        assertEquals(ZonaPrivadaGuardada("abc", "Casa", 39.5712, 2.6502, 300, 9L), resultado.zona)
    }

    @Test
    fun `sin nombre o con coordenadas imposibles no es valido`() {
        assertEquals(ResultadoZona.Invalida(ErrorZona.NOMBRE), validarZona(borrador(nombre = "  "), 1L))
        assertEquals(ResultadoZona.Invalida(ErrorZona.COORDENADAS), validarZona(borrador(lat = "91"), 1L))
        assertEquals(ResultadoZona.Invalida(ErrorZona.COORDENADAS), validarZona(borrador(lon = "-181"), 1L))
        assertEquals(ResultadoZona.Invalida(ErrorZona.COORDENADAS), validarZona(borrador(lat = "abc"), 1L))
        assertEquals(ResultadoZona.Invalida(ErrorZona.COORDENADAS), validarZona(borrador(lon = ""), 1L))
        assertEquals(ResultadoZona.Invalida(ErrorZona.COORDENADAS), validarZona(borrador(lat = "NaN"), 1L))
    }

    @Test
    fun `el radio se acota a 200-1000 m`() {
        val corto = validarZona(borrador(radio = 10), 1L) as ResultadoZona.Valida
        val largo = validarZona(borrador(radio = 5_000), 1L) as ResultadoZona.Valida
        assertEquals(RADIO_ZONA_MIN_M, corto.zona.radioM)
        assertEquals(RADIO_ZONA_MAX_M, largo.zona.radioM)
    }

    @Test
    fun `editar una zona conserva su id y su semilla secreta`() {
        val existente = ZonaPrivadaGuardada("z1", "Vieja", 39.0, 2.0, 400, semilla = 77L)
        val nueva = borrador(nombre = "Nueva", id = "z1")
        val resultado = validarZona(nueva, semilla = 5L, existente = existente) as ResultadoZona.Valida
        assertEquals("z1", resultado.zona.id)
        assertEquals(77L, resultado.zona.semilla)
        assertEquals("Nueva", resultado.zona.nombre)
    }

    @Test
    fun `la zona del motor lleva el desfase secreto determinista de su semilla`() {
        val zona = ZonaPrivadaGuardada("z", "Casa", 39.5712, 2.6502, 300, semilla = 11L)
        val motor = zona.aMotor()
        assertEquals(zona.aMotor(), motor)
        assertTrue(motor.desfaseM > 0.0)
        assertEquals(300.0, motor.radioM, 0.0)
    }

    // ViewModel

    private fun crear(
        zonas: FalsoRepositorioZonas = FalsoRepositorioZonas(),
        ajustes: AjustesConduccion = AjustesConduccion(casa = casa, trabajo = trabajo),
    ) = ZonasPrivadasViewModel(zonas, FalsoRepositorioAjustesConduccion(ajustes))

    @Test
    fun `casa y trabajo se ofrecen como sugerencia pero no son zonas hasta guardarlas`() =
        runTest {
            val vm = crear()
            vm.uiState.launchIn(backgroundScope)
            advanceUntilIdle()
            assertTrue(
                vm.uiState.value.zonas
                    .isEmpty(),
            )
            val tipos =
                vm.uiState.value.sugerencias
                    .map { it.tipo }
            assertEquals(listOf(TipoSugerencia.CASA, TipoSugerencia.TRABAJO), tipos)
        }

    @Test
    fun `sin casa ni trabajo fijados no hay sugerencias`() =
        runTest {
            val vm = crear(ajustes = AjustesConduccion())
            vm.uiState.launchIn(backgroundScope)
            advanceUntilIdle()
            assertTrue(
                vm.uiState.value.sugerencias
                    .isEmpty(),
            )
        }

    @Test
    fun `guardar una sugerencia crea la zona y la sugerencia desaparece`() =
        runTest {
            val vm = crear()
            vm.uiState.launchIn(backgroundScope)
            val error = vm.onGuardar(BorradorZona(ID_ZONA_CASA, "Casa", "39.5712", "2.6502", 400))
            advanceUntilIdle()
            assertNull(error)
            assertEquals(
                listOf(ID_ZONA_CASA),
                vm.uiState.value.zonas
                    .map { it.id },
            )
            assertEquals(
                listOf(TipoSugerencia.TRABAJO),
                vm.uiState.value.sugerencias
                    .map { it.tipo },
            )
        }

    @Test
    fun `un borrador invalido devuelve el error y no guarda nada`() =
        runTest {
            val vm = crear()
            vm.uiState.launchIn(backgroundScope)
            assertEquals(ErrorZona.NOMBRE, vm.onGuardar(BorradorZona(nombre = "", latitud = "1", longitud = "1")))
            advanceUntilIdle()
            assertTrue(
                vm.uiState.value.zonas
                    .isEmpty(),
            )
        }

    @Test
    fun `borrar quita la zona`() =
        runTest {
            val zona = ZonaPrivadaGuardada("z1", "Casa", 39.5, 2.6)
            val vm = crear(FalsoRepositorioZonas(listOf(zona)))
            vm.uiState.launchIn(backgroundScope)
            advanceUntilIdle()
            assertEquals(1, vm.uiState.value.zonas.size)
            vm.onBorrar("z1")
            advanceUntilIdle()
            assertTrue(
                vm.uiState.value.zonas
                    .isEmpty(),
            )
        }
}
