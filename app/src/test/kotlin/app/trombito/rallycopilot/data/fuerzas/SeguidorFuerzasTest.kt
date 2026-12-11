package app.trombito.rallycopilot.data.fuerzas

import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.ubicacion.PosicionEstimada
import app.trombito.rallycopilot.motor.fuerzas.TipoPicoG
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.velocidad.Fijacion
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SeguidorFuerzasTest {
    private val estado = MutableStateFlow<EstadoNavegacion>(EstadoNavegacion.Inactiva)
    private val posiciones = MutableSharedFlow<PosicionEstimada>()
    private var limite: Int? = null

    private fun posicion(
        tiempoMs: Long,
        velocidadMs: Double,
        precision: Double = 5.0,
        rumbo: Double = 90.0,
    ) = PosicionEstimada(
        Fijacion(PuntoGeo(39.6, 2.9), tiempoMs, velocidadMs, rumbo, precision),
        velocidadMs,
        rumbo,
    )

    private fun libre() = EstadoNavegacion.Libre(desdeMs = 0, distanciaM = 0.0)

    @Test
    fun `fuera de la conduccion no publica fuerza`() =
        runTest(UnconfinedTestDispatcher()) {
            val seguidor = SeguidorFuerzas(estado, { posiciones }, { limite }, backgroundScope)

            posiciones.emit(posicion(1_000, 20.0))
            posiciones.emit(posicion(2_000, 10.0))

            assertNull(seguidor.actual.value)
        }

    @Test
    fun `conduciendo publica la fuerza de cada fijacion y la borra al terminar`() =
        runTest(UnconfinedTestDispatcher()) {
            val seguidor = SeguidorFuerzas(estado, { posiciones }, { limite }, backgroundScope)
            estado.value = libre()

            posiciones.emit(posicion(1_000, 20.0))
            assertNull(seguidor.actual.value) // la primera solo da referencia
            posiciones.emit(posicion(2_000, 15.0))
            val frenada = checkNotNull(seguidor.actual.value)
            assertTrue(frenada.longitudinalG < -0.4f)
            assertEquals(2_000L, frenada.instanteMs)

            estado.value = EstadoNavegacion.Inactiva
            advanceUntilIdle()

            assertNull(seguidor.actual.value)
        }

    @Test
    fun `las fijaciones imprecisas no cuentan`() =
        runTest(UnconfinedTestDispatcher()) {
            val seguidor = SeguidorFuerzas(estado, { posiciones }, { limite }, backgroundScope)
            estado.value = libre()

            posiciones.emit(posicion(1_000, 20.0, precision = 80.0))
            posiciones.emit(posicion(2_000, 10.0, precision = 80.0))

            assertNull(seguidor.actual.value)
        }

    @Test
    fun `el viaje abierto acumula estilo con el limite del momento`() =
        runTest(UnconfinedTestDispatcher()) {
            val seguidor = SeguidorFuerzas(estado, { posiciones }, { limite }, backgroundScope)
            estado.value = libre()
            seguidor.abrirViaje(7)
            limite = 50

            posiciones.emit(posicion(1_000, 20.0)) // 72 km/h con límite 50
            posiciones.emit(posicion(2_000, 20.0))
            posiciones.emit(posicion(3_000, 14.0)) // frenada fuerte
            posiciones.emit(posicion(4_000, 14.0))
            posiciones.emit(posicion(5_000, 14.0))

            val resumen = checkNotNull(seguidor.cerrarViaje(7))
            assertEquals(4.0, resumen.segundos, 1e-9)
            assertEquals(1, resumen.frenadasBruscas)
            assertEquals(4.0, resumen.segundosConLimite, 1e-9)
            // 72 km/h supera 50 + 5; los 50,4 km/h de después, no.
            assertEquals(1.0, resumen.segundosSobreLimite, 1e-9)
            assertTrue(resumen.maxFrenadaG > 0.3f)
        }

    @Test
    fun `cerrar otro viaje o dos veces no devuelve nada`() =
        runTest(UnconfinedTestDispatcher()) {
            val seguidor = SeguidorFuerzas(estado, { posiciones }, { limite }, backgroundScope)
            seguidor.abrirViaje(1)

            assertNull(seguidor.cerrarViaje(2))
            assertNotNull(seguidor.cerrarViaje(1))
            assertNull(seguidor.cerrarViaje(1))
        }

    @Test
    fun `sin viaje abierto la conduccion no acumula`() =
        runTest(UnconfinedTestDispatcher()) {
            val seguidor = SeguidorFuerzas(estado, { posiciones }, { limite }, backgroundScope)
            estado.value = libre()

            posiciones.emit(posicion(1_000, 20.0))
            posiciones.emit(posicion(2_000, 10.0))

            assertNull(seguidor.cerrarViaje(1))
        }

    @Test
    fun `el viaje acumula la rosa y los picos con la posicion de la fijacion`() =
        runTest(UnconfinedTestDispatcher()) {
            val seguidor = SeguidorFuerzas(estado, { posiciones }, { limite }, backgroundScope)
            estado.value = libre()
            seguidor.abrirViaje(3)

            posiciones.emit(posicion(1_000, 20.0))
            posiciones.emit(posicion(2_000, 20.0))
            posiciones.emit(posicion(3_000, 14.0)) // frenada fuerte
            posiciones.emit(posicion(4_000, 14.0))

            val resumen = checkNotNull(seguidor.cerrarViaje(3))
            assertTrue(resumen.rosa.total() > 0.0)
            val pico = resumen.picos.first()
            assertEquals(TipoPicoG.FRENADA, pico.tipo)
            assertEquals(39.6, pico.lat, 1e-9)
            assertEquals(2.9, pico.lon, 1e-9)
        }

    @Test
    fun `abrir un viaje reinicia el calculo de fuerzas`() =
        runTest(UnconfinedTestDispatcher()) {
            val seguidor = SeguidorFuerzas(estado, { posiciones }, { limite }, backgroundScope)
            estado.value = libre()
            seguidor.abrirViaje(1)
            posiciones.emit(posicion(1_000, 20.0))
            posiciones.emit(posicion(2_000, 20.0))
            assertNotNull(seguidor.actual.value)
            seguidor.cerrarViaje(1)

            seguidor.abrirViaje(2)
            // Sin reinicio, 20 -> 12 m/s en 1 s (0,8 g) contaria como frenada brusca; con reinicio solo es referencia.
            posiciones.emit(posicion(3_000, 12.0))
            posiciones.emit(posicion(4_000, 12.0))

            val resumen = checkNotNull(seguidor.cerrarViaje(2))
            assertEquals(0, resumen.frenadasBruscas)
            assertEquals(0f, resumen.maxFrenadaG, 1e-6f)
            assertEquals(1.0, resumen.segundos, 1e-9)
        }
}
