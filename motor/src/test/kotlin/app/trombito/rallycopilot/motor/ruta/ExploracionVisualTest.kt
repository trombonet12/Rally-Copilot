package app.trombito.rallycopilot.motor.ruta

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.longitudMetros
import app.trombito.rallycopilot.motor.vias.IndiceVias
import app.trombito.rallycopilot.motor.vias.SentidoUnico
import app.trombito.rallycopilot.motor.vias.Via
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos

class ExploracionVisualTest {
    private val metrosPorGradoLat = 111_194.9
    private val metrosPorGradoLon = metrosPorGradoLat * cos(Math.toRadians(39.6))

    private fun p(
        este: Double,
        norte: Double,
    ) = PuntoGeo(39.6 + norte / metrosPorGradoLat, 2.9 + este / metrosPorGradoLon)

    private fun este(punto: PuntoGeo): Double = (punto.lon - 2.9) * metrosPorGradoLon

    private fun via(
        id: Long,
        vararg puntos: PuntoGeo,
        clase: String = "residential",
        sentido: SentidoUnico = SentidoUnico.NO,
        ref: String? = null,
    ) = Via(id, clase, null, null, null, sentido, ref, null, puntos.toList())

    private fun explorador(vias: List<Via>) = ExploracionVisual(IndiceVias(vias))

    /** Cuadrícula de [lado] x [lado] nodos con una vía de 100 m por cada arista. */
    private fun cuadricula(lado: Int): List<Via> {
        val vias = ArrayList<Via>()
        var id = 1L
        for (i in 0 until lado) {
            for (j in 0 until lado - 1) {
                vias.add(via(id++, p(j * 100.0, i * 100.0), p((j + 1) * 100.0, i * 100.0)))
                vias.add(via(id++, p(i * 100.0, j * 100.0), p(i * 100.0, (j + 1) * 100.0)))
            }
        }
        return vias
    }

    @Test
    fun `una red conectada tiene conectividad usable`() {
        assertTrue(explorador(cuadricula(6)).conectividadUsable)
    }

    @Test
    fun `vias sueltas no tienen conectividad y no se explora nada`() {
        val sueltas =
            listOf(
                via(1, p(0.0, 0.0), p(100.0, 0.0)),
                via(2, p(0.0, 500.0), p(100.0, 500.0)),
                via(3, p(0.0, 1000.0), p(100.0, 1000.0)),
            )
        val explorador = explorador(sueltas)
        assertFalse(explorador.conectividadUsable)
        assertTrue(explorador.explorar(p(0.0, 0.0), p(100.0, 1000.0)).isEmpty())
    }

    @Test
    fun `sin vias no hay conectividad ni exploracion`() {
        val explorador = ExploracionVisual(IndiceVias(emptyList()))
        assertFalse(explorador.conectividadUsable)
        assertTrue(explorador.explorar(p(0.0, 0.0), p(100.0, 100.0)).isEmpty())
    }

    @Test
    fun `los segmentos salen en orden de descubrimiento desde el origen`() {
        val segmentos = explorador(cuadricula(8)).explorar(p(0.0, 0.0), p(700.0, 700.0))
        assertTrue(segmentos.isNotEmpty())
        assertEquals(segmentos.indices.toList(), segmentos.map { it.orden })
        assertTrue(segmentos.all { it.puntos.size >= 2 })
        // El primer segmento nace en el origen.
        val inicio = segmentos.first().puntos.first()
        assertTrue(inicio.distanciaA(p(0.0, 0.0)) < 1.0)
        // Todo lo que se abre toca algo ya abierto (o el origen): la exploración crece conectada.
        val abiertos = HashSet<PuntoGeo>()
        abiertos.add(p(0.0, 0.0))
        for (s in segmentos) {
            assertTrue("el segmento ${s.orden} no toca lo abierto", abiertos.contains(s.puntos.first()))
            abiertos.addAll(s.puntos)
        }
    }

    @Test
    fun `llega al destino y para`() {
        val destino = p(700.0, 0.0)
        val segmentos = explorador(cuadricula(8)).explorar(p(0.0, 0.0), destino)
        assertTrue(segmentos.any { s -> s.puntos.any { it.distanciaA(destino) < 1.0 } })
        // Rumbo directo: no hace falta abrir media red.
        assertTrue("segmentos: ${segmentos.size}", segmentos.size < 40)
    }

    @Test
    fun `la heuristica empuja la busqueda hacia el destino`() {
        val segmentos = explorador(cuadricula(15)).explorar(p(700.0, 700.0), p(1400.0, 700.0))
        val puntos = segmentos.flatMap { it.puntos }
        assertTrue(puntos.isNotEmpty())
        // Nada se abre por detrás del origen (a más de una manzana).
        assertTrue(puntos.all { este(it) >= 600.0 })
    }

