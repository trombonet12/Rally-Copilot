package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.ui.geometry.Offset
import app.trombito.rallycopilot.domain.comunidad.ClasificacionCelda
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.ResumenGrupo
import app.trombito.rallycopilot.domain.comunidad.TrazaCelda
import app.trombito.rallycopilot.motor.comunidad.MarcaCompartida
import app.trombito.rallycopilot.motor.comunidad.PasadaCompartida
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lo que cuenta el ranking de un grupo y cómo se pone en el mapa, sin pintar nada. */
class RankingGrupoTest {
    private val yo = EjemploComunidad.yo
    private val ana = EjemploComunidad.ana
    private val luis = EjemploComunidad.luis
    private val grupo = EjemploComunidad.grupo(miembros = listOf(yo, ana, luis))

    private fun celda(
        id: String,
        vararg tiempos: Pair<Miembro, Long>,
    ): ClasificacionCelda {
        val lider = tiempos.first().second
        val puestos = tiempos.mapIndexed { i, (m, t) -> EjemploComunidad.puesto(i + 1, m, t, lider) }
        return ClasificacionCelda(id, "Tramo $id", puestos)
    }

    private val resumen =
        ResumenGrupo(
            grupo = grupo,
            lideres =
                listOf(
                    celda("c1", ana to 80_000L, yo to 82_000L),
                    celda("c2", ana to 90_000L),
                    celda("c3", yo to 70_000L, ana to 71_000L, luis to 75_000L),
                ),
            ultimos = emptyList(),
            rejilla =
                listOf(
                    TrazaCelda("c1", listOf(PuntoGeo(39.50, 2.60), PuntoGeo(39.50, 2.70))),
                    TrazaCelda("c2", listOf(PuntoGeo(39.60, 2.60), PuntoGeo(39.60, 2.70))),
                    TrazaCelda("c3", listOf(PuntoGeo(39.70, 2.60), PuntoGeo(39.70, 2.70))),
                    TrazaCelda("c4", listOf(PuntoGeo(39.80, 2.60), PuntoGeo(39.80, 2.70))),
                ),
        )

    @Test
    fun `cada miembro cuenta sus records y los tramos que lidera, ordenados por liderazgo`() {
        val e = estadisticasMiembros(resumen, emptySet())

        assertEquals(listOf(ana.autor, yo.autor, luis.autor), e.map { it.miembro.autor })
        assertEquals(2, e[0].lidera)
        assertEquals(3, e[0].records)
        assertEquals(1, e[1].lidera)
        assertEquals(2, e[1].records)
        assertEquals(0, e[2].lidera)
        assertEquals(1, e[2].records)
    }

    @Test
    fun `un miembro bloqueado va al final y se marca`() {
        val e = estadisticasMiembros(resumen, setOf(ana.autor))

        assertEquals(ana.autor, e.last().miembro.autor)
        assertTrue(e.last().bloqueado)
        assertFalse(e.first().bloqueado)
    }

    @Test
    fun `el lider del grupo es quien mas tramos lidera y no hay sin tiempos`() {
        val lider = liderDelGrupo(resumen)

        assertEquals(ana.autor, lider?.miembro?.autor)
        assertEquals(2, lider?.lidera)
        assertEquals(3, lider?.tramos)
        assertNull(liderDelGrupo(resumen.copy(lideres = emptyList())))
        assertNull(liderDelGrupo(null))
    }

    @Test
    fun `las celdas del mapa llevan el color de su lider y las sin tiempos van sin color`() {
        val celdas = celdasDelMapa(resumen).associateBy { it.id }

        assertEquals(ana.color, celdas.getValue("c1").color)
        assertEquals(ana.color, celdas.getValue("c2").color)
        assertEquals(yo.color, celdas.getValue("c3").color)
        assertNull(celdas.getValue("c4").color)
    }

    @Test
    fun `la proyeccion cabe en el lienzo con margen, con el norte arriba y sin deformar`() {
        val celdas = celdasDelMapa(resumen)
        val caja = checkNotNull(CajaMapa.de(celdas))
        val proyector = caja.proyector(400f, 600f, 20f)

        val todos = celdas.flatMap { c -> c.puntos.map { proyector.offset(it) } }

        assertTrue(todos.all { it.x in 19.9f..380.1f && it.y in 19.9f..580.1f })
        val norte = proyector.offset(PuntoGeo(39.80, 2.65))
        val sur = proyector.offset(PuntoGeo(39.50, 2.65))
        assertTrue(norte.y < sur.y)
    }

    @Test
    fun `sin puntos no hay caja`() {
        assertNull(CajaMapa.de(emptyList()))
        assertNull(CajaMapa.de(listOf(CeldaMapa("x", emptyList(), null))))
    }

    @Test
    fun `proyectar quita los puntos pegados y aguanta una celda de un solo punto`() {
        val celdas =
            listOf(
                CeldaMapa("a", listOf(PuntoGeo(39.5, 2.6), PuntoGeo(39.5, 2.6), PuntoGeo(39.5, 2.7)), ana.color),
                CeldaMapa("b", listOf(PuntoGeo(39.6, 2.6)), null),
            )
        val proyector = checkNotNull(CajaMapa.de(celdas)).proyector(400f, 400f, 10f)

        val proyectadas = proyectarCeldas(celdas, proyector).associateBy { it.id }

        assertEquals(2, proyectadas.getValue("a").puntos.size)
        assertEquals(2, proyectadas.getValue("b").puntos.size)
    }

    @Test
    fun `un toque coge la celda con tiempos mas cercana y no las sin tiempos ni las lejanas`() {
        val celdas =
            listOf(
                CeldaProyectada("a", ana.color, listOf(Offset(0f, 0f), Offset(100f, 0f))),
                CeldaProyectada("b", yo.color, listOf(Offset(0f, 30f), Offset(100f, 30f))),
                CeldaProyectada("sin", null, listOf(Offset(0f, 60f), Offset(100f, 60f))),
            )

        assertEquals("a", celdaMasCercana(celdas, Offset(50f, 5f), 28f))
        assertEquals("b", celdaMasCercana(celdas, Offset(50f, 25f), 28f))
        assertNull(celdaMasCercana(celdas, Offset(50f, 62f), 10f))
        assertNull(celdaMasCercana(celdas, Offset(50f, 200f), 28f))
        assertNotNull(celdaMasCercana(celdas, Offset(150f, 0f), 60f))
    }

    @Test
    fun `una pasada es tiempo lider si es el primer puesto de su celda`() {
        fun pasada(
            celda: String,
            autor: Miembro,
            totalMs: Long,
        ) = PasadaCompartida(
            celda,
            "h",
            "2026-11-20",
            totalMs,
            listOf(MarcaCompartida(0, 0), MarcaCompartida(1000, totalMs)),
            autor.autor,
            autor.seudonimo,
            autor.color,
        )

        assertTrue(esTiempoLider(pasada("c1", ana, 80_000L), resumen))
        assertFalse(esTiempoLider(pasada("c1", yo, 82_000L), resumen))
        assertFalse(esTiempoLider(pasada("c9", ana, 80_000L), resumen))
    }

    @Test
    fun `el dia se escribe en español y lo raro se deja tal cual`() {
        assertEquals("20 nov 2026", formatoDia("2026-11-20").replace(".", ""))
        assertEquals("ayer", formatoDia("ayer"))
    }
}
