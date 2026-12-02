package app.trombito.rallycopilot.data.escucha

import app.trombito.rallycopilot.domain.comunidad.EstadoRadio
import app.trombito.rallycopilot.domain.comunidad.RadioGrupo
import app.trombito.rallycopilot.domain.escucha.ResultadoEscucha
import app.trombito.rallycopilot.motor.edicion.InterpreteOrdenes
import app.trombito.rallycopilot.motor.edicion.Orden
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** «Copiloto, radio» (H47): graba una nota para el grupo si hay salida; si no, lo dice. */
class EjecutorOrdenesRadioTest {
    private class RadioFalsa(
        disponible: Boolean,
        private val resultado: Boolean = true,
    ) : RadioGrupo {
        private val flujo = MutableStateFlow(EstadoRadio(disponible = disponible))
        override val estado: StateFlow<EstadoRadio> = flujo
        var grabadasPorVoz = 0

        override fun arrancar() = Unit

        override fun empezarAGrabar() = Unit

        override fun terminarDeGrabar() = Unit

        override suspend fun grabarPorVoz(): Boolean {
            grabadasPorVoz++
            return resultado
        }

        override fun cancelarGrabacion() = Unit
    }

    private val ambito = CoroutineScope(Dispatchers.Default)

    private suspend fun BancoOrdenes.decirRadio() = ejecutor.ejecutar(ResultadoEscucha.Entendido(Orden.Radio, "radio"))

    @Test
    fun `la frase radio es la orden de la radio del grupo`() {
        assertEquals(Orden.Radio, InterpreteOrdenes.interpretar("radio"))
        assertEquals(Orden.Radio, InterpreteOrdenes.interpretar("copiloto radio"))
    }

    @Test
    fun `con salida en grupo graba y envia la nota y el copiloto no dice nada`() =
        runBlocking {
            val radio = RadioFalsa(disponible = true)
            val banco = BancoOrdenes(ambito, radio = radio)

            val respuesta = banco.decirRadio()

            assertEquals(1, radio.grabadasPorVoz)
            assertNull(respuesta)
            assertEquals(emptyList<String>(), banco.locutor.dichas.toList())
        }

    @Test
    fun `sin salida en grupo lo dice y no graba`() =
        runBlocking {
            val radio = RadioFalsa(disponible = false)
            val banco = BancoOrdenes(ambito, radio = radio)

            banco.decirRadio()

            assertEquals(0, radio.grabadasPorVoz)
            assertEquals(listOf(EjecutorOrdenes.SIN_SALIDA_EN_GRUPO), banco.locutor.dichas.toList())
        }

    @Test
    fun `sin radio la orden no hace nada`() =
        runBlocking {
            val banco = BancoOrdenes(ambito)

            val respuesta = banco.decirRadio()

            assertNull(respuesta)
            assertEquals(emptyList<String>(), banco.locutor.dichas.toList())
        }
}
