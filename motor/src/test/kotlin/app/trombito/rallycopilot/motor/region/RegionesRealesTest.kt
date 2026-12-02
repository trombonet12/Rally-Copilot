package app.trombito.rallycopilot.motor.region

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** El `regiones.json` real de la release de datos (`datos-2026.12.02-20`): contornos con varios anillos (`;`). */
class RegionesRealesTest {
    private val indice =
        LectorRegiones.leer(
            checkNotNull(javaClass.getResourceAsStream("/region/regiones.json")).use { String(it.readBytes()) },
        )
    private val ib = checkNotNull(indice.region("es-ib"))

    @Test
    fun `el regiones json real carga y Baleares tiene varios anillos`() {
        assertTrue("Baleares son varias islas", ib.anillos.size >= 4)
    }

    @Test
    fun `Mallorca Menorca e Ibiza caen en es-ib y el mar entre islas no`() {
        assertTrue(ib.contiene(PuntoGeo(39.6, 2.9))) // Mallorca, interior
        assertTrue(ib.contiene(PuntoGeo(39.95, 4.05))) // Menorca, Ciutadella-Mahón
        assertTrue(ib.contiene(PuntoGeo(38.98, 1.43))) // Ibiza
        assertFalse(ib.contiene(PuntoGeo(39.25, 2.0))) // mar entre Ibiza y Mallorca
        assertFalse(ib.contiene(PuntoGeo(39.9, 3.7))) // mar entre Mallorca y Menorca
        assertEquals("es-ib", indice.regiones.first { it.contiene(PuntoGeo(39.9, 4.1)) }.id)
    }
}
