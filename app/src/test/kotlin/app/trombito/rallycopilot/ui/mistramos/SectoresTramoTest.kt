package app.trombito.rallycopilot.ui.mistramos

import app.trombito.rallycopilot.domain.tramos.DatosVia
import app.trombito.rallycopilot.domain.tramos.PasadaDeSector
import app.trombito.rallycopilot.motor.vias.SentidoVia
import app.trombito.rallycopilot.ui.comun.pasadaFalsa
import app.trombito.rallycopilot.ui.comun.resumenFalso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SectoresTramoTest {
    private fun sector(
        desdeM: Double,
        hastaM: Double,
        totalMs: Long,
    ) = PasadaDeSector(desdeM, hastaM, pasadaFalsa("t", totalMs, hastaM - desdeM))

    @Test
    fun `sin pasadas de sector no hay filas`() {
        assertTrue(sectoresDe(emptyList()).isEmpty())
    }

    @Test
    fun `cada sector se queda con su mejor tiempo y cuenta sus pasadas`() {
        val filas =
            sectoresDe(
                listOf(
                    sector(5_000.0, 9_000.0, 150_000L),
                    sector(0.0, 5_000.0, 200_000L),
                    sector(0.0, 5_000.0, 180_000L),
                    sector(2.0, 4_998.0, 190_000L),
                ),
            )
        assertEquals(listOf(0.0, 5_000.0), filas.map { it.desdeM })
        assertEquals(listOf(180_000L, 150_000L), filas.map { it.mejorMs })
        assertEquals(listOf(3, 1), filas.map { it.pasadas })
        assertEquals(listOf(0, 1), filas.map { it.indice })
    }

    @Test
    fun `dos trozos distintos que se solapan no se mezclan`() {
        val filas = sectoresDe(listOf(sector(0.0, 5_000.0, 100_000L), sector(0.0, 9_000.0, 90_000L)))
        assertEquals(2, filas.size)
    }

    @Test
    fun `un sector invalido se ignora`() {
        assertTrue(sectoresDe(listOf(sector(3_000.0, 3_000.0, 1_000L))).isEmpty())
    }

    @Test
    fun `los sectores de un tramo de via se ensenan en kilometros de la carretera`() {
        val via = DatosVia("MA15", 20.0, 30.0, SentidoVia.CRECIENTE, "Manacor", null)
        val tramo = resumenFalso("t", longitudM = 10_000.0, via = via)
        val fila = sectoresDe(listOf(sector(2_000.0, 5_000.0, 90_000L))).single().enKmDeCarretera(tramo)
        assertEquals(22.0, fila.desdeKm!!, 1e-9)
        assertEquals(25.0, fila.hastaKm!!, 1e-9)
        // Sin hitos o sin vía se queda en metros desde la salida.
        val sinVia = sectoresDe(listOf(sector(2_000.0, 5_000.0, 90_000L))).single().enKmDeCarretera(resumenFalso("v"))
        assertNull(sinVia.desdeKm)
    }
}
