package app.trombito.rallycopilot.motor.ruta

import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RutaHabitualTest {
    private val plano = ProyeccionPlana(PuntoGeo(39.6, 2.9))

    private fun p(
        x: Double,
        y: Double,
    ) = plano.aPunto(x, y)

    /** Camino de la casa (0, 0) a un destino a 10 km al este, abombado [curvaM] metros al norte en medio. */
    private fun camino(curvaM: Double): List<PuntoGeo> =
        (0..200).map { i ->
            val x = i * 50.0
            val y = curvaM * (1.0 - Math.abs(x - 5_000.0) / 5_000.0)
            p(x, y)
        }

    private val destino = p(10_000.0, 0.0)
    private val casa = p(0.0, 0.0)

    private fun viaje(
        id: Long,
        puntos: List<PuntoGeo>,
    ) = TrazaViaje(id, puntos)

    @Test
    fun `tres viajes por el mismo camino dan el camino habitual`() {
        val viajes = (1L..3L).map { viaje(it, camino(2_000.0)) }
        val habitual = RutaHabitual.buscar(viajes, casa, destino)
        assertNotNull(habitual)
        assertEquals(3, habitual!!.viajes)
        assertTrue(habitual.pasoPor.size in 3..6)
    }

    @Test
    fun `dos viajes no bastan`() {
        val viajes = (1L..2L).map { viaje(it, camino(2_000.0)) }
        assertNull(RutaHabitual.buscar(viajes, casa, destino))
    }

    @Test
    fun `caminos distintos gana el mayoritario si llega a tres`() {
        val viajes =
            listOf(
                viaje(1, camino(2_000.0)),
                viaje(2, camino(0.0)),
                viaje(3, camino(2_000.0)),
                viaje(4, camino(0.0)),
                viaje(5, camino(2_000.0)),
            )
        val habitual = RutaHabitual.buscar(viajes, casa, destino)
        assertNotNull(habitual)
        assertEquals(3, habitual!!.viajes)
        // El camino abombado pasa a ~2 km al norte de la recta en su punto medio.
        assertTrue(habitual.traza.any { plano.y(it) > 1_500.0 })
    }

    @Test
    fun `caminos distintos sin mayoritario de tres no dan nada`() {
        val viajes =
            listOf(
                viaje(1, camino(2_000.0)),
                viaje(2, camino(0.0)),
                viaje(3, camino(2_000.0)),
                viaje(4, camino(0.0)),
            )
        assertNull(RutaHabitual.buscar(viajes, casa, destino))
    }

    @Test
    fun `los viajes a otro destino no cuentan`() {
        val otro = (0..200).map { i -> p(i * 50.0, 0.0) }
        val viajes = (1L..3L).map { viaje(it, otro) }
        assertNull(RutaHabitual.buscar(viajes, casa, p(10_000.0, 3_000.0)))
    }

    @Test
    fun `el destino admite hasta 300 metros de diferencia`() {
        val viajes = (1L..3L).map { viaje(it, camino(0.0)) }
        assertNotNull(RutaHabitual.buscar(viajes, casa, p(10_000.0, 280.0)))
        assertNull(RutaHabitual.buscar(viajes, casa, p(10_000.0, 350.0)))
    }

    @Test
    fun `un origen a mas de un kilometro del camino pero con la salida a menos de cinco se engancha por la salida`() {
        val viajes = (1L..3L).map { viaje(it, camino(0.0)) }
        val habitual = RutaHabitual.buscar(viajes, p(0.0, 1_500.0), destino)
        assertNotNull(habitual)
        assertEquals(3, habitual!!.viajes)
        // El primer punto de paso es la salida del viaje: Valhalla une el hueco entre el origen y ella.
        assertEquals(5, habitual.pasoPor.size)
        assertTrue(plano.x(habitual.pasoPor.first()) < 50.0 && Math.abs(plano.y(habitual.pasoPor.first())) < 50.0)
        assertNull(habitual.aproximacionM)
    }

    @Test
    fun `un origen a menos de un kilometro no fuerza el punto de salida`() {
        val viajes = (1L..3L).map { viaje(it, camino(0.0)) }
        assertEquals(4, RutaHabitual.buscar(viajes, p(0.0, 800.0), destino)!!.pasoPor.size)
    }

    @Test
    fun `un origen a mas de cinco kilometros recibe la aproximacion con el tramo comun entero`() {
        val viajes = (1L..3L).map { viaje(it, camino(0.0)) }
        val habitual = RutaHabitual.buscar(viajes, p(0.0, 6_000.0), destino)
        assertNotNull(habitual)
        assertEquals(10_000.0, habitual!!.aproximacionM!!, 1.0)
        assertTrue(plano.x(habitual.pasoPor.first()) < 50.0)
    }

    @Test
    fun `el agrupado no es voraz y un pivote central une trazas que el primero no alcanza`() {
        // La primera y la tercera distan unos 93 m (no son el mismo camino), pero la segunda queda a ~46 m de ambas.
        val viajes =
            listOf(0.0, 50.0, 100.0).mapIndexed { i, dy ->
                viaje(i + 1L, camino(2_000.0).map { p(plano.x(it), plano.y(it) + dy) })
            }
        assertEquals(3, RutaHabitual.buscar(viajes, casa, destino)?.viajes)
    }

    @Test
    fun `analizar cuenta las trazas, las validas y el grupo mayor`() {
        val otro = (0..200).map { i -> p(i * 50.0, 3_000.0) }
        val viajes = (1L..3L).map { viaje(it, camino(2_000.0)) } + viaje(4, otro)
        val analisis = RutaHabitual.analizar(viajes, casa, destino)
        assertEquals(4, analisis.trazas)
        assertEquals(3, analisis.validas)
        assertEquals(3, analisis.grupo)
        assertNotNull(analisis.camino)
    }

    @Test
    fun `analizar sin camino da las cifras igualmente`() {
        val analisis = RutaHabitual.analizar((1L..2L).map { viaje(it, camino(0.0)) }, casa, destino)
        assertEquals(2, analisis.trazas)
        assertEquals(2, analisis.validas)
        assertEquals(2, analisis.grupo)
        assertNull(analisis.camino)
    }

    @Test
    fun `el camino se engancha donde esta el origen actual`() {
        val viajes = (1L..3L).map { viaje(it, camino(0.0)) }
        val habitual = RutaHabitual.buscar(viajes, p(3_000.0, 100.0), destino)
        assertNotNull(habitual)
        assertTrue(plano.x(habitual!!.traza.first()) in 2_800.0..3_200.0)
    }

    @Test
    fun `una traza desviada menos de 60 metros cuenta como el mismo camino`() {
        val viajes =
            listOf(
                viaje(1, camino(2_000.0)),
                viaje(2, camino(2_000.0).map { p(plano.x(it), plano.y(it) + 30.0) }),
                viaje(3, camino(2_000.0).map { p(plano.x(it), plano.y(it) - 30.0) }),
            )
        assertEquals(3, RutaHabitual.buscar(viajes, casa, destino)?.viajes)
    }

    @Test
    fun `los puntos de paso se ponen donde el camino se aparta de la rapida`() {
        val viajes = (1L..3L).map { viaje(it, camino(2_000.0)) }
        val rapida = camino(0.0)
        val paso = RutaHabitual.buscar(viajes, casa, destino, rapida)!!.pasoPor
        assertTrue(paso.size in 3..6)
        // Todos fuera de la rapida salvo, como mucho, los de los extremos del desvio.
        assertTrue(paso.count { plano.y(it) > 100.0 } >= paso.size - 2)
        // En orden a lo largo del camino.
        assertEquals(paso.map { plano.x(it) }.sorted(), paso.map { plano.x(it) })
    }

    @Test
    fun `sin rapida los puntos de paso van equiespaciados`() {
        val viajes = (1L..3L).map { viaje(it, camino(0.0)) }
        val paso = RutaHabitual.buscar(viajes, casa, destino)!!.pasoPor
        assertEquals(4, paso.size)
        assertEquals(listOf(2_000.0, 4_000.0, 6_000.0, 8_000.0), paso.map { Math.round(plano.x(it) / 100.0) * 100.0 })
    }

    @Test
    fun `una traza de un solo punto o vacia se ignora`() {
        val viajes = listOf(viaje(1, emptyList()), viaje(2, listOf(destino))) + (3L..5L).map { viaje(it, camino(0.0)) }
        assertEquals(3, RutaHabitual.buscar(viajes, casa, destino)?.viajes)
    }
}
