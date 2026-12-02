package app.trombito.rallycopilot.motor.vias

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sin hitos, el PK arranca en el extremo más cercano al origen de la región (Palma por defecto). */
class EjesCarreterasOrigenTest {
    private fun carretera(
        lat: Double,
        lon: Double,
    ): Via {
        // 8 km hacia el este desde (lat, lon), un punto cada ~1 km, dibujada de este a oeste.
        val dLon = Math.toDegrees(1_000.0 / (PuntoGeo.RADIO_TIERRA_M * Math.cos(Math.toRadians(lat))))
        val puntos = (8 downTo 0).map { PuntoGeo(lat, lon + it * dLon) }
        return Via(1, "secondary", null, null, null, SentidoUnico.NO, "C-12", null, puntos)
    }

    @Test
    fun `por defecto el origen sin hitos es Palma`() {
        val via = carretera(39.70, 2.70)
        val eje = checkNotNull(EjesCarreteras(listOf(via)).de("C-12"))
        assertFalse(eje.deHitos)
        assertTrue(eje.puntos.first().lon < eje.puntos.last().lon)
    }

    @Test
    fun `con otro origen de region el PK arranca en el extremo mas cercano a el`() {
        val via = carretera(43.0, -2.0)
        val alOeste = PuntoGeo(43.0, -3.5)
        val alEste = PuntoGeo(43.0, -0.5)

        val desdeOeste = checkNotNull(EjesCarreteras(listOf(via), origenSinHitos = alOeste).de("C-12"))
        assertEquals(0.0, desdeOeste.pk(PuntoGeo(43.0, -2.0))!!, 0.05)
        assertTrue(desdeOeste.puntos.first().lon < desdeOeste.puntos.last().lon)

        val desdeEste = checkNotNull(EjesCarreteras(listOf(via), origenSinHitos = alEste).de("C-12"))
        assertTrue(desdeEste.puntos.first().lon > desdeEste.puntos.last().lon)
        assertEquals(0.0, desdeEste.pk(desdeEste.puntos.first())!!, 0.05)
    }
}
