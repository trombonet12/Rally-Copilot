package app.trombito.rallycopilot.motor.comunidad.radio

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DetectorFinDeNotaTest {
    private val voz = 6_000
    private val ruido = 300

    /** Mide cada 100 ms con las amplitudes de [muestras] (una por paso) y devuelve el primer fin y el instante. */
    private fun correr(
        detector: DetectorFinDeNota,
        muestras: List<Int>,
    ): Pair<FinDeNota, Long> {
        muestras.forEachIndexed { i, amplitud ->
            val t = (i + 1) * 100L
            val fin = detector.medir(amplitud, t)
            if (fin != FinDeNota.SIGUE) return fin to t
        }
        return FinDeNota.SIGUE to muestras.size * 100L
    }

    @Test
    fun `mientras se habla se sigue`() {
        val (fin, _) = correr(DetectorFinDeNota(), List(40) { voz })
        assertEquals(FinDeNota.SIGUE, fin)
    }

    @Test
    fun `tras hablar, un silencio seguido de 1,5 s da la nota por completa`() {
        val habla = List(8) { voz }
        val silencio = List(30) { ruido }
        val (fin, t) = correr(DetectorFinDeNota(), habla + silencio)
        assertEquals(FinDeNota.SILENCIO, fin)
        assertEquals(800 + 1_500L, t, "1,5 s después de la última voz (a los 0,8 s)")
    }

    @Test
    fun `una pausa corta entre palabras no corta la nota`() {
        val frase = List(5) { voz } + List(10) { ruido } + List(5) { voz } + List(10) { ruido }
        val (fin, _) = correr(DetectorFinDeNota(), frase)
        assertEquals(FinDeNota.SIGUE, fin)
    }

    @Test
    fun `si nadie habla en 3 s se descarta`() {
        val detector = DetectorFinDeNota()
        val (fin, t) = correr(detector, List(40) { ruido })
        assertEquals(FinDeNota.SIN_VOZ, fin)
        assertEquals(DetectorFinDeNota.ESPERA_VOZ_MS, t)
        assertFalse(detector.conVoz)
    }

    @Test
    fun `hablar sin parar llega al maximo de 10 s`() {
        val (fin, t) = correr(DetectorFinDeNota(), List(150) { voz })
        assertEquals(FinDeNota.MAXIMO, fin)
        assertEquals(LimitesRadio.MAX_DURACION_MS.toLong(), t)
    }

    @Test
    fun `hablar tarde pero antes de la espera cuenta como voz`() {
        val detector = DetectorFinDeNota()
        val (fin, _) = correr(detector, List(25) { ruido } + List(3) { voz })
        assertEquals(FinDeNota.SIGUE, fin)
        assertTrue(detector.conVoz)
    }

    @Test
    fun `el umbral es parametrico`() {
        val sensible = DetectorFinDeNota(umbral = 100)
        assertEquals(FinDeNota.SIGUE, sensible.medir(ruido, 100))
        assertTrue(sensible.conVoz)
    }
}
