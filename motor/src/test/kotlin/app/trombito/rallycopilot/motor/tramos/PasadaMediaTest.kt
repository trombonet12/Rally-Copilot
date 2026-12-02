package app.trombito.rallycopilot.motor.tramos

import app.trombito.rallycopilot.motor.notas.TrazasDePrueba
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PasadaMediaTest {
    private val recta = TrazasDePrueba.recta(4000.0)
    private val tramo = Tramo("recta", recta, 4000.0) // longitud exacta: meta a 3990 m; cortes a 1000, 2000 y 3000

    /** Pasada con marcas cada [pasoM] m y la meta; el tiempo (ms) de cada distancia lo da [tiempoMs]. */
    private fun pasada(
        pasoM: Double,
        id: String = tramo.id,
        hastaM: Double = tramo.metaM,
        tiempoMs: (Double) -> Long,
    ): Pasada {
        val distancias = generateSequence(0.0) { it + pasoM }.takeWhile { it < hastaM }.toList() + hastaM
        val marcas = distancias.map { MarcaTiempo(it, tiempoMs(it)) }
        return Pasada(id, marcas, marcas.last().tMs)
    }

    private fun constante(
        velocidadMs: Double,
        pasoM: Double = 500.0,
    ) = pasada(pasoM) { Math.round(it / velocidadMs * 1000.0) }

    @Test
    fun `sin pasadas no hay media`() {
        assertNull(PasadaMedia.de(tramo, emptyList()))
    }

    @Test
    fun `las pasadas de otro tramo no cuentan`() {
        val ajena = pasada(500.0, id = "otro") { it.toLong() }
        assertNull(PasadaMedia.de(tramo, listOf(ajena)))
    }

    @Test
    fun `con una sola pasada la media es esa misma pasada`() {
        val unica = constante(20.0)
        assertSame(unica, PasadaMedia.de(tramo, listOf(unica)))
    }

    @Test
    fun `la media de dos pasadas a velocidad constante promedia los tiempos`() {
        val media = PasadaMedia.de(tramo, listOf(constante(10.0), constante(20.0)))!!
        // 1000 m: 100 s y 50 s -> 75 s. Meta (3990 m): 399 s y 199,5 s -> 299,25 s.
        assertCerca(75_000, media.tiempoEn(1_000.0)!!, 1.0)
        assertCerca(299_250, media.tiempoEn(tramo.metaM)!!, 1.0)
        assertEquals(media.tiempos.last().tMs, media.totalMs)
        assertEquals("recta", media.tramoId)
    }

    @Test
    fun `la media no es la de las velocidades sino la de los tiempos`() {
        val media = PasadaMedia.de(tramo, listOf(constante(10.0), constante(30.0)))!!
        // A 2000 m: 200 s y 66,7 s -> 133,3 s (la velocidad media, 20 m/s, daría 100 s).
        assertCerca(133_333, media.tiempoEn(2_000.0)!!, 1.0)
    }

    @Test
    fun `la rejilla es cada 50 m con los cortes del tramo y la meta`() {
        val media = PasadaMedia.de(tramo, listOf(constante(10.0), constante(20.0)))!!
        val distancias = media.tiempos.map { it.distanciaM }
        assertEquals(0.0, distancias.first(), 0.0)
        assertEquals(tramo.metaM, distancias.last(), 0.0)
        assertEquals((0..79).map { it * 50.0 } + tramo.metaM, distancias)
        assertTrue(distancias.zipWithNext().all { (a, b) -> a < b })
        tramo.sectores.forEach { assertTrue("falta el corte $it", it in distancias) }
    }

    @Test
    fun `pasadas con marcas a distancias distintas se promedian por interpolacion`() {
        // Ambas lineales (10 m/s): marcas cada 500 m y cada 130 m. Mezclar sus marcas no debe cambiar nada.
        val a = constante(10.0, pasoM = 500.0)
        val b = constante(10.0, pasoM = 130.0)
        val media = PasadaMedia.de(tramo, listOf(a, b))!!
        for (d in listOf(0.0, 50.0, 777.0, 1_000.0, 2_500.0, tramo.metaM)) {
            assertCerca(d * 100.0, media.tiempoEn(d)!!, 1.0)
        }
    }

    @Test
    fun `la media es monotona aunque las pasadas aceleren y frenen`() {
        val acelerando = pasada(130.0) { Math.round(it * it / 100.0) }
        val frenando = pasada(70.0) { Math.round(4_000.0 * Math.sqrt(it)) }
        val parada =
            pasada(500.0) {
                if (it < 1_000.0) Math.round(it * 50.0) else Math.round(50_000 + (it - 1_000.0) * 5.0)
            }
        val media = PasadaMedia.de(tramo, listOf(acelerando, frenando, parada))!!
        assertTrue(media.tiempos.zipWithNext().all { (a, b) -> a.tMs <= b.tMs && a.distanciaM < b.distanciaM })
    }

    @Test
    fun `el orden de las pasadas no cambia la media`() {
        val a = constante(10.0)
        val b = constante(15.0, pasoM = 130.0)
        val c = pasada(70.0) { Math.round(it * it / 100.0) }
        val uno = PasadaMedia.de(tramo, listOf(a, b, c))!!
        val otro = PasadaMedia.de(tramo, listOf(c, a, b))!!
        assertEquals(uno.tiempos.map { it.distanciaM }, otro.tiempos.map { it.distanciaM })
        // La suma en otro orden puede diferir en el último decimal: tolerancia de 1 ms tras el redondeo.
        uno.tiempos.zip(otro.tiempos).forEach { (x, y) -> assertCerca(x.tMs, y.tMs, 1.0) }
    }

    @Test
    fun `una pasada que no llega a la meta se descarta de la media`() {
        val completa = constante(10.0)
        val parcial = pasada(500.0, hastaM = 2_000.0) { Math.round(it / 40.0 * 1000.0) }
        // Con una sola completa, la media es ella misma.
        assertSame(completa, PasadaMedia.de(tramo, listOf(completa, parcial)))
        assertNull(PasadaMedia.de(tramo, listOf(parcial)))
    }

    @Test
    fun `pasadas guardadas al milimetro que acaban un pelo antes de la meta o empiezan un pelo despues cuentan`() {
        // Regresión: al leer de la base sin ajustar a la meta, la última marca queda en meta - 1 mm y la media se
        // descartaba entera (solo salía el fantasma del récord).
        val casiMeta = pasada(500.0, hastaM = tramo.metaM - 0.0004) { Math.round(it / 10.0 * 1000.0) }
        val casiSalida =
            Pasada(
                tramo.id,
                constante(20.0).tiempos.mapIndexed { i, m -> if (i == 0) MarcaTiempo(0.3, 0L) else m },
                constante(20.0).totalMs,
            )
        val media = PasadaMedia.de(tramo, listOf(casiMeta, casiSalida, constante(20.0)))!!
        assertEquals(tramo.metaM, media.tiempos.last().distanciaM, 0.0)
        // Más rápida que la lenta (10 m/s) y más lenta que la rápida (20 m/s) en la meta.
        assertTrue(media.totalMs in 200_000L..399_000L)
        assertTrue(PasadaMedia.cubreTodoElTramo(tramo, casiMeta))
        assertTrue(PasadaMedia.cubreTodoElTramo(tramo, casiSalida))
    }

    @Test
    fun `una pasada que se queda a mas de la holgura de la meta no cubre el tramo`() {
        val corta = pasada(500.0, hastaM = tramo.metaM - 8.0) { it.toLong() }
        assertTrue(!PasadaMedia.cubreTodoElTramo(tramo, corta))
    }

    @Test
    fun `el fantasma de la media va a la distancia que marca el promedio de tiempos`() {
        val media = PasadaMedia.de(tramo, listOf(constante(10.0), constante(20.0)))!!
        val fantasma = Fantasma(tramo, media)
        // A los 75 s el fantasma medio iba por el 1000 m (media de 100 s y 50 s).
        assertCerca(1_000.0, fantasma.distanciaEn(75_000)!!, 0.5)
        assertCerca(tramo.metaM, fantasma.distanciaEn(media.totalMs + 10_000)!!, 0.001)
        assertNotNull(fantasma.posicionEn(30_000))
    }

    @Test
    fun `un paso invalido se rechaza`() {
        assertThrows(IllegalArgumentException::class.java) { PasadaMedia.de(tramo, listOf(constante(10.0)), 0.0) }
    }
}
