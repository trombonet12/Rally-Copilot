package app.trombito.rallycopilot.motor.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** Lo que antes suponía Mallorca (zona horaria del sol, referencia de los Plus Codes cortos) sale ahora de la región. */
class ReferenciaRegionalTest {
    private val laspalmas = PuntoGeo(28.1, -15.4)
    private val bilbao = PuntoGeo(43.263, -2.935)
    private val palma = PuntoGeo(39.57, 2.65)

    @Test
    fun `la zona horaria sale del punto`() {
        assertEquals(Sol.MADRID, Sol.zonaDe(palma))
        assertEquals(Sol.MADRID, Sol.zonaDe(bilbao))
        assertEquals(Sol.MADRID, Sol.zonaDe(PuntoGeo(35.89, -5.32))) // Ceuta
        assertEquals(Sol.CANARIAS, Sol.zonaDe(laspalmas))
        assertEquals(Sol.CANARIAS, Sol.zonaDe(PuntoGeo(28.46, -16.25))) // Tenerife
    }

    @Test
    fun `en Canarias la fase se calcula con su hora local`() {
        fun local(
            hora: Int,
            dia: Int = 21,
        ) = LocalDateTime.of(2026, 6, dia, hora, 0).atZone(Sol.CANARIAS).toInstant()
        assertFalse(Sol.fase(local(13), laspalmas).oscuro)
        assertFalse(Sol.fase(local(19), laspalmas).oscuro)
        assertTrue(Sol.fase(local(23), laspalmas).oscuro)
        assertTrue(Sol.fase(local(3), laspalmas).oscuro)
        // Tras la puesta el siguiente cambio es el alba del día siguiente, a primera hora de la mañana local.
        val alba = Sol.fase(local(23), laspalmas).proximoCambio.atZone(Sol.CANARIAS)
        assertEquals(LocalDate.of(2026, 6, 22), alba.toLocalDate())
        assertTrue("alba a las ${alba.hour}", alba.hour in 6..8)
    }

    @Test
    fun `sin punto la fase sigue siendo la de Palma con hora de Madrid`() {
        val ahora = LocalDateTime.of(2026, 6, 21, 13, 0).atZone(Sol.MADRID).toInstant()
        assertEquals(Sol.fase(ahora, palma), Sol.fase(ahora, null))
        assertEquals(Sol.fase(ahora, Sol.PALMA), Sol.fase(ahora))
    }

    @Test
    fun `un plus code corto se recupera junto a la referencia de la region`() {
        val completo = PlusCode.codificar(bilbao.lat, bilbao.lon)
        val corto = completo.substring(4)
        val resultado = EnlaceUbicacion.leer(corto, referencia = PuntoGeo(43.0, -2.5)) as ResultadoEnlace.Punto
        assertTrue(resultado.punto.distanciaA(bilbao) < 100.0)
        // Con la referencia de siempre (Mallorca) cae en otro sitio: la referencia importa.
        val enMallorca = EnlaceUbicacion.leer(corto) as ResultadoEnlace.Punto
        assertTrue(enMallorca.punto.distanciaA(bilbao) > 100_000.0)
    }
}
