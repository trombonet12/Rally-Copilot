package app.trombito.rallycopilot.motor.comunidad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class ClasificacionGrupoTest {
    private fun pasada(
        autor: String,
        totalMs: Long,
        dia: String = "2026-12-02",
        celda: String = "es.07.ma-10.c.012",
        huella: String = "a1b2c3d4",
    ) = PasadaCompartida(
        celda = celda,
        huella = huella,
        dia = dia,
        totalMs = totalMs,
        marcas = listOf(MarcaCompartida(0, 0), MarcaCompartida(100, totalMs)),
        autor = autor,
        seudonimo = "P-$autor".take(Identidad.MAX_SEUDONIMO),
        color = PaletaMiembros.colores[0],
    )

    private val ana = "aaaaaaaaaaaaaaaa"
    private val bea = "bbbbbbbbbbbbbbbb"
    private val cris = "cccccccccccccccc"

    @Test
    fun `sin pasadas no hay clasificacion`() {
        assertTrue(ClasificacionGrupo.clasificar(emptyList()).isEmpty())
        assertNull(ClasificacionGrupo.puestoDe(emptyList(), ana))
        assertNull(ClasificacionGrupo.distanciaAlLiderMs(emptyList(), ana))
    }

    @Test
    fun `ordena por tiempo total y calcula la distancia al lider`() {
        val tabla =
            ClasificacionGrupo.clasificar(listOf(pasada(bea, 62_500), pasada(ana, 61_000), pasada(cris, 61_800)))
        assertEquals(listOf(ana, cris, bea), tabla.map { it.autor })
        assertEquals(listOf(1, 2, 3), tabla.map { it.posicion })
        assertEquals(listOf(0L, 800L, 1500L), tabla.map { it.distanciaAlLiderMs })
        assertEquals(listOf(61_000L, 61_800L, 62_500L), tabla.map { it.pasada.totalMs })
    }

    @Test
    fun `cuenta solo la mejor pasada de cada autor`() {
        val tabla =
            ClasificacionGrupo.clasificar(
                listOf(
                    pasada(ana, 63_000, "2026-11-01"),
                    pasada(bea, 62_000),
                    pasada(ana, 61_000, "2026-12-01"),
                    pasada(ana, 64_000),
                ),
            )
        assertEquals(listOf(ana, bea), tabla.map { it.autor })
        assertEquals(61_000L, tabla[0].pasada.totalMs)
        assertEquals(1000L, tabla[1].distanciaAlLiderMs)
    }

    @Test
    fun `puesto y distancia de un autor`() {
        val pasadas = listOf(pasada(ana, 61_000), pasada(bea, 62_500), pasada(cris, 61_800))
        assertEquals(1, ClasificacionGrupo.puestoDe(pasadas, ana)!!.posicion)
        assertEquals(3, ClasificacionGrupo.puestoDe(pasadas, bea)!!.posicion)
        assertEquals(0L, ClasificacionGrupo.distanciaAlLiderMs(pasadas, ana))
        assertEquals(800L, ClasificacionGrupo.distanciaAlLiderMs(pasadas, cris))
        assertEquals(1500L, ClasificacionGrupo.distanciaAlLiderMs(pasadas, bea))
        assertNull(ClasificacionGrupo.puestoDe(pasadas, "dddddddddddddddd"))
        assertNull(ClasificacionGrupo.distanciaAlLiderMs(pasadas, "dddddddddddddddd"))
    }

    @Test
    fun `los empates se deshacen por el dia mas antiguo y luego por el autor, igual en todos los moviles`() {
        val pasadas =
            listOf(
                pasada(cris, 60_000, "2026-12-02"),
                pasada(bea, 60_000, "2026-12-02"),
                pasada(ana, 60_000, "2026-12-03"),
            )
        val esperado = listOf(bea, cris, ana)
        assertEquals(esperado, ClasificacionGrupo.clasificar(pasadas).map { it.autor })
        assertEquals(esperado, ClasificacionGrupo.clasificar(pasadas.reversed()).map { it.autor })
        assertEquals(listOf(1, 2, 3), ClasificacionGrupo.clasificar(pasadas).map { it.posicion })
        assertEquals(listOf(0L, 0L, 0L), ClasificacionGrupo.clasificar(pasadas).map { it.distanciaAlLiderMs })
    }

    @Test
    fun `el resultado no depende del orden de llegada`() {
        val pasadas =
            listOf(
                pasada(ana, 61_000),
                pasada(bea, 62_500),
                pasada(cris, 61_800),
                pasada(ana, 70_000),
                pasada(bea, 62_500, "2026-12-01"),
            )
        val esperado = ClasificacionGrupo.clasificar(pasadas)
        assertEquals(esperado, ClasificacionGrupo.clasificar(pasadas.reversed()))
        assertEquals(esperado, ClasificacionGrupo.clasificar(pasadas.shuffled(Random(7))))
    }

    @Test
    fun `no mezcla celdas ni huellas distintas`() {
        assertThrows(IllegalArgumentException::class.java) {
            ClasificacionGrupo.clasificar(listOf(pasada(ana, 1000), pasada(bea, 1000, huella = "otra")))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ClasificacionGrupo.clasificar(listOf(pasada(ana, 1000), pasada(bea, 1000, celda = "es.07.ma-10.c.013")))
        }
    }

    @Test
    fun `un unico autor es lider a cero`() {
        val tabla = ClasificacionGrupo.clasificar(listOf(pasada(ana, 61_000)))
        assertEquals(1, tabla.size)
        assertEquals(0L, tabla[0].distanciaAlLiderMs)
        assertEquals(1, tabla[0].posicion)
    }
}
