package app.trombito.rallycopilot.data.alertas

import app.trombito.rallycopilot.motor.alertas.CajaGeo
import app.trombito.rallycopilot.motor.alertas.LectorDatex
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.region.Region
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FuenteIncidenciasTest {
    private val baleares = Region.ES_IB_MALLORCA
    private val cataluna = Region("es-ct", "Catalunya", Rectangulo(oeste = 0.15, sur = 40.5, este = 3.35, norte = 42.9))
    private val euskadi = Region("es-pv", "Euskadi", Rectangulo(oeste = -3.5, sur = 42.4, este = -1.7, norte = 43.5))

    private fun activas(vararg regiones: Region) = FuenteIncidencias.entries.filter { it.activaPara(regiones.toList()) }

    @Test
    fun `en Mallorca solo la DGT`() {
        assertEquals(listOf(FuenteIncidencias.DGT), activas(baleares))
    }

    @Test
    fun `Cataluna activa el SCT y Euskadi activa Trafikoa, cada uno con su region`() {
        assertEquals(listOf(FuenteIncidencias.DGT, FuenteIncidencias.SCT), activas(baleares, cataluna))
        assertEquals(listOf(FuenteIncidencias.DGT, FuenteIncidencias.TRAFIKOA), activas(euskadi))
        assertEquals(FuenteIncidencias.entries, activas(cataluna, euskadi))
    }

    @Test
    fun `la DGT acepta las cajas de todas las regiones y las autonomicas solo la suya`() {
        val regiones = listOf(baleares, cataluna, euskadi)

        assertEquals(regiones.map { it.cajaGeo() }, FuenteIncidencias.DGT.zonasPara(regiones))
        assertEquals(listOf(cataluna.cajaGeo()), FuenteIncidencias.SCT.zonasPara(regiones))
        assertEquals(listOf(euskadi.cajaGeo()), FuenteIncidencias.TRAFIKOA.zonasPara(regiones))
    }

    @Test
    fun `sin regiones la zona es Mallorca`() {
        val mallorca: List<CajaGeo> = listOf(LectorDatex.MALLORCA)

        assertEquals(mallorca, FuenteIncidencias.DGT.zonasPara(emptyList()))
        assertEquals(mallorca, FuenteIncidencias.SCT.zonasPara(listOf(baleares)))
    }

    @Test
    fun `los ids y las copias de las fuentes no chocan y la DGT conserva el suyo`() {
        assertEquals("", FuenteIncidencias.DGT.prefijoId)
        assertEquals(
            FuenteIncidencias.entries.size,
            FuenteIncidencias.entries
                .map { it.prefijoId }
                .toSet()
                .size,
        )
        assertEquals(
            FuenteIncidencias.entries.size,
            FuenteIncidencias.entries
                .map { it.clave }
                .toSet()
                .size,
        )
    }

    @Test
    fun `las tres salen del NAP por https`() {
        assertTrue(FuenteIncidencias.entries.all { it.url.startsWith("https://nap.dgt.es/datex2/") })
        assertFalse(FuenteIncidencias.entries.any { it.nombre.isBlank() })
    }
}
