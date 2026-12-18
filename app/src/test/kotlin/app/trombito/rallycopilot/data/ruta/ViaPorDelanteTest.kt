package app.trombito.rallycopilot.data.ruta

import app.trombito.rallycopilot.data.vias.DatosVias
import app.trombito.rallycopilot.data.vias.FuenteVias
import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.vias.IndiceVias
import app.trombito.rallycopilot.motor.vias.SentidoUnico
import app.trombito.rallycopilot.motor.vias.Via
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ViaPorDelanteTest {
    private val plano = ProyeccionPlana(PuntoGeo(39.6, 2.9))

    private fun p(
        x: Double,
        y: Double,
    ) = plano.aPunto(x, y)

    /** Una carretera recta de [largoM] metros hacia el este, con un punto cada 100 m. */
    private fun carretera(largoM: Double): Via =
        Via(
            id = 1L,
            clase = "secondary",
            maxspeed = null,
            maxspeedAdelante = null,
            maxspeedAtras = null,
            sentidoUnico = SentidoUnico.NO,
            ref = "Ma-15",
            nombre = null,
            puntos = (0..(largoM / 100.0).toInt()).map { p(it * 100.0, 0.0) },
        )

    private fun fuente(via: Via?) =
        object : FuenteVias {
            override suspend fun datos(): DatosVias? = via?.let { DatosVias(listOf(it), IndiceVias(listOf(it))) }
        }

    @Test
    fun `da el punto de la via actual a la distancia pedida`() =
        runTest {
            val punto = ViaPorDelanteDeVias(fuente(carretera(4_000.0))).puntoPorDelante(p(500.0, 3.0), 90.0, 1_500.0)
            assertNotNull(punto)
            assertEquals(2_000.0, plano.x(punto!!), 150.0)
        }

    @Test
    fun `con la via mas corta da el final si pasa del minimo`() =
        runTest {
            val punto = ViaPorDelanteDeVias(fuente(carretera(1_500.0))).puntoPorDelante(p(500.0, 3.0), 90.0, 1_500.0)
            assertEquals(1_500.0, plano.x(punto!!), 50.0)
        }

    @Test
    fun `si quedan menos de 600 metros de via no hay punto`() =
        runTest {
            assertNull(ViaPorDelanteDeVias(fuente(carretera(1_000.0))).puntoPorDelante(p(500.0, 3.0), 90.0, 1_500.0))
        }

    @Test
    fun `lejos de toda via o sin vias no hay punto`() =
        runTest {
            assertNull(ViaPorDelanteDeVias(fuente(carretera(4_000.0))).puntoPorDelante(p(500.0, 400.0), 90.0, 1_500.0))
            assertNull(ViaPorDelanteDeVias(fuente(null)).puntoPorDelante(p(500.0, 3.0), 90.0, 1_500.0))
            assertNull(SinViaPorDelante.puntoPorDelante(p(0.0, 0.0), 90.0, 1_500.0))
        }
}
