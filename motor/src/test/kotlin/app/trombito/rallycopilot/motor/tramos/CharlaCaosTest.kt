package app.trombito.rallycopilot.motor.tramos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CharlaCaosTest {
    @Test
    fun `hay al menos treinta frases variadas y cortas`() {
        val frases = FrasesCaos.todas
        assertTrue(frases.size >= 30)
        assertEquals(frases.size, frases.toSet().size)
        assertTrue(frases.all { it.isNotBlank() && it.length <= 32 })
        assertTrue(frases.containsAll(listOf("¡Hey!", "¡Hola, qué tal!", "¡Que te pillo!", "¡Pita, pita!")))
        assertTrue(frases.contains("¡Yo voy primero!"))
    }

    @Test
    fun `la duracion es corta y con tope`() {
        assertEquals(BASE_CAOS_MS + POR_CARACTER_CAOS_MS * 5, duracionCaosMs("¡Hey!"))
        assertEquals(TOPE_CAOS_MS, duracionCaosMs("x".repeat(500)))
        assertTrue(duracionCaosMs("¡Hey!") < BASE_CHARLA_MS)
    }

    @Test
    fun `nunca se queda el mapa en silencio`() {
        val charla = CharlaCaos(Random(3), probabilidad = 0.0)
        var ahora = 0L
        repeat(50) {
            assertTrue(charla.turno(ahora, 4).isNotEmpty())
            ahora += 600L
        }
    }

    @Test
    fun `sin fantasmas no habla nadie`() {
        assertTrue(CharlaCaos(Random(1)).turno(0L, 0).isEmpty())
    }

    @Test
    fun `con probabilidad total hablan todos a la vez con frases distintas`() {
        val charla = CharlaCaos(Random(7), probabilidad = 1.0)
        val dichos = charla.turno(0L, 6)
        assertEquals((0 until 6).toList(), dichos.map { it.indice })
        assertEquals(6, dichos.map { it.texto }.toSet().size)
        assertTrue(dichos.all { it.texto in FrasesCaos.todas })
    }

    @Test
    fun `un bocadillo a la vista no se cambia hasta que acaba`() {
        val charla = CharlaCaos(Random(5), probabilidad = 1.0)
        val primero = charla.turno(0L, 3)
        val enseguida = charla.turno(100L, 3)
        assertEquals(primero, enseguida)
        val fin = primero.maxOf { it.hastaMs }
        val despues = charla.turno(fin + 1L, 3)
        assertTrue(despues.all { it.hastaMs > fin })
    }

    @Test
    fun `un fantasma no repite su frase anterior`() {
        val charla = CharlaCaos(Random(11), probabilidad = 1.0)
        var anterior: String? = null
        var ahora = 0L
        repeat(60) {
            val dicho = charla.turno(ahora, 1).single()
            assertFalse(dicho.texto == anterior)
            anterior = dicho.texto
            ahora = dicho.hastaMs
        }
    }

    @Test
    fun `solo hablan los fantasmas que quedan`() {
        val charla = CharlaCaos(Random(2), probabilidad = 1.0)
        assertEquals(5, charla.turno(0L, 5).size)
        assertTrue(charla.turno(10L, 2).all { it.indice < 2 })
    }

    @Test
    fun `reiniciar olvida lo dicho`() {
        val charla = CharlaCaos(Random(2), probabilidad = 1.0)
        charla.turno(0L, 3)
        charla.reiniciar()
        val dichos = charla.turno(10L, 3)
        assertEquals(3, dichos.size)
        assertTrue(dichos.all { it.hastaMs >= 10L + BASE_CAOS_MS })
    }
}
