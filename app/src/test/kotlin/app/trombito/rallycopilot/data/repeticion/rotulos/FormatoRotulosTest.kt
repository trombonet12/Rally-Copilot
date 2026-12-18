package app.trombito.rallycopilot.data.repeticion.rotulos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

private const val TOL = 1e-6

/** Formato de cifras (búfer sin `String`) y perfil de altitud: lógica pura de los rótulos. */
class FormatoRotulosTest {
    private val b = BufferTexto()

    private fun tiempo(
        ms: Long,
        decimas: Boolean = true,
    ) = b.limpiar().tiempo(ms, decimas).toString()

    @Test
    fun `el crono da minutos, segundos y decimas truncadas con coma`() {
        assertEquals("00:00,0", tiempo(0))
        assertEquals("00:05,3", tiempo(5_399))
        assertEquals("06:42,3", tiempo(402_350))
        assertEquals("06:42", tiempo(402_350, decimas = false))
    }

    @Test
    fun `el crono pasada la hora lleva horas y el valor negativo se queda en cero`() {
        assertEquals("1:00:00,0", tiempo(3_600_000))
        assertEquals("1:59:59,9", tiempo(7_199_999))
        assertEquals("00:00,0", tiempo(-5))
    }

    @Test
    fun `el delta lleva signo matematico, coma y desde el minuto minutos`() {
        assertEquals("−3,1", b.limpiar().delta(-3_100).toString())
        assertEquals("+1,2", b.limpiar().delta(1_200).toString())
        assertEquals("0,0", b.limpiar().delta(40).toString())
        assertEquals("+1:05,3", b.limpiar().delta(65_300).toString())
        assertEquals("+2:03,4", b.limpiar().delta(123_400).toString())
    }

    @Test
    fun `enteros y decimales con ceros y coma`() {
        assertEquals("7", b.limpiar().entero(7).toString())
        assertEquals("007", b.limpiar().entero(7, 3).toString())
        assertEquals("299", b.limpiar().entero(299).toString())
        assertEquals("-12", b.limpiar().entero(-12).toString())
        assertEquals("0,62", b.limpiar().decimal(0.617, 2).toString())
        assertEquals("36,4", b.limpiar().decimal(36.449, 1).toString())
        assertEquals("12", b.limpiar().decimal(12.4, 0).toString())
    }

    @Test
    fun `anadir pasa a mayusculas y corta sin lanzar al llenarse`() {
        assertEquals("IZQUIERDA TRES LARGA", b.limpiar().anadir("izquierda tres larga", mayusculas = true).toString())
        val pequeno = BufferTexto(5)
        pequeno.anadir("abcdefgh").anadir('x').entero(12345)
        assertEquals("abcde", pequeno.toString())
        assertEquals(5, pequeno.largo)
    }

    @Test
    fun `el perfil interpola la altura y mide la pendiente`() {
        val perfil = PerfilAltitud(doubleArrayOf(0.0, 1_000.0, 2_000.0), doubleArrayOf(100.0, 200.0, 200.0))
        assertEquals(100.0, perfil.alturaEn(-50.0), TOL)
        assertEquals(150.0, perfil.alturaEn(500.0), TOL)
        assertEquals(200.0, perfil.alturaEn(5_000.0), TOL)
        assertEquals(10.0, perfil.pendientePct(500.0), 0.5)
        assertEquals(0.0, perfil.pendientePct(1_900.0), TOL)
        assertEquals(2_000.0, perfil.largoM, TOL)
        assertEquals(100.0, perfil.minM, TOL)
        assertEquals(1, perfil.indiceMaximo)
    }

    @Test
    fun `un perfil mal formado se rechaza`() {
        assertThrows(IllegalArgumentException::class.java) { PerfilAltitud(doubleArrayOf(0.0), doubleArrayOf(1.0)) }
        assertThrows(IllegalArgumentException::class.java) {
            PerfilAltitud(doubleArrayOf(0.0, 10.0, 5.0), doubleArrayOf(1.0, 2.0, 3.0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PerfilAltitud(doubleArrayOf(0.0, 10.0), doubleArrayOf(1.0, 2.0), doubleArrayOf(1.0))
        }
    }
}
