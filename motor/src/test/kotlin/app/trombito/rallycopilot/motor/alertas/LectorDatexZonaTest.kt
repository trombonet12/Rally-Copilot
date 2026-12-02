package app.trombito.rallycopilot.motor.alertas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream

/** El filtro geográfico de incidencias es el de la región activa, no una constante de Mallorca. */
class LectorDatexZonaTest {
    private fun real(): InputStream = checkNotNull(javaClass.getResourceAsStream("/alertas/datex-mallorca.xml"))

    private fun leer(zona: CajaGeo? = null): ResultadoDatex.Ok {
        val xml = LectorXmlStax(real())
        return (if (zona == null) LectorDatex.leer(xml) else LectorDatex.leer(xml, zona)) as ResultadoDatex.Ok
    }

    @Test
    fun `sin zona el resultado es el de Mallorca de siempre`() {
        assertEquals(leer(LectorDatex.MALLORCA).incidencias, leer().incidencias)
        assertEquals(9, leer().incidencias.size)
    }

    @Test
    fun `una zona mas grande deja pasar al menos todo lo de Mallorca`() {
        val espana = CajaGeo(latMin = 27.0, lonMin = -19.0, latMax = 44.0, lonMax = 5.0)
        val todas = leer(espana).incidencias
        assertTrue(todas.size >= 9)
        assertTrue(todas.map { it.id }.containsAll(leer().incidencias.map { it.id }))
    }

    @Test
    fun `una zona sin incidencias no deja ninguna aunque el feed las traiga`() {
        val canarias = CajaGeo(latMin = 27.0, lonMin = -19.0, latMax = 30.0, lonMax = -13.0)
        val r = leer(canarias)
        assertTrue(r.incidencias.isEmpty())
        assertEquals(12, r.situacionesLeidas)
    }
}
