package app.trombito.rallycopilot.motor.vias

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalizadorPkTest {
    private val base = PuntoGeo(41.80, 2.00)

    /** Punto a [esteM] metros al este de [base]. */
    private fun punto(esteM: Double): PuntoGeo {
        val dLon = Math.toDegrees(esteM / (PuntoGeo.RADIO_TIERRA_M * Math.cos(Math.toRadians(base.lat))))
        return PuntoGeo(base.lat, base.lon + dLon)
    }

    /** Vía recta hacia el este, un punto cada 500 m. */
    private fun via(
        ref: String?,
        largoM: Int,
        id: Long = 1,
    ): Via {
        val puntos = (0..largoM step 500).map { punto(it.toDouble()) }
        return Via(id, "secondary", null, null, null, SentidoUnico.NO, ref, null, puntos)
    }

    /** Un hito por kilómetro: km0 en el origen de la vía. */
    private fun hitos(
        ref: String,
        km0: Double,
        largoM: Int,
    ) = (0..largoM step 1000).map { HitoKm(ref, km0 + it / 1000.0, punto(it.toDouble())) }

    private fun localizador(
        vias: List<Via>,
        hitos: List<HitoKm> = emptyList(),
    ) = LocalizadorPk(EjesCarreteras(vias, hitos.takeIf { it.isNotEmpty() }?.let(::IndicePuntosKm)))

    private fun UbicacionPk.situada() = (this as UbicacionPk.Situada).punto

    private fun UbicacionPk.motivo() = (this as UbicacionPk.NoSituada).motivo

    @Test
    fun `carretera y PK con hitos dan la coordenada interpolada`() {
        val l = localizador(listOf(via("C-352", 30_000)), hitos("C-352", 10.0, 30_000))

        // km 17,3 = 7,3 km desde el hito del km 10.
        assertEquals(0.0, l.situar("C-352", 17.3).situada().distanciaA(punto(7_300.0)), 5.0)
        assertEquals(0.0, l.situar("C-352", 10.0).situada().distanciaA(punto(0.0)), 5.0)
    }

    @Test
    fun `la carretera se compara sin mayusculas ni guiones`() {
        val l = localizador(listOf(via("C-352", 30_000)), hitos("C-352", 10.0, 30_000))

        assertEquals(0.0, l.situar("c 352", 20.0).situada().distanciaA(punto(10_000.0)), 5.0)
    }

    @Test
    fun `una carretera que no esta en la region se descarta`() {
        val l = localizador(listOf(via("C-352", 30_000)), hitos("C-352", 10.0, 30_000))

        assertEquals(MotivoSinUbicar.CARRETERA_DESCONOCIDA, l.situar("C-17", 20.0).motivo())
        assertEquals(MotivoSinUbicar.SIN_CARRETERA, l.situar(null, 20.0).motivo())
    }

    @Test
    fun `un PK fuera de los extremos de la carretera se descarta`() {
        val l = localizador(listOf(via("C-352", 10_000)), hitos("C-352", 10.0, 10_000))

        assertEquals(MotivoSinUbicar.PK_FUERA_DE_RANGO, l.situar("C-352", 24.3).motivo())
        assertEquals(MotivoSinUbicar.PK_FUERA_DE_RANGO, l.situar("C-352", 3.0).motivo())
        assertEquals(MotivoSinUbicar.PK_FUERA_DE_RANGO, l.situar("C-352", Double.NaN).motivo())
    }

    @Test
    fun `un PK un poco pasado del extremo se acepta por tolerancia`() {
        val l = localizador(listOf(via("C-352", 10_000)), hitos("C-352", 10.0, 10_000))

        assertTrue(l.situar("C-352", 20.2) is UbicacionPk.Situada)
    }

    @Test
    fun `sin hitos el PK es una estimacion y no se usa para situar`() {
        val l = localizador(listOf(via("C-352", 30_000)))

        assertEquals(MotivoSinUbicar.SIN_HITOS, l.situar("C-352", 17.3).motivo())
    }

    @Test
    fun `con el km decreciente hacia el este tambien situa bien`() {
        val sentidoInverso = (0..30_000 step 1000).map { HitoKm("C-352", 40.0 - it / 1000.0, punto(it.toDouble())) }
        val l = localizador(listOf(via("C-352", 30_000)), sentidoInverso)

        // km 32,7 queda a 7,3 km del origen de OSM (km 40 al oeste).
        assertEquals(0.0, l.situar("C-352", 32.7).situada().distanciaA(punto(7_300.0)), 5.0)
    }
}
