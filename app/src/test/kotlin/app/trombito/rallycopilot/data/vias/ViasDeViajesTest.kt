package app.trombito.rallycopilot.data.vias

import app.trombito.rallycopilot.data.carreteras.CalculadorCarreteras
import app.trombito.rallycopilot.data.carreteras.RecorridosFalsos
import app.trombito.rallycopilot.data.carreteras.lineaEste
import app.trombito.rallycopilot.data.carreteras.viaFalsa
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.vias.IndiceVias
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Las vías para analizar viajes pasados: todas con una región, solo las zonas de los viajes con varias. */
class ViasDeViajesTest {
    /** Fuente que anota cómo se le piden las vías; [datos] no debe llamarse con varias regiones. */
    private class FuenteFalsa(
        private val varias: Boolean,
    ) : FuenteVias {
        private val vias = listOf(viaFalsa(1, "Ma-10", 0, 1_000))
        private val todas = DatosVias(vias, IndiceVias(vias))
        val pedidasAlCompleto = mutableListOf<Unit>()
        val rutas = mutableListOf<Pair<List<PuntoGeo>, Double>>()

        override suspend fun datos(): DatosVias {
            pedidasAlCompleto += Unit
            return todas
        }

        override fun variasRegiones() = varias

        override suspend fun datosRuta(
            puntos: List<PuntoGeo>,
            margenM: Double,
        ): DatosVias {
            rutas += puntos to margenM
            return todas
        }
    }

    @Test
    fun `los puntos de un viaje se aligeran a uno cada 300 m y se conserva el ultimo`() =
        runTest {
            val repo = RecorridosFalsos(mapOf(1L to lineaEste(0, 900)))
            val puntos = PuntosDeViajes(repo).de(listOf(1L))

            assertTrue("salen pocos: ${puntos.size}", puntos.size in 3..6)
            assertEquals(lineaEste(0, 900).first(), puntos.first())
            assertEquals(lineaEste(0, 900).last(), puntos.last())
        }

    @Test
    fun `los puntos de cada viaje se leen una vez y se olvidan los que ya no estan`() =
        runTest {
            val repo = RecorridosFalsos(mapOf(1L to lineaEste(0, 900), 2L to lineaEste(0, 500)))
            val cubrientes = PuntosDeViajes(repo)

            cubrientes.de(listOf(1L, 2L))
            cubrientes.de(listOf(1L, 2L))
            assertEquals(2, repo.lecturas)

            cubrientes.de(listOf(1L))
            cubrientes.de(listOf(1L, 2L))
            assertEquals(3, repo.lecturas)
        }

    @Test
    fun `con una sola region se piden todas las vias y no se leen los viajes`() =
        runTest {
            val repo = RecorridosFalsos(mapOf(1L to lineaEste(0, 900)))
            val fuente = FuenteFalsa(varias = false)

            val datos = fuente.datosDeViajes(PuntosDeViajes(repo), listOf(1L))

            assertNotNull(datos)
            assertEquals(1, fuente.pedidasAlCompleto.size)
            assertTrue(fuente.rutas.isEmpty())
            assertEquals(0, repo.lecturas)
        }

    @Test
    fun `con varias regiones solo se piden las zonas de los viajes`() =
        runTest {
            val repo = RecorridosFalsos(mapOf(1L to lineaEste(0, 900)))
            val fuente = FuenteFalsa(varias = true)

            fuente.datosDeViajes(PuntosDeViajes(repo), listOf(1L))

            assertTrue(fuente.pedidasAlCompleto.isEmpty())
            assertEquals(PuntosDeViajes.PASO_M, fuente.rutas.single().second, 0.0)
            assertEquals(
                lineaEste(0, 900).last(),
                fuente.rutas
                    .single()
                    .first
                    .last(),
            )
        }

    @Test
    fun `mis carreteras con varias regiones no carga todas las vias`() =
        runTest {
            val repo = RecorridosFalsos(mapOf(1L to lineaEste(0, 900)))
            val fuente = FuenteFalsa(varias = true)
            val calculador = CalculadorCarreteras(repo, fuente, StandardTestDispatcher(testScheduler))

            val resultado = calculador.observar().first()
            val otra = calculador.observar().first()

            assertTrue(fuente.pedidasAlCompleto.isEmpty())
            assertTrue(resultado.hayVias)
            assertEquals(
                1,
                resultado.resumen.vias
                    .single()
                    .pasadas,
            )
            assertEquals(
                1,
                otra.resumen.vias
                    .single()
                    .pasadas,
            )
        }
}