    @Test
    fun `respeta el tope de vias`() {
        val segmentos = explorador(cuadricula(15)).explorar(p(0.0, 0.0), p(1400.0, 1400.0), maxVias = 7)
        assertTrue(segmentos.map { it.viaId }.toSet().size <= 7)
        assertTrue(segmentos.isNotEmpty())
    }

    @Test
    fun `respeta el tope de recorrido`() {
        val segmentos = explorador(cuadricula(15)).explorar(p(0.0, 0.0), p(1400.0, 1400.0), maxMetros = 250.0)
        assertTrue(segmentos.isNotEmpty())
        // Se expande hasta 250 m por la red: como mucho un paso (100 m) más allá.
        assertTrue(segmentos.flatMap { it.puntos }.all { este(it) <= 400.0 })
    }

    @Test
    fun `respeta los sentidos unicos`() {
        val vias =
            listOf(
                via(1, p(0.0, 0.0), p(100.0, 0.0), sentido = SentidoUnico.ADELANTE),
                via(2, p(100.0, 0.0), p(200.0, 0.0)),
                via(3, p(100.0, 0.0), p(100.0, 100.0)),
                via(4, p(0.0, 0.0), p(0.0, 100.0)),
            )
        val segmentos = explorador(vias).explorar(p(100.0, 0.0), p(5000.0, 5000.0))
        val ids = segmentos.map { it.viaId }.toSet()
        assertTrue(ids.containsAll(setOf(2L, 3L)))
        // Desde el extremo final de una vía de sentido único hacia delante no se vuelve por ella.
        assertFalse(1L in ids)
    }

    @Test
    fun `une extremos a menos de 5 m pero no a 10 m`() {
        fun cadena(hueco: Double) =
            listOf(
                via(1, p(0.0, 0.0), p(100.0, 0.0)),
                via(2, p(100.0 + hueco, 0.0), p(200.0 + hueco, 0.0)),
                via(3, p(200.0 + hueco, 0.0), p(300.0 + hueco, 0.0)),
                via(4, p(300.0 + hueco, 0.0), p(400.0 + hueco, 0.0)),
            )
        val unida = explorador(cadena(3.0)).explorar(p(0.0, 0.0), p(1000.0, 0.0))
        assertEquals(setOf(1L, 2L, 3L, 4L), unida.map { it.viaId }.toSet())
        val rota = explorador(cadena(10.0)).explorar(p(0.0, 0.0), p(1000.0, 0.0))
        assertEquals(setOf(1L), rota.map { it.viaId }.toSet())
    }

    @Test
    fun `junta pasos seguidos de una misma via en una polilinea`() {
        val recta = via(1, p(0.0, 0.0), p(100.0, 0.0), p(200.0, 0.0), p(300.0, 0.0))
        val enlace = via(2, p(300.0, 0.0), p(300.0, 100.0))
        val resto = via(3, p(0.0, 0.0), p(0.0, 100.0))
        val segmentos = explorador(listOf(recta, enlace, resto)).explorar(p(0.0, 0.0), p(300.0, 0.0))
        val larga = segmentos.first { it.viaId == 1L }
        assertEquals(4, larga.puntos.size)
    }

    // --- camino probable ---

    private val trazaEste = (0..30).map { p(it * 100.0, 0.0) }

    @Test
    fun `sigue la traza habitual que pasa por aqui hasta 2 km`() {
        val camino = explorador(cuadricula(3)).caminoProbable(p(500.0, 5.0), 90.0, null, listOf(trazaEste))
        assertEquals(2_000.0, camino.longitudMetros(), 25.0)
        assertTrue(este(camino.last()) > este(camino.first()))
        assertEquals(500.0, este(camino.first()), 5.0)
        assertEquals(2_500.0, este(camino.last()), 25.0)
    }

    @Test
    fun `la traza habitual se sigue en el sentido de la marcha`() {
        val camino = explorador(cuadricula(3)).caminoProbable(p(500.0, 0.0), 270.0, null, listOf(trazaEste))
        assertEquals(500.0, camino.longitudMetros(), 10.0)
        assertTrue(este(camino.last()) < este(camino.first()))
    }

    @Test
    fun `una traza perpendicular o lejana no vale`() {
        val explorador = explorador(emptyList())
        assertTrue(explorador.caminoProbable(p(500.0, 0.0), 0.0, null, listOf(trazaEste)).isEmpty())
        assertTrue(explorador.caminoProbable(p(500.0, 80.0), 90.0, null, listOf(trazaEste)).isEmpty())
    }

    @Test
    fun `sin traza continua la via actual y enlaza con la siguiente`() {
        val v1 = via(1, p(0.0, 0.0), p(1_000.0, 0.0), clase = "secondary", ref = "MA-1")
        val v2 = via(2, p(1_000.0, 0.0), p(3_000.0, 0.0), clase = "secondary", ref = "MA-1")
        val lateral = via(3, p(1_000.0, 0.0), p(1_000.0, 1_000.0), clase = "residential")
        val explorador = explorador(listOf(v1, v2, lateral))
        val camino = explorador.caminoProbable(p(500.0, 0.0), 90.0, v1, emptyList())
        assertEquals(2_000.0, camino.longitudMetros(), 25.0)
        assertEquals(2_500.0, este(camino.last()), 25.0)
    }

