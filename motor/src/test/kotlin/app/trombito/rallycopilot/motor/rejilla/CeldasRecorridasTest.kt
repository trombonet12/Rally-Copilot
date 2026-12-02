package app.trombito.rallycopilot.motor.rejilla

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.longitudMetros
import app.trombito.rallycopilot.motor.notas.TrazasDePrueba
import app.trombito.rallycopilot.motor.tramos.Conduccion
import app.trombito.rallycopilot.motor.tramos.assertCerca
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CeldasRecorridasTest {
    /** Carretera recta de 6 km hacia el norte, partida en tres celdas de 2 km en sentido creciente. */
    private val carretera = TrazasDePrueba.recta(6000.0)
    private val a = celda("es.07.ma-10.c.001", Conduccion.subtraza(carretera, 0.0, 2000.0))
    private val b = celda("es.07.ma-10.c.002", Conduccion.subtraza(carretera, 2000.0, 4000.0))
    private val c = celda("es.07.ma-10.c.003", Conduccion.subtraza(carretera, 4000.0, 6000.0))

    /** La misma carretera de vuelta (hacia el sur): la celda de sentido decreciente del primer tramo. */
    private val sur = carretera.reversed()
    private val aVuelta =
        celda("es.07.ma-10.d.001", Conduccion.subtraza(sur, 4000.0, 6000.0), SentidoCelda.DECRECIENTE)

    private fun celda(
        id: String,
        traza: List<PuntoGeo>,
        sentido: SentidoCelda = SentidoCelda.CRECIENTE,
    ) = CeldaRejilla(id, "Ma-10", sentido, null, null, null, traza.longitudMetros(), "huella-$id", traza)

    private fun ids(recorridas: List<CeldaRecorrida>) = recorridas.map { it.celda.id }

    @Test
    fun `un viaje que recorre la carretera entera devuelve sus tres celdas en orden con su pasada`() {
        val viaje = Conduccion.muestrear(carretera, 72.0) // 20 m/s
        val recorridas = CeldasRecorridas.calcular(viaje, listOf(c, b, a, aVuelta))

        assertEquals(listOf(a.id, b.id, c.id), ids(recorridas))
        recorridas.forEachIndexed { i, r ->
            assertEquals(r.celda.id, r.pasada.tramoId)
            assertCerca(99_500, r.pasada.totalMs, 2.0) // 1990 m hasta la meta, a 20 m/s
            assertCerca(i * 100_000L, r.inicioMs, 2.0)
            assertEquals(
                0.0,
                r.pasada.tiempos
                    .first()
                    .distanciaM,
                1e-9,
            )
            assertEquals(
                0L,
                r.pasada.tiempos
                    .first()
                    .tMs,
            )
        }
    }

    @Test
    fun `una celda recorrida a medias no cuenta`() {
        // Empieza a 100 m de la salida de A (no entra) y acaba pasada la meta de B.
        val empiezaDentro = Conduccion.muestrear(carretera, 72.0, desdeM = 100.0, hastaM = 4500.0)
        assertEquals(listOf(b.id), ids(CeldasRecorridas.calcular(empiezaDentro, listOf(a, b, c))))

        // Acaba a 100 m de la meta de A: la celda es candidata pero no llega a la meta.
        val acabaDentro = Conduccion.muestrear(carretera, 72.0, hastaM = 1900.0)
        assertTrue(CeldasRecorridas.calcular(acabaDentro, listOf(a, b, c)).isEmpty())
    }

    @Test
    fun `solo cuentan las celdas de las que se sale y se llega al final`() {
        val viaje = Conduccion.muestrear(carretera, 72.0, desdeM = 1000.0, hastaM = 5000.0)
        assertEquals(listOf(b.id), ids(CeldasRecorridas.calcular(viaje, listOf(a, b, c))))
    }

    @Test
    fun `recorrer la carretera al reves no cuenta las celdas del otro sentido`() {
        val deVuelta = Conduccion.muestrear(sur, 72.0)
        val recorridas = CeldasRecorridas.calcular(deVuelta, listOf(a, b, c, aVuelta))
        assertEquals(listOf(aVuelta.id), ids(recorridas))
    }

    @Test
    fun `dos pasadas por la misma celda dan dos resultados con su inicio`() {
        val primera = Conduccion.muestrear(carretera, 72.0, hastaM = 2000.0)
        val segunda = Conduccion.muestrear(carretera, 54.0, t0Ms = 1_000_000, hastaM = 2000.0)
        val recorridas = CeldasRecorridas.calcular(primera + segunda, listOf(a))

        assertEquals(listOf(a.id, a.id), ids(recorridas))
        assertCerca(99_500, recorridas[0].pasada.totalMs, 2.0)
        assertCerca(1_000_000, recorridas[1].inicioMs, 2.0)
        assertCerca(132_667, recorridas[1].pasada.totalMs, 3.0) // 1990 m a 15 m/s
    }

    @Test
    fun `sin celdas ni recorrido no hay nada y un id repetido no rompe`() {
        val viaje = Conduccion.muestrear(carretera, 72.0, hastaM = 2000.0)
        assertTrue(CeldasRecorridas.calcular(viaje, emptyList()).isEmpty())
        assertTrue(CeldasRecorridas.calcular(emptyList(), listOf(a)).isEmpty())
        assertTrue(CeldasRecorridas.calcular(viaje.take(1), listOf(a)).isEmpty())
        assertEquals(listOf(a.id), ids(CeldasRecorridas.calcular(viaje, listOf(a, a))))
    }

    @Test
    fun `una celda lejos del recorrido ni se considera`() {
        val lejos = celda("es.07.ma-20.c.001", TrazasDePrueba.enPlano(listOf(5000.0 to 0.0, 5000.0 to 2000.0)))
        val viaje = Conduccion.muestrear(carretera, 72.0, hastaM = 2000.0)
        assertEquals(listOf(a.id), ids(CeldasRecorridas.calcular(viaje, listOf(lejos, a))))
    }
}
