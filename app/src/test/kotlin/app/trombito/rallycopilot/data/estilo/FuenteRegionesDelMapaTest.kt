package app.trombito.rallycopilot.data.estilo

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.region.Region
import org.junit.Assert.assertEquals
import org.junit.Test

/** Qué regiones entran en el estilo del mapa cuando hay muchas instaladas. */
class FuenteRegionesDelMapaTest {
    private fun region(
        id: String,
        oeste: Double,
        sur: Double,
        este: Double,
        norte: Double,
    ) = Region(id, id, Rectangulo(oeste, sur, este, norte))

    private val ib = region("es-ib", 1.1, 38.6, 4.4, 40.1)
    private val ct = region("es-ct", 0.1, 40.5, 3.3, 42.9)
    private val an = region("es-an", -7.6, 36.0, -1.6, 38.7)
    private val pv = region("es-pv", -3.5, 42.4, -1.7, 43.5)
    private val cn = region("es-cn", -18.2, 27.6, -13.3, 29.5)
    private val todas = listOf(ib, ct, an, pv, cn)

    @Test
    fun `hasta tres regiones entran todas en su orden`() {
        assertEquals(listOf(ib, an, cn), FuenteRegionesDelMapa.elegir(listOf(ib, an, cn), PuntoGeo(39.5, 2.6)))
        assertEquals(emptyList<Region>(), FuenteRegionesDelMapa.elegir(emptyList(), null))
    }

    @Test
    fun `con mas de tres solo las mas cercanas a la posicion, en el orden de instalacion`() {
        val enPalma = FuenteRegionesDelMapa.elegir(todas, PuntoGeo(39.57, 2.65))
        assertEquals(listOf(ib, ct, an), enPalma)

        val enBilbao = FuenteRegionesDelMapa.elegir(todas, PuntoGeo(43.26, -2.93))
        assertEquals(listOf(ib, ct, pv), enBilbao)
    }

    @Test
    fun `la region que contiene la posicion siempre entra`() {
        val enTenerife = FuenteRegionesDelMapa.elegir(todas, PuntoGeo(28.3, -16.5))
        assertEquals(true, cn in enTenerife)
        assertEquals(3, enTenerife.size)
    }

    @Test
    fun `sin posicion entran las primeras`() {
        assertEquals(listOf(ib, ct, an), FuenteRegionesDelMapa.elegir(todas, null))
        assertEquals(listOf(ib, ct), FuenteRegionesDelMapa.elegir(todas, null, maximo = 2))
    }
}
