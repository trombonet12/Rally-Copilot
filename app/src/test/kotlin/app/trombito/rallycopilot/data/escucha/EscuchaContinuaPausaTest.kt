package app.trombito.rallycopilot.data.escucha

import app.trombito.rallycopilot.domain.ajustes.AjustesConduccion
import app.trombito.rallycopilot.domain.escucha.ControlOrdenes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/** La radio del grupo (H47) pide el micrófono: la escucha de «Copiloto» lo suelta y no lo abre hasta devolverlo. */
class EscuchaContinuaPausaTest {
    private val ambito = CoroutineScope(Dispatchers.Default)
    private val abiertos = AtomicInteger()
    private val cerrados = AtomicInteger()
    private val pausa = MutableStateFlow(false)

    @After
    fun cerrar() {
        ambito.cancel()
    }

    private class ReconocedorMudo : Reconocedor {
        override fun aceptar(
            muestras: ShortArray,
            n: Int,
        ) = false

        override fun parcial(): String = ""

        override fun resultado(): String = ""

        override fun fin(): String = ""

        override fun close() = Unit
    }

    private class ControlInerte : ControlOrdenes {
        override val escuchando: StateFlow<Boolean> = MutableStateFlow(false)

        override fun tienePermiso(): Boolean = true

        override fun escucharOrden() = Unit
    }

    /** Micrófono que da silencio sin parar (con un poco de espera, como uno real) y cuenta aperturas y cierres. */
    private val microfono =
        FabricaAudio {
            abiertos.incrementAndGet()
            object : FuenteAudio {
                override fun leer(buffer: ShortArray): Int {
                    Thread.sleep(PASO_LECTURA_MS)
                    buffer.fill(0)
                    return buffer.size
                }

                override fun close() {
                    cerrados.incrementAndGet()
                }
            }
        }

    private fun arrancar() {
        val continua =
            EscuchaContinua(
                audio = microfono,
                reconocedores = { ReconocedorMudo() },
                permiso = { true },
                ajustes = flowOf(AjustesConduccion(activarConCopiloto = true)),
                control = ControlInerte(),
                dispatcher = Dispatchers.IO,
                pausa = pausa,
            )
        ambito.launch { continua.correr() }
    }

    private fun esperar(condicion: () -> Boolean): Boolean {
        val limite = System.nanoTime() + ESPERA_MAX_NS
        while (System.nanoTime() < limite) {
            if (condicion()) return true
            Thread.sleep(PASO_ESPERA_MS)
        }
        return condicion()
    }

    @Test
    fun `con el microfono reservado no se abre y al devolverlo vuelve`() {
        pausa.value = true
        arrancar()
        Thread.sleep(ESPERA_SIN_ABRIR_MS)
        assertEquals("pausada: ni se abre", 0, abiertos.get())
        pausa.value = false
        assertTrue("al devolverlo se abre", esperar { abiertos.get() == 1 })
    }

    @Test
    fun `si la radio lo pide con la escucha abierta, la escucha lo suelta enseguida`() {
        arrancar()
        assertTrue(esperar { abiertos.get() == 1 })
        pausa.value = true
        assertTrue("se cierra al pausar", esperar { cerrados.get() == 1 })
        Thread.sleep(ESPERA_SIN_ABRIR_MS)
        assertEquals("no se reabre mientras dure la reserva", 1, abiertos.get())
        assertFalse(cerrados.get() > 1)
        pausa.value = false
        assertTrue("se reabre al devolverlo", esperar { abiertos.get() == 2 })
    }

    private companion object {
        const val PASO_LECTURA_MS = 10L
        const val PASO_ESPERA_MS = 20L
        const val ESPERA_SIN_ABRIR_MS = 400L
        const val ESPERA_MAX_NS = 5_000_000_000L
    }
}
