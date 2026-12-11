package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.domain.ruta.ProveedorTrazasHabituales
import app.trombito.rallycopilot.domain.vias.ProveedorExploracionVisual
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.ExploracionVisual
import app.trombito.rallycopilot.motor.vias.IndiceVias
import app.trombito.rallycopilot.motor.vias.SentidoUnico
import app.trombito.rallycopilot.motor.vias.Via
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.cos

/** La máquina de estados de la animación «buscando camino»: cuándo se enseña, qué se enseña y cuándo se limpia. */
@OptIn(ExperimentalCoroutinesApi::class)
class ExploracionViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private var llamadas = 0
    private var ahoraMs = 0L

    // Sin vías instaladas: la animación se queda solo con las candidatas (que es lo que se comprueba aquí).
    private val sinVias =
        ProveedorExploracionVisual {
            llamadas++
            null
        }

    private val origen = PuntoGeo(39.60, 2.90)
    private val destino = PuntoGeo(39.70, 3.00)
    private val candidatas =
        listOf(
            CandidataExploracion("MAS_RAPIDA", TipoCandidata.RAPIDA, listOf(origen, destino)),
            CandidataExploracion("MAS_CURVAS", TipoCandidata.VARIANTE, listOf(origen, destino)),
        )

    @Before
    fun preparar() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private val activada = MutableStateFlow(true)
    private var consultasDeTrazas = 0
    private val sinTrazas =
        ProveedorTrazasHabituales {
            consultasDeTrazas++
            emptyList()
        }

    private fun crear(exploraciones: ProveedorExploracionVisual = sinVias) =
        ExploracionViewModel(exploraciones, sinTrazas, activada, dispatcher) { ahoraMs }

    private val metrosPorGradoLon = 111_194.9 * cos(Math.toRadians(39.6))

    private fun alEste(metros: Double) = PuntoGeo(39.60, 2.90 + metros / metrosPorGradoLon)

    /** Tres vias de 1 km seguidas hacia el este desde [origen]: una red conectada y util (se crea una vez). */
    private val redEste =
        ExploracionVisual(
            IndiceVias(
                (0..2).map { i ->
                    val desde = i * 1_000.0
                    val puntos = listOf(alEste(desde), alEste(desde + 500.0), alEste(desde + 1_000.0))
                    Via(i + 1L, "secondary", null, null, null, SentidoUnico.NO, "MA-1", null, puntos)
                },
            ),
        )
    private val conVias =
        ProveedorExploracionVisual {
            llamadas++
            redEste
        }

    private fun calculando() = SituacionBusqueda(calculando = true, origen = origen, destino = destino)

    private fun conRutas(elegida: String? = "MAS_RAPIDA") =
        SituacionBusqueda(origen = origen, destino = destino, candidatas = candidatas, elegida = elegida)

    @Test
    fun `al empezar a calcular se publica de inmediato la busqueda en curso`() =
        runTest(dispatcher) {
            val vm = crear()
            vm.alCambiar(calculando())
            assertTrue(vm.entrada.value.calculando)
            assertTrue(
                vm.entrada.value.candidatas
                    .isEmpty(),
            )
        }

    @Test
    fun `al llegar las rutas se enseñan las candidatas con la elegida y luego se limpia`() =
        runTest(dispatcher) {
            val vm = crear()
            vm.alCambiar(calculando())
            runCurrent()
            vm.alCambiar(conRutas())

            val entrada = vm.entrada.value
            assertEquals(false, entrada.calculando)
            assertEquals(candidatas, entrada.candidatas)
            assertEquals("MAS_RAPIDA", entrada.elegida)

            advanceTimeBy(LIMPIEZA_TRAS_CANDIDATAS_MS - 1)
            assertEquals(candidatas, vm.entrada.value.candidatas)
            advanceTimeBy(2)
            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)
        }

    @Test
    fun `un calculo que acaba sin rutas deja la animacion vacia al instante`() =
        runTest(dispatcher) {
            val vm = crear()
            vm.alCambiar(calculando())
            vm.alCambiar(SituacionBusqueda(origen = origen, destino = destino))
            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)
        }

    @Test
    fun `con las rutas a la vista un cambio de elegida se refleja sin reiniciar`() =
        runTest(dispatcher) {
            val vm = crear()
            vm.alCambiar(calculando())
            vm.alCambiar(conRutas("MAS_RAPIDA"))
            vm.alCambiar(conRutas("MAS_CURVAS"))
            assertEquals("MAS_CURVAS", vm.entrada.value.elegida)
            assertEquals(candidatas, vm.entrada.value.candidatas)
        }

    @Test
    fun `un recalculo con las rutas a la vista empieza otra busqueda`() =
        runTest(dispatcher) {
            val vm = crear()
            vm.alCambiar(calculando())
            vm.alCambiar(conRutas())
            vm.alCambiar(calculando())
            assertTrue(vm.entrada.value.calculando)
            assertTrue(
                vm.entrada.value.candidatas
                    .isEmpty(),
            )
        }

    @Test
    fun `en libre el camino probable se calcula como mucho una vez por segundo`() =
        runTest(dispatcher) {
            val vm = crear()
            val libre = SituacionBusqueda(origen = origen, libre = true, rumbo = 90.0)
            vm.alCambiar(libre)
            runCurrent()
            assertEquals(1, llamadas)

            ahoraMs += PERIODO_CAMINO_PROBABLE_MS - 1
            vm.alCambiar(libre)
            runCurrent()
            assertEquals(1, llamadas)

            ahoraMs += 1
            vm.alCambiar(libre)
            runCurrent()
            assertEquals(2, llamadas)
        }

    @Test
    fun `en libre sin rumbo no se calcula nada y sin buscar ni libre queda vacia`() =
        runTest(dispatcher) {
            val vm = crear()
            vm.alCambiar(SituacionBusqueda(origen = origen, libre = true, rumbo = null))
            runCurrent()
            assertEquals(0, llamadas)
            vm.alCambiar(SituacionBusqueda())
            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)
        }

    @Test
    fun `con el ajuste apagado no se calcula nada y la animacion queda vacia`() =
        runTest(dispatcher) {
            activada.value = false
            val vm = crear()
            runCurrent()
            vm.alCambiar(calculando())
            vm.alCambiar(SituacionBusqueda(origen = origen, libre = true, rumbo = 90.0, velocidadMs = 15.0))
            runCurrent()
            assertEquals(0, llamadas)
            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)
        }

    @Test
    fun `apagar el ajuste a mitad limpia lo que se enseñaba`() =
        runTest(dispatcher) {
            val vm = crear()
            runCurrent()
            vm.alCambiar(calculando())
            assertTrue(vm.entrada.value.calculando)
            activada.value = false
            runCurrent()
            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)
        }

    @Test
    fun `en libre con el coche casi parado no se predice el camino`() =
        runTest(dispatcher) {
            val vm = crear()
            vm.alCambiar(SituacionBusqueda(origen = origen, libre = true, rumbo = 90.0, velocidadMs = 0.5))
            runCurrent()
            assertEquals(0, llamadas)
            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)
        }

    @Test
    fun `la busqueda publica los segmentos de las vias cuando se calculan`() =
        runTest(dispatcher) {
            val vm = crear(conVias)
            vm.alCambiar(SituacionBusqueda(calculando = true, origen = alEste(0.0), destino = alEste(2_900.0)))
            assertTrue(
                vm.entrada.value.segmentos
                    .isEmpty(),
            )
            runCurrent()
            assertTrue(vm.entrada.value.calculando)
            assertTrue(
                vm.entrada.value.segmentos
                    .isNotEmpty(),
            )
        }

    @Test
    fun `unas rutas que llegan antes de acabar la busqueda la descartan`() =
        runTest(dispatcher) {
            val vm = crear(conVias)
            vm.alCambiar(SituacionBusqueda(calculando = true, origen = alEste(0.0), destino = alEste(2_900.0)))
            vm.alCambiar(conRutas())
            runCurrent()
            assertFalse(vm.entrada.value.calculando)
            assertTrue(
                vm.entrada.value.segmentos
                    .isEmpty(),
            )
        }

    @Test
    fun `en libre el camino probable sigue la via por delante y consulta las trazas`() =
        runTest(dispatcher) {
            val vm = crear(conVias)
            vm.alCambiar(SituacionBusqueda(origen = alEste(1_500.0), libre = true, rumbo = 90.0, velocidadMs = 15.0))
            runCurrent()
            val camino = vm.entrada.value.caminoProbable
            assertTrue(camino.size >= 2)
            assertEquals(1_500.0, camino.first().distanciaA(camino.last()), 30.0)
            assertEquals(1, consultasDeTrazas)
        }
}
