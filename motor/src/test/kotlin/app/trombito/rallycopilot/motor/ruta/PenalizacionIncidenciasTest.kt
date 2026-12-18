package app.trombito.rallycopilot.motor.ruta

import app.trombito.rallycopilot.motor.alertas.GravedadIncidencia
import app.trombito.rallycopilot.motor.alertas.Incidencia
import app.trombito.rallycopilot.motor.alertas.TipoIncidencia
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PenalizacionIncidenciasTest {
    private val ahora = Instant.parse("2026-12-10T10:00:00Z")

    /** Ruta recta de unos 11 km por el meridiano 2,90. */
    private val ruta = listOf(PuntoGeo(39.60, 2.90), PuntoGeo(39.65, 2.90), PuntoGeo(39.70, 2.90))

    private fun incidencia(
        tipo: TipoIncidencia,
        gravedad: GravedadIncidencia? = null,
        descripcion: String = "x",
        lon: Double = 2.9003,
    ) = Incidencia(
        id = "i-${tipo.name}",
        tipo = tipo,
        puntos = listOf(PuntoGeo(39.65, lon)),
        carretera = "Ma-13",
        descripcion = descripcion,
        inicio = null,
        fin = null,
        gravedad = gravedad,
    )

    private fun evaluar(vararg incidencias: Incidencia) =
        PenalizacionIncidencias.evaluar(ruta, incidencias.toList(), ahora)

    @Test
    fun `sin incidencias no suma nada`() {
        assertEquals(PenalizacionRuta.NINGUNA, evaluar())
    }

    @Test
    fun `una retencion en la ruta suma cinco minutos`() {
        val p = evaluar(incidencia(TipoIncidencia.RETENCION, GravedadIncidencia.MEDIA))
        assertEquals(300.0, p.segundos, 1e-9)
        assertFalse(p.corteTotal)
        assertEquals(1, p.incidencias)
    }

    @Test
    fun `una retencion de gravedad baja es leve y suma un minuto`() {
        assertEquals(60.0, evaluar(incidencia(TipoIncidencia.RETENCION, GravedadIncidencia.BAJA)).segundos, 1e-9)
    }

    @Test
    fun `un accidente suma cinco minutos`() {
        assertEquals(300.0, evaluar(incidencia(TipoIncidencia.ACCIDENTE)).segundos, 1e-9)
    }

    @Test
    fun `obras con carril cortado suman cinco minutos y sin cortar uno`() {
        val cortado = incidencia(TipoIncidencia.OBRAS, descripcion = "Obras en Ma-13, carril cortado")
        val libre = incidencia(TipoIncidencia.OBRAS, descripcion = "Obras en Ma-13")
        assertEquals(300.0, evaluar(cortado).segundos, 1e-9)
        assertEquals(60.0, evaluar(libre).segundos, 1e-9)
    }

    @Test
    fun `un itinerario alternativo no es circulacion alterna`() {
        val desvio = incidencia(TipoIncidencia.OBRAS, descripcion = "Obras en Ma-13, itinerario alternativo")
        val alterna = incidencia(TipoIncidencia.OBRAS, descripcion = "Obras en Ma-13, circulación alterna")
        assertEquals(60.0, evaluar(desvio).segundos, 1e-9)
        assertEquals(300.0, evaluar(alterna).segundos, 1e-9)
    }

    @Test
    fun `enRuta da la posicion de cada incidencia y segundosDesde solo cuenta las que quedan por delante`() {
        // La incidencia está a unos 5,5 km de la salida (la mitad de la ruta de 11 km).
        val enRuta = PenalizacionIncidencias.enRuta(ruta, listOf(incidencia(TipoIncidencia.RETENCION)), ahora)
        assertEquals(1, enRuta.size)
        assertEquals(5_560.0, enRuta.single().posicionM, 60.0)
        assertEquals(300.0, PenalizacionIncidencias.segundosDesde(enRuta, 4_000.0), 1e-9)
        assertEquals(0.0, PenalizacionIncidencias.segundosDesde(enRuta, 7_000.0), 1e-9)
    }

    @Test
    fun `obras de gravedad alta suman cinco minutos`() {
        assertEquals(300.0, evaluar(incidencia(TipoIncidencia.OBRAS, GravedadIncidencia.ALTA)).segundos, 1e-9)
    }

    @Test
    fun `meteo y otras son leves salvo meteo de gravedad alta`() {
        assertEquals(60.0, evaluar(incidencia(TipoIncidencia.METEO)).segundos, 1e-9)
        assertEquals(300.0, evaluar(incidencia(TipoIncidencia.METEO, GravedadIncidencia.ALTA)).segundos, 1e-9)
        assertEquals(60.0, evaluar(incidencia(TipoIncidencia.OTRA, GravedadIncidencia.ALTA)).segundos, 1e-9)
    }

    @Test
    fun `una carretera cortada marca corte total y no suma segundos`() {
        val p = evaluar(incidencia(TipoIncidencia.CORTE))
        assertTrue(p.corteTotal)
        assertEquals(0.0, p.segundos, 1e-9)
        assertEquals(1, p.incidencias)
    }

    @Test
    fun `las incidencias se suman`() {
        val p =
            evaluar(
                incidencia(TipoIncidencia.RETENCION),
                incidencia(TipoIncidencia.OBRAS),
            )
        assertEquals(360.0, p.segundos, 1e-9)
        assertEquals(2, p.incidencias)
    }

    @Test
    fun `una incidencia a mas de 50 m de la ruta no cuenta`() {
        assertEquals(PenalizacionRuta.NINGUNA, evaluar(incidencia(TipoIncidencia.RETENCION, lon = 2.91)))
    }

    @Test
    fun `una incidencia caducada o aun sin empezar no cuenta`() {
        val caducada = incidencia(TipoIncidencia.RETENCION).copy(fin = ahora.minusSeconds(60))
        val futura = incidencia(TipoIncidencia.RETENCION).copy(inicio = ahora.plusSeconds(3_600))
        assertEquals(PenalizacionRuta.NINGUNA, evaluar(caducada, futura))
    }

    @Test
    fun `una incidencia ya empezada y sin fin cuenta`() {
        val vigente = incidencia(TipoIncidencia.RETENCION).copy(inicio = ahora.minusSeconds(3_600))
        assertEquals(300.0, evaluar(vigente).segundos, 1e-9)
    }

    @Test
    fun `el total se acota`() {
        val muchas = (1..10).map { incidencia(TipoIncidencia.ACCIDENTE) }
        val p = PenalizacionIncidencias.evaluar(ruta, muchas, ahora)
        assertEquals(PenalizacionIncidencias.MAX_S, p.segundos, 1e-9)
        assertEquals(10, p.incidencias)
    }

    @Test
    fun `una ruta sin puntos suficientes no tiene penalizacion`() {
        val p = PenalizacionIncidencias.evaluar(listOf(ruta.first()), listOf(incidencia(TipoIncidencia.CORTE)), ahora)
        assertEquals(PenalizacionRuta.NINGUNA, p)
    }
}
