package app.trombito.rallycopilot.data.repeticion.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AjustePcmTest {
    private val hz = 1_000

    private fun constante(
        segundos: Double,
        canales: Int = 2,
        valor: Short = 10_000,
    ) = ShortArray((segundos * hz).toInt() * canales) { valor }

    @Test
    fun `la salida dura exactamente la duracion pedida`() {
        val salida = AjustePcm.ajustar(constante(5.0), canales = 2, frecuenciaHz = hz, duracionS = 3.0)
        assertEquals(3 * hz * 2, salida.size)
    }

    @Test
    fun `una pista mas corta se repite en bucle hasta la duracion`() {
        val pista = ShortArray(100 * 2) { i -> (i / 2 + 1).toShort() } // fotogramas 1..100, iguales en los 2 canales
        val salida = AjustePcm.ajustar(pista, canales = 2, frecuenciaHz = hz, duracionS = 1.0, fundidoS = 0.0)
        assertEquals(hz * 2, salida.size)
        // El fotograma 150 es el 50 de la segunda vuelta (valor 51); el fundido de entrada solo toca el inicio.
        assertEquals(51, salida[150 * 2].toInt())
        assertEquals(51, salida[150 * 2 + 1].toInt())
    }

    @Test
    fun `el fundido final baja de forma lineal hasta el silencio`() {
        val salida = AjustePcm.ajustar(constante(5.0), canales = 2, frecuenciaHz = hz, duracionS = 4.0, fundidoS = 2.0)
        val total = 4 * hz
        // Antes del fundido, volumen entero; a la mitad del fundido, ~mitad; al final, cero.
        assertEquals(10_000, salida[(total - 2_500) * 2].toInt())
        assertTrue(abs(salida[(total - 1_000) * 2] - 5_000) < 20)
        assertEquals(0, salida[(total - 1) * 2].toInt())
        assertEquals(0, salida[(total - 1) * 2 + 1].toInt())
        // Monotono decreciente en todo el fundido.
        var anterior = Int.MAX_VALUE
        for (f in total - 2_000 until total) {
            val v = salida[f * 2].toInt()
            assertTrue("el fundido no puede subir en $f", v <= anterior)
            anterior = v
        }
    }

    @Test
    fun `una pista mas larga se recorta y mantiene el principio`() {
        val pista = ShortArray(10 * hz) { 7 }
        val salida = AjustePcm.ajustar(pista, canales = 1, frecuenciaHz = hz, duracionS = 2.0, fundidoS = 0.5)
        assertEquals(2 * hz, salida.size)
        assertEquals(7, salida[hz].toInt()) // a mitad: sin fundido
    }

    @Test
    fun `sin pista hay silencio de la duracion pedida`() {
        val salida = AjustePcm.ajustar(ShortArray(0), canales = 2, frecuenciaHz = hz, duracionS = 1.5)
        assertEquals(1_500 * 2, salida.size)
        assertTrue(salida.all { it.toInt() == 0 })
    }

    @Test
    fun `un fundido mayor que el video se acota a la duracion`() {
        val salida = AjustePcm.ajustar(constante(3.0), canales = 2, frecuenciaHz = hz, duracionS = 1.0, fundidoS = 10.0)
        assertEquals(hz * 2, salida.size)
        assertEquals(0, salida[(hz - 1) * 2].toInt())
    }

    @Test
    fun `el inicio entra en fundido corto sin chasquido`() {
        val salida = AjustePcm.ajustar(constante(3.0), canales = 2, frecuenciaHz = hz, duracionS = 2.0, fundidoS = 0.5)
        assertEquals(0, salida[0].toInt())
        assertEquals(10_000, salida[100 * 2].toInt())
    }
}
