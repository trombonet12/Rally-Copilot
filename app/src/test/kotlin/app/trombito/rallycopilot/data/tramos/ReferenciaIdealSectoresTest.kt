package app.trombito.rallycopilot.data.tramos

import app.trombito.rallycopilot.domain.tramos.PasadaDeSector
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.MarcaTiempo
import app.trombito.rallycopilot.motor.tramos.Pasada
import app.trombito.rallycopilot.motor.tramos.Tramo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ReferenciaIdealSectoresTest {
    private fun tramo(longitudM: Double) = Tramo("T", listOf(PuntoGeo(39.7, 2.7), PuntoGeo(39.7, 2.75)), longitudM)

    /** Trozo de [desdeM] a [hastaM] cronometrado en [totalMs]; sus marcas van en la distancia propia del trozo. */
    private fun sector(
        desdeM: Double,
        hastaM: Double,
        totalMs: Long,
    ) = PasadaDeSector(
        desdeM,
        hastaM,
        Pasada("T", listOf(MarcaTiempo(0.0, 0L), MarcaTiempo(hastaM - desdeM, totalMs)), totalMs),
    )

    @Test
    fun `encadena el mejor de cada trozo`() {
        val ideal =
            ReferenciaIdealSectores.de(
                tramo(3_000.0),
                listOf(
                    sector(0.0, 1_000.0, 60_000L),
                    sector(0.0, 1_000.0, 40_000L),
                    sector(1_000.0, 3_000.0, 90_000L),
                ),
            )
        assertNotNull(ideal)
        assertEquals(130_000L, ideal!!.totalMs)
        assertEquals("T", ideal.tramoId)
        // A mitad del primer trozo va a su ritmo récord (20 s a 500 m).
        assertEquals(20_000.0, ideal.tiempoEn(500.0)!!, 50.0)
    }

    @Test
    fun `un trozo que se solapa con el ya elegido solo aporta lo que anade`() {
        val ideal =
            ReferenciaIdealSectores.de(
                tramo(2_000.0),
                listOf(sector(0.0, 1_200.0, 48_000L), sector(1_000.0, 2_000.0, 40_000L)),
            )
        assertNotNull(ideal)
        // 1200 m a 40 m/s = 48 s y los 800 m que faltan del segundo trozo a 25 m/s = 32 s.
        assertEquals(80_000L, ideal!!.totalMs)
    }

    @Test
    fun `sin trozos no hay referencia`() {
        assertNull(ReferenciaIdealSectores.de(tramo(2_000.0), emptyList()))
    }

    @Test
    fun `un hueco largo sin pasada invalida la referencia y uno corto se rellena`() {
        // Falta de 1000 a 2000: no hay forma de saber cuánto se tardó.
        assertNull(ReferenciaIdealSectores.de(tramo(2_000.0), listOf(sector(0.0, 1_000.0, 40_000L))))
        // Faltan 300 m: se rellenan a la velocidad media de los vecinos (25 m/s).
        val ideal = ReferenciaIdealSectores.de(tramo(1_300.0), listOf(sector(0.0, 1_000.0, 40_000L)))
        assertNotNull(ideal)
        assertEquals(52_000L, ideal!!.totalMs)
    }
}
