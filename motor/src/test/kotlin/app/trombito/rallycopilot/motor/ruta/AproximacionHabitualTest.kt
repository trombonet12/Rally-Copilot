package app.trombito.rallycopilot.motor.ruta

import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * La aproximación habitual: tres viajes que salen de sitios distintos (como las vueltas a casa de Joan desde otras
 * zonas de trabajo) y se juntan en la misma carretera de llegada.
 */
class AproximacionHabitualTest {
    private val plano = ProyeccionPlana(PuntoGeo(39.6, 2.9))

    private fun p(
        x: Double,
        y: Double,
    ) = plano.aPunto(x, y)

    private val destino = p(10_000.0, 0.0)

    /**
     * Viaje que sale de (0, [y0]), llega en línea recta al cruce (unirEn, 0) y sigue por el eje X hasta [finX],
     * con un punto cada 50 m.
     */
    private fun desde(
        y0: Double,
        unirEn: Double = 3_000.0,
        finX: Double = 10_000.0,
    ): List<PuntoGeo> {
        val n = (hypot(unirEn, y0) / PASO_M).toInt()
        val rama = (0..n).map { i -> p(unirEn * i / n, y0 * (1.0 - i.toDouble() / n)) }
        val tronco = (1..((finX - unirEn) / PASO_M).toInt()).map { i -> p(unirEn + PASO_M * i, 0.0) }
        return rama + tronco
    }

    private fun viajes(vararg trazas: List<PuntoGeo>) = trazas.mapIndexed { i, t -> TrazaViaje(i + 1L, t) }

    /** Tres salidas distintas (dos del norte, una del sur) que se juntan a 7 km del destino. */
    private val tresSalidas = viajes(desde(3_000.0), desde(-3_000.0), desde(2_000.0))

    @Test
    fun `tres viajes de salidas distintas dan su tramo final comun`() {
        val habitual = RutaHabitual.buscar(tresSalidas, p(-3_000.0, 0.0), destino)
        assertNotNull(habitual)
        assertEquals(3, habitual!!.viajes)
        assertEquals(7_000.0, habitual.aproximacionM!!, 1.0)
        // El tramo empieza en el cruce y acaba en el destino.
        assertEquals(3_000.0, plano.x(habitual.traza.first()), 100.0)
        assertEquals(10_000.0, plano.x(habitual.traza.last()), 100.0)
    }

    @Test
    fun `con el origen lejos del tramo su primer punto es de paso y los demas van repartidos`() {
        val paso = RutaHabitual.buscar(tresSalidas, p(-3_000.0, 0.0), destino)!!.pasoPor
        assertEquals(5, paso.size)
        assertEquals(3_000.0, plano.x(paso.first()), 100.0)
        assertEquals(paso.map { plano.x(it) }.sorted(), paso.map { plano.x(it) })
    }

    @Test
    fun `con la ruta rapida los puntos de paso van donde el tramo se aparta de ella`() {
        val rapida = (0..200).map { p(it * 50.0, 800.0) }
        val paso = RutaHabitual.buscar(tresSalidas, p(-3_000.0, 0.0), destino, rapida)!!.pasoPor
        assertTrue(paso.size in 3..7)
        assertTrue(paso.all { plano.y(it) < 100.0 })
    }

    @Test
    fun `si el origen esta en el tramo comun es el camino de siempre y no la aproximacion`() {
        // Los tres pasan a menos de un kilómetro del origen: se recortan desde él y son el mismo camino.
        val habitual = RutaHabitual.buscar(tresSalidas, p(6_000.0, 500.0), destino)
        assertNotNull(habitual)
        assertNull(habitual!!.aproximacionM)
        assertEquals(6_000.0, plano.x(habitual.traza.first()), 100.0)
    }

    @Test
    fun `un tramo comun de menos de un kilometro no vale`() {
        val cortos = viajes(*listOf(3_000.0, -3_000.0, 2_000.0).map { desde(it, unirEn = 9_400.0) }.toTypedArray())
        assertNull(AproximacionHabitual.buscar(cortos, p(-3_000.0, 0.0), destino, null))
    }

    @Test
    fun `dos viajes no bastan`() {
        val dos = viajes(desde(3_000.0), desde(-3_000.0))
        assertNull(AproximacionHabitual.buscar(dos, p(-3_000.0, 0.0), destino, null))
    }

    @Test
    fun `un viaje que acaba unos metros antes del destino tambien cuenta`() {
        val v = viajes(desde(3_000.0), desde(-3_000.0), desde(2_000.0, finX = 9_750.0))
        val habitual = AproximacionHabitual.buscar(v, p(-3_000.0, 0.0), destino, null)
        assertNotNull(habitual)
        assertEquals(3, habitual!!.viajes)
    }

    @Test
    fun `los viajes que no acaban en el destino no cuentan`() {
        val v = viajes(desde(3_000.0), desde(-3_000.0), desde(2_000.0, finX = 6_000.0))
        assertNull(AproximacionHabitual.buscar(v, p(-3_000.0, 0.0), destino, null))
    }

    @Test
    fun `si solo quedan unos metros del tramo por delante del origen no se ofrece`() {
        assertNull(AproximacionHabitual.buscar(tresSalidas, p(9_500.0, 100.0), destino, null))
    }

    private companion object {
        const val PASO_M = 50.0
    }
}
