package app.trombito.rallycopilot.motor.vias

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos

/** El plano del índice se fija a la latitud del lote de vías, no a la de Mallorca (39,6): vale en todo España. */
class IndiceViasLatitudTest {
    private fun alEste(
        origen: PuntoGeo,
        metros: Double,
    ): PuntoGeo {
        val dLon = Math.toDegrees(metros / (PuntoGeo.RADIO_TIERRA_M * cos(Math.toRadians(origen.lat))))
        return PuntoGeo(origen.lat, origen.lon + dLon)
    }

    private fun alNorte(
        origen: PuntoGeo,
        metros: Double,
    ) = PuntoGeo(origen.lat + Math.toDegrees(metros / PuntoGeo.RADIO_TIERRA_M), origen.lon)

    private fun via(
        id: Long,
        vararg puntos: PuntoGeo,
    ) = Via(id, "secondary", "50", null, null, SentidoUnico.NO, null, null, puntos.toList())

    private fun errorRelativo(
        esperado: Double,
        real: Double,
    ) = abs(real - esperado) / esperado

    @Test
    fun `a latitud 43 la distancia este-oeste a una via vertical tiene menos de 0,5 por ciento de error`() {
        val base = PuntoGeo(43.0, -2.0)
        val vertical = via(1, alNorte(base, -500.0), alNorte(base, 500.0))
        val indice = IndiceVias(listOf(vertical))
        for (metros in listOf(5.0, 12.0, 20.0, 24.0)) {
            val punto = alEste(base, metros)
            val c = checkNotNull(indice.cercana(punto, null))
            val haversine = base.distanciaA(punto)
            assertEquals("a $metros m", 0.0, errorRelativo(haversine, c.distanciaMetros), 0.005)
        }
    }

    @Test
    fun `a latitud 43 la distancia norte-sur a una via horizontal tambien es exacta`() {
        val base = PuntoGeo(43.0, -2.0)
        val horizontal = via(1, alEste(base, -500.0), alEste(base, 500.0))
        val indice = IndiceVias(listOf(horizontal))
        val punto = alNorte(base, 18.0)
        val c = checkNotNull(indice.cercana(punto, null))
        assertEquals(base.distanciaA(punto), c.distanciaMetros, 0.09)
    }

    @Test
    fun `el radio de busqueda este-oeste se respeta a latitud 43 y con la escala de 39,6 fallaria`() {
        val base = PuntoGeo(43.0, -2.0)
        val vertical = via(1, alNorte(base, -500.0), alNorte(base, 500.0))
        val indice = IndiceVias(listOf(vertical))
        // 24,5 m reales: dentro del radio de 25 m. Con la escala de 39,6° se mediría 25,8 m y se descartaría.
        assertNotNull(indice.cercana(alEste(base, 24.5), null))
        // 26 m reales: fuera.
        assertNull(indice.cercana(alEste(base, 26.0), null))
    }

    @Test
    fun `la latitud de referencia por defecto es la central de las vias`() {
        val a = via(1, PuntoGeo(43.0, -2.0), PuntoGeo(43.2, -2.0))
        val b = via(2, PuntoGeo(43.4, -2.0), PuntoGeo(43.6, -2.0))
        assertEquals(43.3, IndiceVias(listOf(a, b)).latReferencia, 1e-9)
        assertEquals(40.0, IndiceVias(emptyList()).latReferencia, 1e-9)
        assertEquals(10.0, IndiceVias(listOf(a), latReferencia = 10.0).latReferencia, 0.0)
    }

    @Test
    fun `a latitud 39,6 el resultado es el de siempre`() {
        val base = PuntoGeo(39.6, 2.9)
        val vertical = via(1, alNorte(base, -300.0), alNorte(base, 300.0))
        val indice = IndiceVias(listOf(vertical))
        val punto = alEste(base, 10.0)
        assertEquals(10.0, checkNotNull(indice.cercana(punto, null)).distanciaMetros, 0.05)
    }
}
