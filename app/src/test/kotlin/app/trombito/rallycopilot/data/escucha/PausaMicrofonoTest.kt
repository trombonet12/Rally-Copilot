package app.trombito.rallycopilot.data.escucha

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PausaMicrofonoTest {
    @Test
    fun `reservar pausa la escucha y espera el margen a que suelte el micrófono`() =
        runTest {
            val pausa = PausaMicrofono(margenMs = 250)
            assertFalse(pausa.pausada.first())
            val reserva = async { pausa.reservar() }
            runCurrent()
            assertTrue("la escucha ya sabe que tiene que soltarlo", pausa.pausada.first())
            advanceTimeBy(249)
            runCurrent()
            assertFalse("aún no ha pasado el margen", reserva.isCompleted)
            advanceTimeBy(2)
            runCurrent()
            assertTrue(reserva.isCompleted)
            reserva.await().close()
            assertFalse(pausa.pausada.first())
        }

    @Test
    fun `varias reservas a la vez mantienen la pausa hasta que se cierra la ultima`() =
        runTest {
            val pausa = PausaMicrofono(margenMs = 0)
            val a = pausa.reservar()
            val b = pausa.reservar()
            a.close()
            assertTrue(pausa.pausada.first())
            b.close()
            assertFalse(pausa.pausada.first())
        }

    @Test
    fun `cerrar dos veces la misma reserva no devuelve el micrófono de otra`() =
        runTest {
            val pausa = PausaMicrofono(margenMs = 0)
            val a = pausa.reservar()
            val b = pausa.reservar()
            a.close()
            a.close()
            assertTrue("sigue la reserva de b", pausa.pausada.first())
            b.close()
            assertFalse(pausa.pausada.first())
        }

    @Test
    fun `si se cancela mientras espera el margen, la reserva no se queda colgada`() =
        runTest {
            val pausa = PausaMicrofono(margenMs = 250)
            val reserva = launch { pausa.reservar() }
            runCurrent()
            assertTrue(pausa.pausada.first())
            reserva.cancelAndJoin()
            assertFalse(pausa.pausada.first())
        }

    @Test
    fun `la escucha ve cada cambio una sola vez`() =
        runTest(UnconfinedTestDispatcher()) {
            val pausa = PausaMicrofono(margenMs = 0)
            val vistos = mutableListOf<Boolean>()
            val trabajo = launch { pausa.pausada.toList(vistos) }
            val a = pausa.reservar()
            val b = pausa.reservar()
            b.close()
            a.close()
            trabajo.cancelAndJoin()
            assertEquals(listOf(false, true, false), vistos)
        }
}
