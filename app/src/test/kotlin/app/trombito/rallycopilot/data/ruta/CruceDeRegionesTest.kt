package app.trombito.rallycopilot.data.ruta

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.region.Region
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CruceDeRegionesTest {
    private val alfa = Region("es-aa", "Alfa", Rectangulo(oeste = 0.0, sur = 40.0, este = 2.0, norte = 41.0))
    private val beta = Region("es-bb", "Beta", Rectangulo(oeste = 2.0, sur = 40.0, este = 4.0, norte = 41.0))
    private val gamma = Region("es-cc", "Gamma", Rectangulo(oeste = 4.0, sur = 40.0, este = 6.0, norte = 41.0))
    private val todas = listOf(alfa, beta, gamma)

    private fun este(lon: Double) = PuntoGeo(40.5, lon)

    @Test
    fun `densificar deja un punto cada 50 m como mucho y respeta los extremos`() {
        val denso = CruceDeRegiones.densificar(listOf(este(0.5), este(0.6)))

        assertEquals(este(0.5), denso.first())
        assertEquals(este(0.6), denso.last())
        assertTrue(denso.zipWithNext().all { (a, b) -> a.distanciaA(b) <= CruceDeRegiones.PASO_M + 0.5 })
    }

    @Test
    fun `cruce simple entre dos regiones`() {
        val tramos = CruceDeRegiones.dividir(listOf(este(0.5), este(3.5)), alfa, beta, todas)

        assertEquals(listOf("es-aa", "es-bb"), tramos.map { it.region.id })
        assertNull(tramos[0].entrada)
        assertNull(tramos[1].salida)
        assertTrue(tramos[0].salida!!.lon <= 2.0)
        assertTrue(tramos[1].entrada!!.lon > 2.0)
        assertTrue(tramos[0].salida!!.distanciaA(tramos[1].entrada!!) <= CruceDeRegiones.PASO_M + 0.5)
        assertEquals(90.0, tramos[1].rumboEntradaGrados!!, 0.5)
    }

    @Test
    fun `una region en medio queda entre las dos`() {
        val tramos = CruceDeRegiones.dividir(listOf(este(0.5), este(5.5)), alfa, gamma, todas)

        assertEquals(listOf("es-aa", "es-bb", "es-cc"), tramos.map { it.region.id })
        assertNotNull(tramos[1].entrada)
        assertNotNull(tramos[1].salida)
    }

    @Test
    fun `un roce corto con una frontera no cuenta como pasar por esa region`() {
        // Alfa -> 100 m dentro de Beta -> otra vez Alfa, y por fin Beta.
        val camino = listOf(este(0.5), este(1.9985), este(2.0005), este(1.9990), este(3.5))

        val tramos = CruceDeRegiones.dividir(camino, alfa, beta, todas)

        assertEquals(listOf("es-aa", "es-bb"), tramos.map { it.region.id })
    }

    @Test
    fun `si el camino empieza fuera de la region del origen se antepone un trozo que acaba donde empieza`() {
        // Origen en Alfa pero la red principal lo ha enganchado ya en Beta.
        val tramos = CruceDeRegiones.dividir(listOf(este(2.5), este(3.5)), alfa, beta, todas)

        assertEquals(listOf("es-aa", "es-bb"), tramos.map { it.region.id })
        assertEquals(tramos[0].salida, tramos[1].entrada)
    }

    @Test
    fun `un punto del camino en el mar hereda la region del anterior`() {
        val conHueco = Region("es-aa", "Alfa", Rectangulo(oeste = 0.0, sur = 40.0, este = 1.0, norte = 41.0))
        val otra = Region("es-bb", "Beta", Rectangulo(oeste = 1.5, sur = 40.0, este = 4.0, norte = 41.0))

        val tramos = CruceDeRegiones.dividir(listOf(este(0.5), este(3.5)), conHueco, otra, listOf(conHueco, otra))

        assertEquals(listOf("es-aa", "es-bb"), tramos.map { it.region.id })
        // El hueco (lon 1,0 a 1,5) se queda en la región anterior: el cruce está justo antes de la siguiente.
        assertTrue(tramos[0].salida!!.lon in 1.0..1.5)
        assertTrue(tramos[1].entrada!!.lon >= 1.5)
    }
}
