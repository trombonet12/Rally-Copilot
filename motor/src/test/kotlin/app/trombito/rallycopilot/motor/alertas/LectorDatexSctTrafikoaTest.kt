package app.trombito.rallycopilot.motor.alertas

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream
import java.time.Instant

/**
 * El SCT y Trafikoa publican en el NAP DATEX II v1.0 (no el v3.7 de la DGT). Los fixtures son recortes reales de
 * `https://nap.dgt.es/datex2/sct/SituationPublication/all/content.xml` y `.../dt-gv/...` (2026-12-02).
 */
class LectorDatexSctTrafikoaTest {
    private val cataluna = CajaGeo(latMin = 40.5, lonMin = 0.15, latMax = 42.9, lonMax = 3.35)
    private val euskadi = CajaGeo(latMin = 42.4, lonMin = -3.5, latMax = 43.5, lonMax = -1.7)

    private fun recurso(nombre: String): InputStream =
        checkNotNull(javaClass.getResourceAsStream("/alertas/$nombre"))

    private fun leer(
        nombre: String,
        zona: CajaGeo,
    ): ResultadoDatex.Ok = LectorDatex.leer(LectorXmlStax(recurso(nombre)), zona) as ResultadoDatex.Ok

    private fun sct() = leer("datex-sct.xml", cataluna)

    private fun trafikoa() = leer("datex-trafikoa.xml", euskadi)

    private fun ResultadoDatex.Ok.por(id: String) = incidencias.single { it.id == id }

    @Test
    fun `SCT lee las situaciones con coordenadas y descarta la que solo trae carretera y PK`() {
        val r = sct()

        assertEquals(6, r.situacionesLeidas)
        assertEquals(
            setOf("GUID-1529981", "GUID-1422178", "GUID-1422551", "GUID-1530094", "GUID-1530151"),
            r.incidencias.map { it.id }.toSet(),
        )
    }

    @Test
    fun `SCT una zona que no es la suya no deja nada`() {
        val r = leer("datex-sct.xml", LectorDatex.MALLORCA)

        assertTrue(r.incidencias.isEmpty())
        assertEquals(6, r.situacionesLeidas)
    }

    @Test
    fun `SCT tramo lento en la AP-7 con PK, sentido y municipio`() {
        val i = sct().por("GUID-1529981")

        assertEquals(TipoIncidencia.RETENCION, i.tipo)
        assertEquals("AP-7", i.carretera)
        assertEquals("Tráfico lento en AP-7", i.descripcion)
        assertEquals(145.5, i.pkDesde!!, 1e-9)
        assertEquals(147.0, i.pkHasta!!, 1e-9)
        assertEquals("Barcelona", i.sentido)
        assertEquals("Barberà del Vallès", i.municipio)
        assertEquals(listOf(PuntoGeo(41.511967, 2.1409872), PuntoGeo(41.518024, 2.1498814)), i.puntos)
        assertEquals(Instant.parse("2026-12-02T05:59:27Z"), i.inicio)
        assertNull(i.fin)
        assertNull(i.comentario)
        assertNull(i.fuente)
    }

    @Test
    fun `SCT obras con calzada cortada y tramo impracticable son de gravedad alta`() {
        val i = sct().por("GUID-1422178")

        assertEquals(TipoIncidencia.OBRAS, i.tipo)
        assertEquals("Obras en A-2, calzada cortada", i.descripcion)
        assertEquals(GravedadIncidencia.ALTA, i.gravedad)
        assertEquals(542.3, i.pkDesde!!, 1e-9)
        assertEquals(545.0, i.pkHasta!!, 1e-9)
        assertEquals("Jorba", i.municipio)
        assertEquals(Instant.parse("2025-08-25T19:00:00Z"), i.inicio)
    }

    @Test
    fun `SCT carril desviado, carril afectado y destino de la via`() {
        val i = sct().por("GUID-1422551")

        assertEquals("Obras en A-2, carril desviado", i.descripcion)
        assertEquals("carril izquierdo", i.carrilesAfectados)
        assertEquals("Lleida", i.sentido)
        assertEquals(GravedadIncidencia.BAJA, i.gravedad)
        assertEquals(544.2, i.pkDesde!!, 1e-9)
    }

