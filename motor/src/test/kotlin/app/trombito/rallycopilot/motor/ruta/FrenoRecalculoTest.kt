package app.trombito.rallycopilot.motor.ruta

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos

class FrenoRecalculoTest {
    private val freno = FrenoRecalculo()

    /** Punto a [metros] al este de la salida (misma latitud). */
    private fun este(metros: Double) = PuntoGeo(LAT, LON + metros / (METROS_POR_GRADO * cos(Math.toRadians(LAT))))

    /** Una fijación por segundo hasta [segundos] s a [kmh]; devuelve los instantes (ms) en que se pudo recalcular. */
    @Suppress("LongParameterList") // helper de prueba: cada parámetro es un eje de la simulación
    private fun conducir(
        segundos: Int,
        kmh: Double,
        distanciaALaRutaM: Double,
        desdeS: Int = 0,
        recorridoPrevioM: Double = desdeS * kmh / 3.6,
        frenar: Boolean = true,
    ): List<Long> {
        val recalculos = mutableListOf<Long>()
        for (s in desdeS..segundos) {
            val t = s * 1000L
            freno.observar(este(recorridoPrevioM + (s - desdeS) * kmh / 3.6), distanciaALaRutaM, t)
            if (freno.permite(t)) {
                recalculos += t
                if (frenar) freno.alRecalcular(t)
            }
        }
        return recalculos
    }

    @Test
    fun `una rafaga de avisos de salida solo recalcula una vez cada 20 s`() {
        // Ya lejos del arranque, el detector dice «fuera» en cada fijación durante 2 min.
        freno.observar(este(0.0), 0.0, 0)
        val recalculos =
            conducir(segundos = 180, kmh = 50.0, distanciaALaRutaM = 60.0, desdeS = 60, recorridoPrevioM = 5_000.0)

        assertEquals(listOf(60_000L, 80_000L, 100_000L, 120_000L, 140_000L, 160_000L, 180_000L), recalculos)
        assertTrue(recalculos.zipWithNext { a, b -> b - a }.all { it >= 20_000L })
    }

    @Test
    fun `no deja recalcular antes de 20 s ni siquiera con un desvio claro`() {
        freno.observar(este(0.0), 0.0, 0)
        freno.observar(este(1_000.0), 200.0, 60_000)
        freno.alRecalcular(60_000)
        freno.observar(este(1_100.0), 200.0, 70_000)
        freno.observar(este(1_200.0), 200.0, 79_999)
        assertFalse(freno.permite(79_999))
        assertTrue(freno.permite(80_000))
    }

    @Test
    fun `en el arranque a 30 km h con 45 m de la ruta no recalcula hasta pasados 30 s y 100 m`() {
        // 45 m: supera el umbral del detector (40 m) pero no es un desvío claro (80 m).
        val recalculos = conducir(segundos = 120, kmh = 30.0, distanciaALaRutaM = 45.0, frenar = false)

        // 30 km/h = 8,33 m/s: a los 30 s lleva 250 m, así que manda el tiempo (30 s).
        assertEquals(30_000L, recalculos.first())
        assertEquals((30..120).map { it * 1000L }, recalculos)
    }

    @Test
    fun `a 13 km h se desbloquea a los 30 s y a 5 km h sigue en arranque por no llegar a 100 m`() {
        // 13 km/h = 3,61 m/s: 100 m se cumplen a los 28 s, pero hasta los 30 s no se desbloquea.
        val recalculos = conducir(segundos = 40, kmh = 13.0, distanciaALaRutaM = 45.0, frenar = false)
        assertEquals(30_000L, recalculos.first())

        // 5 km/h = 1,39 m/s: a los 40 s lleva 55 m: sigue en arranque.
        val lento = FrenoRecalculo()
        for (s in 0..40) lento.observar(este(s * 5.0 / 3.6), 45.0, s * 1000L)
        assertFalse(lento.permite(40_000))
    }

    @Test
    fun `parado no sale del arranque por mucho tiempo que pase`() {
        for (s in 0..120) freno.observar(este(0.0), 45.0, s * 1000L)
        assertFalse(freno.permite(120_000))
    }

    @Test
    fun `un desvio claro de mas de 80 m durante mas de 10 s recalcula incluso en el arranque`() {
        val recalculos = conducir(segundos = 20, kmh = 30.0, distanciaALaRutaM = 90.0)

        // Lejos desde t = 0: «más de 10 s» empieza a cumplirse en t = 11 s.
        assertEquals(11_000L, recalculos.first())
    }

    @Test
    fun `un desvio de 80 m o menos o intermitente no cuenta como claro en el arranque`() {
        assertTrue(conducir(segundos = 20, kmh = 30.0, distanciaALaRutaM = 80.0).isEmpty())

        val intermitente = FrenoRecalculo()
        for (s in 0..20) {
            val distancia = if (s == 8) 50.0 else 100.0
            intermitente.observar(este(s * 8.0), distancia, s * 1000L)
        }
        // La cuenta se reinició en t = 8 s, así que a los 18 s aún no ha pasado más de 10 s.
        assertFalse(intermitente.permite(18_000))
        assertTrue(intermitente.permite(20_000))
    }

    @Test
    fun `pasado el arranque cualquier salida de ruta recalcula`() {
        freno.observar(este(0.0), 0.0, 0)
        freno.observar(este(300.0), 45.0, 40_000)
        assertTrue(freno.permite(40_000))
    }

    @Test
    fun `tras recalcular el desvio claro se vuelve a medir con la ruta nueva`() {
        freno.observar(este(0.0), 200.0, 0)
        assertTrue(freno.permite(11_000))
        freno.alRecalcular(11_000)

        // Pasados 20 s sigue en arranque (parado, 0 m) y la ruta nueva acaba de empezar a medirse: no es desvío claro.
        freno.observar(este(0.0), 200.0, 32_000)
        assertFalse(freno.permite(32_000))
        assertTrue(freno.permite(43_000))
    }

    private companion object {
        const val LAT = 39.6
        const val LON = 2.9
        const val METROS_POR_GRADO = 111_194.9
    }
}
