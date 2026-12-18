package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.tramos.FuentePasadasCaos
import app.trombito.rallycopilot.domain.tramos.PasadasDeTramo
import app.trombito.rallycopilot.domain.tramos.ProveedorCrono
import app.trombito.rallycopilot.domain.tramos.ResultadoCrono
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.domain.tramos.TramoCronometrado
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.CharlaCaos
import app.trombito.rallycopilot.motor.tramos.FrasesCaos
import app.trombito.rallycopilot.motor.tramos.MarcaTiempo
import app.trombito.rallycopilot.motor.tramos.Pasada
import app.trombito.rallycopilot.motor.tramos.Tramo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.random.Random

private class CronoFalso : ProveedorCrono {
    val estado = MutableStateFlow<CronoEnCurso?>(null)
    override val crono: StateFlow<CronoEnCurso?> = estado
}

private class PasadasFalsas(
    var respuesta: PasadasDeTramo?,
) : FuentePasadasCaos {
    var pedidos = mutableListOf<Pair<String, Int>>()

    override suspend fun de(
        tramoId: String,
        maximo: Int,
    ): PasadasDeTramo? {
        pedidos += tramoId to maximo
        return respuesta
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ModoCaosViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val crono = CronoFalso()
    private val tramo = Tramo("t1", listOf(PuntoGeo(39.70, 2.90), PuntoGeo(39.71, 2.90)), 1_112.0)
    private val fuente = PasadasFalsas(PasadasDeTramo(tramo, pasadas(3)))
    private lateinit var viewModel: ModoCaosViewModel
    private val eventos = mutableListOf<EventoCaos>()
    private lateinit var recolector: Job

    private fun pasadas(cuantas: Int) =
        (0 until cuantas).map { i ->
            val total = 60_000L + i * 5_000L
            Pasada("t1", listOf(MarcaTiempo(0.0, 0L), MarcaTiempo(1_100.0, total)), total)
        }

    @Before
    fun preparar() {
        Dispatchers.setMain(dispatcher)
        viewModel =
            ModoCaosViewModel(
                crono,
                fuente,
                CharlaCaos(Random(1)),
                { dispatcher.scheduler.currentTime },
                calculo = dispatcher,
            )
        recolector = CoroutineScope(dispatcher).launch { viewModel.eventos.collect { eventos += it } }
    }

    @After
    fun limpiar() {
        recolector.cancel()
        Dispatchers.resetMain()
    }

    private fun cronoEn(
        tiempoMs: Long = 30_000L,
        id: String = "t1",
    ) = CronoEnCurso(
        tramo = TramoCronometrado(id, null, 1_112.0, 1_102.0, emptyList(), emptyList()),
        transcurridoMs = tiempoMs,
        actualizadoEnMs = 1L,
        hayMejorPasada = true,
    )

    private fun cincoToques() = repeat(5) { viewModel.alTocarPuck() }

    @Test
    fun `al principio el caos esta apagado`() {
        assertFalse(viewModel.estado.value.activo)
        assertTrue(
            viewModel.estado.value.fantasmas
                .isEmpty(),
        )
    }

    @Test
    fun `cuatro toques no lo activan`() {
        crono.estado.value = cronoEn()
        repeat(4) { viewModel.alTocarPuck() }
        assertFalse(viewModel.estado.value.activo)
        assertTrue(eventos.isEmpty())
    }

    @Test
    fun `cinco toques rapidos lo activan con un fantasma por pasada numerado y con su color`() {
        crono.estado.value = cronoEn()
        cincoToques()
        val estado = viewModel.estado.value
        assertTrue(estado.activo)
        assertEquals(listOf(1, 2, 3), estado.fantasmas.map { numeroCaos(it) })
        assertEquals(listOf(colorCaos(1), colorCaos(2), colorCaos(3)), estado.fantasmas.map { it.amigo?.color })
        assertTrue(estado.fantasmas.all { it.tipo == TipoFantasma.AMIGO })
        assertEquals(listOf(EventoCaos.ACTIVADO), eventos)
        assertEquals("t1" to MAX_FANTASMAS_CAOS, fuente.pedidos.single())
    }

    @Test
    fun `la pasada mas rapida va mas adelantada que la mas lenta`() {
        crono.estado.value = cronoEn(tiempoMs = 30_000L)
        cincoToques()
        val distancias =
            viewModel.estado.value.fantasmas
                .map { it.posicion.distanciaM }
        assertEquals(distancias.sortedDescending(), distancias)
        assertTrue(distancias.first() > distancias.last())
    }

    @Test
    fun `los fantasmas siguen al cronometro`() {
        crono.estado.value = cronoEn(tiempoMs = 20_000L)
        cincoToques()
        val antes =
            viewModel.estado.value.fantasmas
                .first()
                .posicion.distanciaM
        crono.estado.value = cronoEn(tiempoMs = 40_000L)
        assertTrue(
            viewModel.estado.value.fantasmas
                .first()
                .posicion.distanciaM > antes,
        )
    }

    @Test
    fun `habla un coro de bocadillos con las frases del caos`() {
        crono.estado.value = cronoEn()
        cincoToques()
        val coro =
            viewModel.estado.value.charla
                ?.coro
                .orEmpty()
        assertTrue(coro.isNotEmpty())
        assertTrue(coro.all { it.texto in FrasesCaos.todas && it.numero in 1..3 })
        assertEquals(coro.size, coro.map { it.numero }.toSet().size)
    }

    @Test
    fun `la charla se renueva con el tiempo sin parar`() {
        crono.estado.value = cronoEn()
        cincoToques()
        val vistos = mutableSetOf<Set<ParlaCaos>>()
        repeat(20) {
            vistos +=
                viewModel.estado.value.charla
                    ?.coro
                    .orEmpty()
                    .toSet()
            dispatcher.scheduler.advanceTimeBy(PERIODO_CHARLA_CAOS_MS)
            dispatcher.scheduler.runCurrent()
            assertNotNull(viewModel.estado.value.charla)
        }
        assertTrue(vistos.size > 3)
    }

    @Test
    fun `otros cinco toques lo apagan`() {
        crono.estado.value = cronoEn()
        cincoToques()
        assertTrue(viewModel.estado.value.activo)
        dispatcher.scheduler.advanceTimeBy(3_000L)
        cincoToques()
        assertFalse(viewModel.estado.value.activo)
        assertTrue(
            viewModel.estado.value.fantasmas
                .isEmpty(),
        )
        assertNull(viewModel.estado.value.charla)
        assertEquals(listOf(EventoCaos.ACTIVADO, EventoCaos.DESACTIVADO), eventos)
    }

    @Test
    fun `apagado deja de hablar`() {
        crono.estado.value = cronoEn()
        cincoToques()
        dispatcher.scheduler.advanceTimeBy(3_000L)
        cincoToques()
        dispatcher.scheduler.advanceTimeBy(10_000L)
        assertNull(viewModel.estado.value.charla)
    }

    @Test
    fun `se apaga solo al cruzar la meta`() {
        crono.estado.value = cronoEn()
        cincoToques()
        crono.estado.value = cronoEn().copy(resultado = ResultadoCrono(60_000L, -300L, true, 60_300L))
        assertFalse(viewModel.estado.value.activo)
    }

    @Test
    fun `se apaga solo al cambiar de tramo o al acabar la conduccion`() {
        crono.estado.value = cronoEn()
        cincoToques()
        crono.estado.value = cronoEn(id = "otro")
        assertFalse(viewModel.estado.value.activo)
        crono.estado.value = cronoEn()
        dispatcher.scheduler.advanceTimeBy(3_000L)
        cincoToques()
        assertTrue(viewModel.estado.value.activo)
        crono.estado.value = null
        assertFalse(viewModel.estado.value.activo)
    }

    @Test
    fun `sin tramo vivo avisa de que no hay pasadas`() {
        cincoToques()
        assertFalse(viewModel.estado.value.activo)
        assertEquals(listOf(EventoCaos.SIN_PASADAS), eventos)
        assertTrue(fuente.pedidos.isEmpty())
    }

    @Test
    fun `sin pasadas guardadas avisa y no se activa`() {
        fuente.respuesta = null
        crono.estado.value = cronoEn()
        cincoToques()
        assertFalse(viewModel.estado.value.activo)
        assertEquals(listOf(EventoCaos.SIN_PASADAS), eventos)
    }

    @Test
    fun `se pueden volver a dar cinco toques tras un aviso`() {
        crono.estado.value = null
        cincoToques()
        crono.estado.value = cronoEn()
        cincoToques()
        assertTrue(viewModel.estado.value.activo)
    }

    @Test
    fun `con mas pasadas que el tope solo salen doce`() {
        fuente.respuesta = PasadasDeTramo(tramo, pasadas(20))
        crono.estado.value = cronoEn()
        cincoToques()
        assertEquals(MAX_FANTASMAS_CAOS, viewModel.estado.value.fantasmas.size)
        assertEquals(
            (1..MAX_FANTASMAS_CAOS).toList(),
            viewModel.estado.value.fantasmas
                .map { numeroCaos(it) },
        )
    }
}
