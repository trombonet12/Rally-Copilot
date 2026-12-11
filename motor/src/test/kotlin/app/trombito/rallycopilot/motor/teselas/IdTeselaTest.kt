package app.trombito.rallycopilot.motor.teselas

import app.trombito.rallycopilot.motor.precarga.Tesela
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import kotlin.math.abs

class IdTeselaTest {
    @Test
    fun `los ids de la tabla de la especificacion`() {
        assertEquals(0L, IdTesela.deZxy(0, 0, 0))
        assertEquals(1L, IdTesela.deZxy(1, 0, 0))
        assertEquals(2L, IdTesela.deZxy(1, 0, 1))
        assertEquals(3L, IdTesela.deZxy(1, 1, 1))
        assertEquals(4L, IdTesela.deZxy(1, 1, 0))
        assertEquals(5L, IdTesela.deZxy(2, 0, 0))
        assertEquals(19_078_479L, IdTesela.deZxy(12, 3423, 1763))
    }

    @Test
    fun `ids de zooms altos, hasta el limite de la implementacion de referencia`() {
        assertEquals(699_052L, IdTesela.deZxy(10, 1, 1022))
        assertEquals(76L, IdTesela.deZxy(3, 5, 2))
        assertEquals(3_154_909_521_372_321L, IdTesela.deZxy(26, 12_345_678, 54_321_012))
        assertEquals(Tesela(26, 12_345_678, 54_321_012), IdTesela.aZxy(3_154_909_521_372_321L))
    }

    @Test
    fun `el id inverso recupera zxy en todas las teselas hasta z5`() {
        for (z in 0..5) {
            for (x in 0 until (1 shl z)) {
                for (y in 0 until (1 shl z)) {
                    assertEquals(Tesela(z, x, y), IdTesela.aZxy(IdTesela.deZxy(z, x, y)))
                }
            }
        }
    }

    @Test
    fun `cada zoom ocupa un tramo contiguo de ids y son todos distintos`() {
        var siguiente = 0L
        for (z in 0..4) {
            val ids = (0 until (1 shl z)).flatMap { x -> (0 until (1 shl z)).map { y -> IdTesela.deZxy(z, x, y) } }
            assertEquals((siguiente until siguiente + ids.size).toList(), ids.sorted())
            siguiente += ids.size
        }
    }

    @Test
    fun `propiedad de Hilbert, ids consecutivos de un mismo zoom son teselas contiguas`() {
        for (z in 1..6) {
            val total = 1L shl (2 * z)
            val inicio = ((1L shl (2 * z)) - 1) / 3
            var anterior = IdTesela.aZxy(inicio)
            for (k in 1 until total) {
                val actual = IdTesela.aZxy(inicio + k)
                assertEquals(z, actual.z)
                assertEquals(1, abs(actual.x - anterior.x) + abs(actual.y - anterior.y))
                anterior = actual
            }
        }
    }

    @Test
    fun `coordenadas fuera de rango se rechazan`() {
        assertThrows(IllegalArgumentException::class.java) { IdTesela.deZxy(27, 0, 0) }
        assertThrows(IllegalArgumentException::class.java) { IdTesela.deZxy(-1, 0, 0) }
        assertThrows(IllegalArgumentException::class.java) { IdTesela.deZxy(2, 4, 0) }
        assertThrows(IllegalArgumentException::class.java) { IdTesela.deZxy(2, 0, -1) }
        assertThrows(IllegalArgumentException::class.java) { IdTesela.aZxy(-1) }
        assertThrows(IllegalArgumentException::class.java) { IdTesela.aZxy(Long.MAX_VALUE) }
    }
}