    @Test
    fun `sin via actual usa la mas cercana al rumbo`() {
        val v1 = via(1, p(0.0, 0.0), p(1_000.0, 0.0), clase = "secondary")
        val camino = explorador(listOf(v1)).caminoProbable(p(500.0, 3.0), 90.0, null, emptyList())
        assertEquals(500.0, camino.longitudMetros(), 10.0)
        assertTrue(este(camino.last()) > este(camino.first()))
    }

    @Test
    fun `contra la marcha de la via va hacia atras`() {
        val v1 = via(1, p(0.0, 0.0), p(1_000.0, 0.0), clase = "secondary")
        val camino = explorador(listOf(v1)).caminoProbable(p(500.0, 0.0), 270.0, v1, emptyList())
        assertEquals(500.0, camino.longitudMetros(), 10.0)
        assertEquals(0.0, este(camino.last()), 5.0)
    }

    @Test
    fun `no enlaza con una via que gira demasiado`() {
        val v1 = via(1, p(0.0, 0.0), p(1_000.0, 0.0), clase = "secondary")
        val perpendicular = via(2, p(1_000.0, 0.0), p(1_000.0, 2_000.0), clase = "secondary")
        val camino = explorador(listOf(v1, perpendicular)).caminoProbable(p(500.0, 0.0), 90.0, v1, emptyList())
        assertEquals(500.0, camino.longitudMetros(), 10.0)
    }

    @Test
    fun `sin traza ni via no hay camino probable`() {
        assertTrue(explorador(emptyList()).caminoProbable(p(0.0, 0.0), 90.0, null, emptyList()).isEmpty())
    }

    @Test
    fun `la llegada cuenta por la cercania al segmento y no solo al vertice`() {
        // Una recta de 2 km con vertices cada 400 m: el destino cae a 20 m de la recta, lejos de cualquier vertice.
        val recta = (0..5).map { p(it * 400.0, 0.0) }
        val vias = listOf(via(1, *recta.toTypedArray()), via(2, p(0.0, 0.0), p(0.0, 100.0)))
        val segmentos = explorador(vias).explorar(p(0.0, 0.0), p(1_000.0, 20.0))
        val ultimo = segmentos.last().puntos.last()
        // Para al cruzar el segmento 800-1200 m: no sigue hasta el final de la vía.
        assertTrue(este(ultimo) <= 1_200.0 + 1.0)
    }

    @Test
    fun `viaSeguida da la via por la que se circula y null lejos de toda via`() {
        val v1 = via(1, p(0.0, 0.0), p(1_000.0, 0.0), clase = "secondary")
        val explorador = explorador(listOf(v1))
        assertEquals(1L, explorador.viaSeguida(p(500.0, 3.0), 90.0)?.id)
        assertEquals(null, explorador.viaSeguida(p(500.0, 500.0), 90.0))
    }

    @Test
    fun `una busqueda cancelada se abandona pronto y no devuelve nada`() {
        val explorador = explorador(cuadricula(60))
        val lejos = p(50_000.0, 50_000.0)
        var consultas = 0
        val resultado =
            explorador.explorar(p(0.0, 0.0), lejos, maxVias = 100_000, cancelado = { ++consultas >= 2 })
        assertTrue(resultado.isEmpty())
        assertEquals(2, consultas)
        // Sin cancelar, la misma busqueda sí da segmentos.
        assertTrue(explorador.explorar(p(0.0, 0.0), lejos, maxVias = 100_000).isNotEmpty())
    }

    @Test
    fun `con pasillo la exploracion no sale de las rutas`() {
        val explorador = explorador(cuadricula(40))
        val ruta = listOf(p(0.0, 0.0), p(3_900.0, 0.0))
        val destino = p(3_900.0, 3_900.0)

        fun norteMax(segmentos: List<SegmentoExploracion>) =
            segmentos.maxOf { s -> s.puntos.maxOf { (it.lat - 39.6) * metrosPorGradoLat } }

        val libre = explorador.explorar(p(0.0, 0.0), destino, maxVias = 100_000)
        val acotada =
            explorador.explorar(
                p(0.0, 0.0),
                destino,
                maxVias = 100_000,
                pasillo = PasilloExploracion(listOf(ruta), 250.0),
            )

        assertTrue("sin pasillo se abre hacia el destino: ${norteMax(libre)}", norteMax(libre) > 1_000.0)
        assertTrue(acotada.isNotEmpty())
        assertTrue("con pasillo no pasa de ~250 m: ${norteMax(acotada)}", norteMax(acotada) <= 251.0)
    }
}
