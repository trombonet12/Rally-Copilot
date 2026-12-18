package app.trombito.rallycopilot.data.repeticion.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

class MezclaVozTest {
    private val hz = 10_000

    private fun constante(
        segundos: Double,
        canales: Int = 2,
        valor: Short = 10_000,
    ) = ShortArray((segundos * hz).toInt() * canales) { valor }

    private fun seno(
        segundos: Double,
        amplitud: Double,
        frecuencia: Double = 440.0,
        frecuenciaHz: Int = hz,
    ) = ShortArray((segundos * frecuenciaHz).toInt()) { i ->
        (amplitud * sin(2 * PI * frecuencia * i / frecuenciaHz)).toInt().toShort()
    }

    private fun rms(
        pcm: ShortArray,
        desdeS: Double,
        hastaS: Double,
        canales: Int = 2,
    ): Double {
        val a = (desdeS * hz).toInt() * canales
        val b = (hastaS * hz).toInt() * canales
        return sqrt((a until b).sumOf { pcm[it].toDouble() * pcm[it] } / (b - a))
    }

    private fun db(
        a: Double,
        b: Double,
    ) = 20 * log10(a / b)

    @Test
    fun `sin voces la musica queda intacta`() {
        val musica = constante(2.0)
        assertTrue(musica.contentEquals(MezclaVoz.mezclar(musica, 2, hz, emptyList())))
    }

    @Test
    fun `la musica baja unos 11 dB bajo la voz y vuelve a su nivel despues`() {
        val musica = constante(6.0)
        val silencio = VozPcm(2.0, ShortArray(2 * hz), hz) // 2 s de voz muda: solo se ve el ducking
        val salida = MezclaVoz.mezclar(musica, 2, hz, listOf(silencio))
        val bajo = db(rms(salida, 2.5, 3.5), rms(musica, 2.5, 3.5))
        assertEquals(MezclaVoz.DUCKING_DB, bajo, 0.2)
        assertEquals(0.0, db(rms(salida, 0.0, 1.5), rms(musica, 0.0, 1.5)), 0.01)
        assertEquals(0.0, db(rms(salida, 4.5, 6.0), rms(musica, 4.5, 6.0)), 0.01)
    }

    @Test
    fun `las rampas duran unos 200 ms y no hay saltos de volumen`() {
        val musica = constante(6.0, canales = 1)
        val salida = MezclaVoz.mezclar(musica, 1, hz, listOf(VozPcm(2.0, ShortArray(2 * hz), hz)))
        // Nivel completo hasta 200 ms antes de la voz y ya rebajado cuando empieza.
        assertEquals(10_000, salida[(1.8 * hz).toInt() - 1].toInt())
        assertTrue(salida[(2.0 * hz).toInt() + 1] < 2_900)
        // Con rampas de 2 000 muestras, cada una cambia como mucho 4 LSB: sin chasquidos.
        val salto = (1 until salida.size).maxOf { abs(salida[it] - salida[it - 1]) }
        assertTrue("salto $salto", salto <= 4)
        // La subida acaba 200 ms despues de la voz.
        assertEquals(10_000, salida[(4.2 * hz).toInt() + 2].toInt())
    }

    @Test
    fun `la voz suena a su pico normalizado y la musica no la tapa`() {
        val musica = constante(4.0, canales = 1, valor = 0)
        val voz = VozPcm(1.0, seno(1.0, amplitud = 3_000.0), hz)
        val salida = MezclaVoz.mezclar(musica, 1, hz, listOf(voz))
        val pico = (1.1 * hz).toInt().let { a -> (a until (1.9 * hz).toInt()).maxOf { abs(salida[it].toInt()) } }
        assertEquals(MezclaVoz.PICO_VOZ * Short.MAX_VALUE, pico.toDouble(), 100.0)
        assertEquals(0, salida[(0.5 * hz).toInt()].toInt())
    }

    @Test
    fun `una voz de otra frecuencia se remuestrea a la de la mezcla y dura lo mismo`() {
        val musica = constante(4.0, canales = 1, valor = 0)
        val voz = VozPcm(1.0, seno(1.0, 3_000.0, frecuenciaHz = 5_000), 5_000)
        val salida = MezclaVoz.mezclar(musica, 1, hz, listOf(voz))
        assertTrue(abs(salida[(1.5 * hz).toInt()].toInt()) + abs(salida[(1.5 * hz).toInt() + 3].toInt()) > 0)
        assertEquals(0, salida[(2.05 * hz).toInt()].toInt())
        assertEquals(musica.size, salida.size)
    }

    @Test
    fun `con musica y voz al maximo no hay recorte duro`() {
        val musica = seno(6.0, 32_767.0, 220.0).let { m -> ShortArray(m.size * 2) { m[it / 2] } }
        val voz = VozPcm(1.0, seno(3.0, 32_767.0, 330.0), hz)
        val salida = MezclaVoz.mezclar(musica, 2, hz, listOf(voz))
        val techo = salida.maxOf { max(abs(it.toInt()), 0) }
        assertTrue("pico $techo", techo < Short.MAX_VALUE - 300)
        assertEquals(0, salida.count { abs(it.toInt()) >= Short.MAX_VALUE - 1 })
    }

    @Test
    fun `una voz que se sale por el final se recorta sin romper nada`() {
        val musica = constante(2.0)
        val salida = MezclaVoz.mezclar(musica, 2, hz, listOf(VozPcm(1.5, seno(2.0, 5_000.0), hz)))
        assertEquals(musica.size, salida.size)
    }
}
