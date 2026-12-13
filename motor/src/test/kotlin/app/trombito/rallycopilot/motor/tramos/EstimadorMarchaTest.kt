package app.trombito.rallycopilot.motor.tramos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EstimadorMarchaTest {
    /** Anota una muestra por segundo a [metrosPorSegundo] y con el rumbo que da [rumbo] para cada segundo. */
    private fun recorrer(
        estimador: EstimadorMarcha,
        segundos: Int,
        metrosPorSegundo: (Int) -> Double = { 20.0 },
        rumbo: (Int) -> Double = { 90.0 },
    ): MarchaFantasma? {
        var distancia = 0.0
        var ultima: MarchaFantasma? = null
        for (s in 0..segundos) {
            if (s > 0) distancia += metrosPorSegundo(s)
            ultima = estimador.anotar(s * 1_000L, distancia, rumbo(s))
        }
        return ultima
    }

    @Test
    fun `la primera muestra no da nada y la segunda ya da la velocidad`() {
        val e = EstimadorMarcha()
        assertNull(e.anotar(0L, 0.0, 90.0))
        val marcha = e.anotar(1_000L, 25.0, 90.0)
        assertNotNull(marcha)
        assertEquals(90.0, marcha!!.kmh, 0.01)
    }

    @Test
    fun `una recta larga a buen ritmo se reconoce y una corta no`() {
        assertTrue(recorrer(EstimadorMarcha(), segundos = 9)!!.recta)
        assertFalse(recorrer(EstimadorMarcha(), segundos = 4)!!.recta)
        // Parado no es una recta.
        assertFalse(recorrer(EstimadorMarcha(), segundos = 9, metrosPorSegundo = { 0.5 })!!.recta)
    }

    @Test
    fun `girar mucho en poco tiempo es una curva`() {
        val curva = recorrer(EstimadorMarcha(), segundos = 5, rumbo = { 90.0 + 15.0 * it })!!
        assertTrue(curva.curva)
        assertFalse(curva.recta)
        val suave = recorrer(EstimadorMarcha(), segundos = 5, rumbo = { 90.0 + 2.0 * it })!!
        assertFalse(suave.curva)
    }

    @Test
    fun `el giro se mide por el camino corto del circulo`() {
        // De 350 a 0 y a 10 grados hay 20 de giro en total, no 360.
        val e = EstimadorMarcha()
        e.anotar(0L, 0.0, 350.0)
        e.anotar(1_000L, 20.0, 0.0)
        val marcha = e.anotar(2_000L, 40.0, 10.0)
        assertFalse(marcha!!.curva)
        val e2 = EstimadorMarcha()
        e2.anotar(0L, 0.0, 350.0)
        e2.anotar(1_000L, 20.0, 20.0)
        assertTrue(e2.anotar(2_000L, 40.0, 50.0)!!.curva)
    }

    @Test
    fun `una caida fuerte de velocidad es una frenada`() {
        val frenando =
            recorrer(EstimadorMarcha(), segundos = 4, metrosPorSegundo = { if (it < 3) 25.0 else 8.0 })!!
        assertTrue(frenando.frenada)
        val constante = recorrer(EstimadorMarcha(), segundos = 4, metrosPorSegundo = { 25.0 })!!
        assertFalse(constante.frenada)
        // Bajar de 30 a 20 km/h no es una frenada fuerte.
        val suave = recorrer(EstimadorMarcha(), segundos = 4, metrosPorSegundo = { if (it < 3) 8.3 else 5.5 })!!
        assertFalse(suave.frenada)
    }

    @Test
    fun `si el tiempo retrocede empieza de cero`() {
        val e = EstimadorMarcha()
        recorrer(e, segundos = 9)
        assertNull(e.anotar(500L, 0.0, 0.0))
    }

    @Test
    fun `dos muestras casi juntas no estropean la velocidad`() {
        val e = EstimadorMarcha()
        e.anotar(0L, 0.0, 90.0)
        e.anotar(1_000L, 20.0, 90.0)
        val marcha = e.anotar(1_100L, 22.0, 90.0)
        assertEquals(72.0, marcha!!.kmh, 0.01)
    }
}
