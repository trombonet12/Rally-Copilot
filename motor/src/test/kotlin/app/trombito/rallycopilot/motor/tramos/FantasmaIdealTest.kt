package app.trombito.rallycopilot.motor.tramos

import app.trombito.rallycopilot.motor.notas.TrazasDePrueba
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FantasmaIdealTest {
    /** Pasada local de [longitudM] m a [velocidadMs] m/s, con una marca cada [pasoM] m y el final. */
    private fun pasada(
        velocidadMs: Double,
        longitudM: Double = 1_000.0,
        pasoM: Double = 250.0,
    ): Pasada {
        val distancias = generateSequence(0.0) { it + pasoM }.takeWhile { it < longitudM }.toList() + longitudM
        val marcas = distancias.map { MarcaTiempo(it, Math.round(it / velocidadMs * 1000.0)) }
        return Pasada("trozo", marcas, marcas.last().tMs)
    }

    private fun trozo(
        velocidadMs: Double,
        longitudM: Double = 1_000.0,
    ) = TrozoIdeal(longitudM, pasada(velocidadMs, longitudM))

    private fun hueco(longitudM: Double) = TrozoIdeal(longitudM, null)

    private val tresTrozos = listOf(trozo(10.0), trozo(20.0), trozo(25.0)) // 100 s + 50 s + 40 s

    @Test
    fun `suma los tiempos de cada trozo sobre la distancia total`() {
        val ideal = FantasmaIdeal.de("union", tresTrozos)!!
        assertEquals("union", ideal.tramoId)
        assertEquals(190_000L, ideal.totalMs)
        assertEquals(3_000.0, ideal.tiempos.last().distanciaM, 0.0)
        assertCerca(0.0, ideal.tiempoEn(0.0)!!, 0.0)
        assertCerca(100_000, ideal.tiempoEn(1_000.0)!!, 0.5)
        assertCerca(125_000, ideal.tiempoEn(1_500.0)!!, 0.5) // 100 s + 500 m a 20 m/s
        assertCerca(150_000, ideal.tiempoEn(2_000.0)!!, 0.5)
        assertCerca(170_000, ideal.tiempoEn(2_500.0)!!, 0.5) // 150 s + 500 m a 25 m/s
        assertCerca(190_000, ideal.tiempoEn(3_000.0)!!, 0.5)
    }

    @Test
    fun `un solo trozo da su propia pasada`() {
        val unica = pasada(20.0)
        val ideal = FantasmaIdeal.de("solo", listOf(TrozoIdeal(1_000.0, unica)))!!
        assertEquals(unica.tiempos, ideal.tiempos)
        assertEquals(unica.totalMs, ideal.totalMs)
    }

    @Test
    fun `la referencia es monotona y sin marcas repetidas en la union de trozos`() {
        val ideal = FantasmaIdeal.de("union", tresTrozos)!!
        assertTrue(ideal.tiempos.zipWithNext().all { (a, b) -> a.distanciaM < b.distanciaM && a.tMs <= b.tMs })
    }

    @Test
    fun `si falta la pasada de un trozo largo no hay referencia`() {
        assertNull(FantasmaIdeal.de("union", listOf(trozo(10.0), hueco(1_000.0), trozo(25.0))))
        assertNull(FantasmaIdeal.de("union", listOf(trozo(10.0), trozo(20.0), hueco(1_000.0))))
    }

    @Test
    fun `un hueco corto se interpola a la velocidad media de los vecinos`() {
        val ideal = FantasmaIdeal.de("union", listOf(trozo(10.0), hueco(400.0), trozo(25.0)))!!
        // Vecinos: 2000 m en 140 s -> 14,2857 m/s; 400 m -> 28 s. Total: 100 + 28 + 40 s.
        assertEquals(168_000L, ideal.totalMs)
        assertEquals(2_400.0, ideal.tiempos.last().distanciaM, 0.0)
        assertCerca(100_000, ideal.tiempoEn(1_000.0)!!, 0.5)
        assertCerca(128_000, ideal.tiempoEn(1_400.0)!!, 0.5)
        assertCerca(114_000, ideal.tiempoEn(1_200.0)!!, 0.5) // a medio hueco
    }

    @Test
    fun `el hueco maximo es 500 m y 501 m ya invalida la referencia`() {
        assertEquals(
            100_000L + 35_000L + 40_000L,
            FantasmaIdeal.de("union", listOf(trozo(10.0), hueco(500.0), trozo(25.0)))!!.totalMs,
        )
        assertNull(FantasmaIdeal.de("union", listOf(trozo(10.0), hueco(501.0), trozo(25.0))))
    }

    @Test
    fun `un hueco en un extremo usa solo el vecino que tiene`() {
        val alInicio = FantasmaIdeal.de("union", listOf(hueco(200.0), trozo(20.0)))!!
        assertEquals(10_000L + 50_000L, alInicio.totalMs)
        assertCerca(10_000, alInicio.tiempoEn(200.0)!!, 0.5)
        val alFinal = FantasmaIdeal.de("union", listOf(trozo(20.0), hueco(300.0)))!!
        assertEquals(50_000L + 15_000L, alFinal.totalMs)
    }

    @Test
    fun `dos huecos seguidos usan los vecinos con pasada mas cercanos`() {
        val ideal = FantasmaIdeal.de("union", listOf(trozo(10.0), hueco(100.0), hueco(100.0), trozo(10.0)))!!
        assertEquals(100_000L + 10_000L + 10_000L + 100_000L, ideal.totalMs)
        assertEquals(2_200.0, ideal.tiempos.last().distanciaM, 0.0)
    }

    @Test
    fun `sin trozos o sin ninguna pasada no hay referencia`() {
        assertNull(FantasmaIdeal.de("union", emptyList()))
        assertNull(FantasmaIdeal.de("union", listOf(hueco(100.0), hueco(100.0))))
    }

    @Test
    fun `una pasada que no cubre su trozo invalida la referencia`() {
        val corta = TrozoIdeal(1_000.0, pasada(20.0, longitudM = 600.0))
        assertNull(FantasmaIdeal.de("union", listOf(trozo(10.0), corta, trozo(25.0))))
    }

    @Test
    fun `una pasada de un tramo mayor aporta solo el trozo desde su inicio`() {
        // Pasada de 3000 m a 10 m/s; el trozo ocupa 1000..2000 m de ella (100 s) y el siguiente es local.
        val grande = pasada(10.0, longitudM = 3_000.0)
        val ideal = FantasmaIdeal.de("union", listOf(TrozoIdeal(1_000.0, grande, desdeM = 1_000.0), trozo(20.0)))!!
        assertEquals(100_000L + 50_000L, ideal.totalMs)
        assertEquals(2_000.0, ideal.tiempos.last().distanciaM, 0.0)
        assertCerca(0.0, ideal.tiempoEn(0.0)!!, 0.0)
        assertCerca(50_000, ideal.tiempoEn(500.0)!!, 0.5)
    }

    @Test
    fun `los trozos no validos se rechazan`() {
        assertThrows(IllegalArgumentException::class.java) { TrozoIdeal(0.0, null) }
        assertThrows(IllegalArgumentException::class.java) { TrozoIdeal(100.0, null, desdeM = -1.0) }
    }

    @Test
    fun `el fantasma ideal se comporta como el de cualquier pasada`() {
        val recta = TrazasDePrueba.recta(3_010.0)
        val tramo = Tramo("union", recta, 3_010.0) // meta a 3000 m
        val ideal = FantasmaIdeal.de(tramo.id, tresTrozos)!!
        val fantasma = Fantasma(tramo, ideal)
        assertCerca(1_500.0, fantasma.distanciaEn(125_000)!!, 0.5)
        assertCerca(3_000.0, fantasma.distanciaEn(ideal.totalMs + 5_000)!!, 0.001)
        assertNull(fantasma.distanciaEn(-1))
    }
}
