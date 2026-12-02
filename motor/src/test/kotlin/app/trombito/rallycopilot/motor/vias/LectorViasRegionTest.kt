package app.trombito.rallycopilot.motor.vias

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LectorViasRegionTest {
    private val coords = "39600000,2900000;39600000,2901000"

    private fun linea(id: Int) = "$id\tprimary\t60\t\t\tno\tMA-1\tCarretera\t$coords"

    @Test
    fun `acepta la cabecera de cualquier region y la de siempre`() {
        for (cabecera in listOf("#vias-mallorca v1", "#vias-es-ib v1", "#vias-es-an v1")) {
            assertEquals(cabecera, 1, LectorVias.leer(sequenceOf(cabecera, linea(1))).vias.size)
        }
    }

    @Test
    fun `rechaza otras versiones y la cabecera de las notas`() {
        for (cabecera in listOf("#vias-es-ib v2", "#vias-notas v1", "#pk v1", "vias-es-ib v1", "#vias- v1", "")) {
            assertThrows(cabecera, IllegalArgumentException::class.java) {
                LectorVias.leer(sequenceOf(cabecera, linea(1)))
            }
        }
        assertThrows(IllegalArgumentException::class.java) { LectorVias.leer(emptySequence()) }
    }

    @Test
    fun `recorrer entrega cada via con su orden y cuenta las descartadas`() {
        val vistas = ArrayList<Pair<Int, Long>>()
        val lineas = sequenceOf("#vias-es-ib v1", linea(10), "basura", linea(20), "", linea(30))
        val descartadas = LectorVias.recorrer(lineas) { orden, via -> vistas.add(orden to via.id) }
        assertEquals(listOf(0 to 10L, 1 to 20L, 2 to 30L), vistas)
        assertEquals(1, descartadas)
    }

    @Test
    fun `leer sigue dando las mismas vias que recorrer`() {
        val lineas = sequenceOf("#vias-mallorca v1", linea(1), linea(2))
        assertEquals(listOf(1L, 2L), LectorVias.leer(lineas).vias.map { it.id })
    }
}
