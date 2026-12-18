package app.trombito.rallycopilot.ui.navegacion.notas

import app.trombito.rallycopilot.motor.notas.Direccion
import app.trombito.rallycopilot.motor.notas.Modificador
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** La tarjeta solo escribe la curva: la distancia a la siguiente nota ya solo se canta por voz. */
class TextoNotaTest {
    @Test
    fun `la distancia a la siguiente nota no se escribe`() {
        val texto = textoNota(deNota(nota(6, siguienteM = 100)), false)
        assertEquals("DERECHA 6", texto.text)
        assertTrue(texto.spanStyles.isEmpty())
    }

    @Test
    fun `sin distancia a la siguiente el texto es el mismo`() {
        assertEquals("DERECHA 3", textoNota(deNota(nota(3)), false).text)
    }

    @Test
    fun `nunca se abrevia, ni izquierda ni derecha ni horquilla ni muy cerrada`() {
        val izquierda = deNota(nota(2, direccion = Direccion.IZQUIERDA, siguienteM = 30))
        assertEquals("IZQUIERDA 2", textoNota(izquierda, false).text)
        val muyCerrada = deNota(nota(1, direccion = Direccion.IZQUIERDA))
        assertEquals("IZQUIERDA MUY CERRADA", textoNota(muyCerrada, true).text)
        val horquilla = deNota(nota(null, direccion = Direccion.DERECHA, modificadores = setOf(Modificador.MUY_LARGA)))
        assertEquals("HORQUILLA DERECHA MUY LARGA", textoNota(horquilla, false).text)
    }

    @Test
    fun `ninguna nota posible lleva abreviaturas`() {
        elementosPosiblesDeNota().forEach { (elemento, simplificada) ->
            val texto = textoNota(elemento, simplificada).text
            assertTrue(texto, !Regex("""(IZQ|DER|HORQ)|\.""").containsMatchIn(texto))
        }
    }
}