    @Test
    fun `SCT una situacion con varios registros se queda con el mas grave`() {
        val vehiculo = sct().por("GUID-1530094")
        val asistencia = sct().por("GUID-1530151")

        assertEquals(TipoIncidencia.RETENCION, vehiculo.tipo)
        assertEquals("Sant Julià de Ramis", vehiculo.municipio)
        assertEquals(2, vehiculo.puntos.size)
        assertEquals(TipoIncidencia.RETENCION, asistencia.tipo)
        assertEquals("Tráfico con paradas en C-16", asistencia.descripcion)
        assertEquals("Terrassa", asistencia.municipio)
        assertEquals(GravedadIncidencia.BAJA, asistencia.gravedad)
    }

    @Test
    fun `Trafikoa lee las situaciones con coordenadas y descarta las que solo traen carretera y PK`() {
        val r = trafikoa()

        assertEquals(7, r.situacionesLeidas)
        assertEquals(
            setOf("GUID_813539", "GUID_245632", "GUID_264376", "GUID_265440", "GUID_822484"),
            r.incidencias.map { it.id }.toSet(),
        )
    }

    @Test
    fun `Trafikoa obras puntuales con municipio y gravedad por el impacto`() {
        val i = trafikoa().por("GUID_813539")

        assertEquals(TipoIncidencia.OBRAS, i.tipo)
        assertEquals("BI-3144", i.carretera)
        assertEquals("Obras en BI-3144", i.descripcion)
        assertEquals(31.0, i.pkDesde!!, 1e-9)
        assertNull(i.pkHasta)
        assertEquals("Gatika", i.municipio)
        assertEquals(GravedadIncidencia.MEDIA, i.gravedad)
        assertEquals(listOf(PuntoGeo(43.3676, -2.8819)), i.puntos)
        assertNull(i.sentido)
    }

    @Test
    fun `Trafikoa obras con fin, ambos sentidos y la causa como comentario en minusculas`() {
        val i = trafikoa().por("GUID_245632")

        assertEquals("Obras en GI-631, carril desviado", i.descripcion)
        assertEquals("ambos sentidos", i.sentido)
        assertEquals(22.95, i.pkDesde!!, 1e-9)
        assertEquals(24.4, i.pkHasta!!, 1e-9)
        assertEquals(Instant.parse("2024-11-06T23:00:00Z"), i.inicio)
        assertEquals(Instant.parse("2027-06-05T22:00:00Z"), i.fin)
        assertTrue(i.comentario!!.startsWith("Proyecto de mejora de la carretera GI-631; tramo de adelantamiento"))
    }

    @Test
    fun `Trafikoa calzada bloqueada es un corte`() {
        val i = trafikoa().por("GUID_264376")

        assertEquals(TipoIncidencia.CORTE, i.tipo)
        assertEquals("Carretera cortada en GI-2132", i.descripcion)
        assertEquals(Instant.parse("2027-01-29T23:00:00Z"), i.fin)
    }

    @Test
    fun `Trafikoa prueba deportiva y accidente`() {
        val prueba = trafikoa().por("GUID_265440")
        val accidente = trafikoa().por("GUID_822484")

        assertEquals(TipoIncidencia.OTRA, prueba.tipo)
        assertEquals("Prueba atlética en BI-3602", prueba.descripcion)
        assertEquals("Malabrigo (por Zalla)", prueba.sentido)
        assertEquals("Zalla", prueba.municipio)
        assertEquals(GravedadIncidencia.ALTA, prueba.gravedad)
        assertEquals(TipoIncidencia.ACCIDENTE, accidente.tipo)
        assertEquals("Accidente en BI-625", accidente.descripcion)
        assertEquals("Bilbao", accidente.sentido)
        assertEquals("Galdakao", accidente.municipio)
    }

    @Test
    fun `varias zonas se quedan con lo que cae en cualquiera`() {
        val sctYZonaVasca =
            LectorDatex.leer(LectorXmlStax(recurso("datex-sct.xml")), listOf(euskadi, cataluna)) as ResultadoDatex.Ok
        val soloVasca =
            LectorDatex.leer(LectorXmlStax(recurso("datex-sct.xml")), listOf(euskadi)) as ResultadoDatex.Ok

        assertEquals(5, sctYZonaVasca.incidencias.size)
        assertTrue(soloVasca.incidencias.isEmpty())
    }
}
