package app.trombito.rallycopilot.motor.alertas

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.vias.EjesCarreteras
import app.trombito.rallycopilot.motor.vias.HitoKm
import app.trombito.rallycopilot.motor.vias.IndicePuntosKm
import app.trombito.rallycopilot.motor.vias.LocalizadorPk
import app.trombito.rallycopilot.motor.vias.MotivoSinUbicar
import app.trombito.rallycopilot.motor.vias.SentidoUnico
import app.trombito.rallycopilot.motor.vias.Via
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream

/**
 * Las situaciones del SCT y de Trafikoa que solo traen carretera y PK (`referencePointDistance`, en metros) se sitúan
 * con los ejes y hitos de la región. Fixtures: recortes reales del feed (ver [LectorDatexSctTrafikoaTest]).
 */
class LectorDatexSinCoordenadasTest {
    private val cataluna = CajaGeo(latMin = 40.5, lonMin = 0.15, latMax = 42.9, lonMax = 3.35)
    private val euskadi = CajaGeo(latMin = 42.4, lonMin = -3.5, latMax = 43.5, lonMax = -1.7)

    private fun recurso(nombre: String): InputStream = checkNotNull(javaClass.getResourceAsStream("/alertas/$nombre"))

    private fun punto(
        base: PuntoGeo,
        esteM: Double,
    ): PuntoGeo {
        val dLon = Math.toDegrees(esteM / (PuntoGeo.RADIO_TIERRA_M * Math.cos(Math.toRadians(base.lat))))
        return PuntoGeo(base.lat, base.lon + dLon)
    }

    /** Carretera recta al este desde [base] con un hito por km (el [km0] en la base), salvo si [conHitos] es false. */
    private class Carretera(
        val ref: String,
        val base: PuntoGeo,
        val km0: Double,
        val largoM: Int,
        val conHitos: Boolean = true,
    )

    private fun localizador(vararg carreteras: Carretera): LocalizadorPk {
        val vias =
            carreteras.mapIndexed { i, c ->
                val puntos = (0..c.largoM step 500).map { punto(c.base, it.toDouble()) }
                Via(i + 1L, "secondary", null, null, null, SentidoUnico.NO, c.ref, null, puntos)
            }
        val hitos =
            carreteras.filter { it.conHitos }.flatMap { c ->
                (0..c.largoM step 1000).map { HitoKm(c.ref, c.km0 + it / 1000.0, punto(c.base, it.toDouble())) }
            }
        return LocalizadorPk(EjesCarreteras(vias, hitos.takeIf { it.isNotEmpty() }?.let(::IndicePuntosKm)))
    }

    private val baseCat = PuntoGeo(41.80, 2.00)
    private val baseGi = PuntoGeo(43.10, -2.20)
    private val baseBi = PuntoGeo(43.20, -3.00)

    private fun sct(localizador: LocalizadorPk?) =
        LectorDatex.leer(LectorXmlStax(recurso("datex-sct.xml")), cataluna, localizador) as ResultadoDatex.Ok

    private fun trafikoa(localizador: LocalizadorPk?) =
        LectorDatex.leer(LectorXmlStax(recurso("datex-trafikoa.xml")), euskadi, localizador) as ResultadoDatex.Ok

    @Test
    fun `SCT sin coordenadas con carretera y PK se situa en el PK interpolado`() {
        val r = sct(localizador(Carretera("C-352", baseCat, 10.0, 30_000)))

        assertEquals(6, r.incidencias.size)
        assertTrue(r.sinUbicar.isEmpty())
        val i = r.incidencias.single { it.id == "GUID-1526170" }
        assertEquals("C-352", i.carretera)
        assertEquals(17.3, i.pkDesde!!, 1e-9)
        assertEquals(24.3, i.pkHasta!!, 1e-9)
        assertEquals(2, i.puntos.size)
        assertEquals(0.0, i.puntos[0].distanciaA(punto(baseCat, 7_300.0)), 5.0)
        assertEquals(0.0, i.puntos[1].distanciaA(punto(baseCat, 14_300.0)), 5.0)
    }

    @Test
    fun `SCT con una carretera desconocida se descarta y queda el motivo`() {
        val r = sct(localizador(Carretera("C-17", baseCat, 10.0, 30_000)))

        assertEquals(5, r.incidencias.size)
        val d = r.sinUbicar.single()
        assertEquals("GUID-1526170", d.id)
        assertEquals("C-352", d.carretera)
        assertEquals(listOf(17.3, 24.3), d.pkKm)
        assertEquals(MotivoSinUbicar.CARRETERA_DESCONOCIDA, d.motivo)
    }

    @Test
    fun `SCT con un PK fuera de rango se descarta`() {
        // El eje llega al km 20: el 24,3 queda fuera.
        val r = sct(localizador(Carretera("C-352", baseCat, 10.0, 10_000)))

        assertEquals(5, r.incidencias.size)
        assertEquals(MotivoSinUbicar.PK_FUERA_DE_RANGO, r.sinUbicar.single().motivo)
    }

    @Test
    fun `SCT con la carretera sin hitos no se situa con un PK estimado`() {
        val r = sct(localizador(Carretera("C-352", baseCat, 0.0, 30_000, conHitos = false)))

        assertEquals(MotivoSinUbicar.SIN_HITOS, r.sinUbicar.single().motivo)
    }

    @Test
    fun `sin localizador se descarta como siempre y queda el motivo`() {
        val r = sct(null)

        assertEquals(5, r.incidencias.size)
        assertEquals(MotivoSinUbicar.SIN_LOCALIZADOR, r.sinUbicar.single().motivo)
    }

    @Test
    fun `Trafikoa situa las situaciones puntuales por carretera y PK`() {
        val r =
            trafikoa(
                localizador(
                    Carretera("GI-3631", baseGi, 0.0, 12_000),
                    Carretera("BI-635", baseBi, 30.0, 10_000),
                ),
            )

        assertEquals(7, r.incidencias.size)
        assertTrue(r.sinUbicar.isEmpty())
        val accidente = r.incidencias.single { it.id == "GUID_822480" }
        assertEquals(listOf(7.0), listOfNotNull(accidente.pkDesde))
        assertEquals("ARTIKUTZA", accidente.sentido?.uppercase())
        assertEquals(1, accidente.puntos.size)
        assertEquals(0.0, accidente.puntos.single().distanciaA(punto(baseGi, 7_000.0)), 5.0)
        // BI-635 km 35 con el km 30 en la base: a 5 km.
        val averia = r.incidencias.single { it.id == "GUID_822471" }
        assertEquals(0.0, averia.puntos.single().distanciaA(punto(baseBi, 5_000.0)), 5.0)
    }

    @Test
    fun `Trafikoa descarta solo las que no se pueden situar`() {
        val r = trafikoa(localizador(Carretera("GI-3631", baseGi, 0.0, 12_000)))

        assertEquals(6, r.incidencias.size)
        val d = r.sinUbicar.single()
        assertEquals("GUID_822471", d.id)
        assertEquals("BI-635", d.carretera)
        assertEquals(MotivoSinUbicar.CARRETERA_DESCONOCIDA, d.motivo)
    }

    @Test
    fun `lo que se situa fuera de la zona de la fuente tambien se descarta`() {
        // Un eje de C-352 en Mallorca: el PK sale bien, pero cae fuera de la caja de Cataluña.
        val r = sct(localizador(Carretera("C-352", PuntoGeo(39.6, 2.9), 10.0, 30_000)))

        assertEquals(5, r.incidencias.size)
        assertTrue(r.sinUbicar.isEmpty())
    }
}
