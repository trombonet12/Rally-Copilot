package app.trombito.rallycopilot.data.perfil

import app.trombito.rallycopilot.data.carreteras.CalculadorCarreteras
import app.trombito.rallycopilot.data.carreteras.RecorridosFalsos
import app.trombito.rallycopilot.data.carreteras.lineaEste
import app.trombito.rallycopilot.data.carreteras.viaFalsa
import app.trombito.rallycopilot.data.carreteras.viasFalsas
import app.trombito.rallycopilot.data.recorridos.Recorrido
import app.trombito.rallycopilot.domain.carreteras.CalculoCarreteras
import app.trombito.rallycopilot.domain.carreteras.MisCarreteras
import app.trombito.rallycopilot.domain.fuerzas.RepositorioEstilo
import app.trombito.rallycopilot.domain.perfil.TableroPiloto
import app.trombito.rallycopilot.motor.analisis.AnalisisMarcha
import app.trombito.rallycopilot.motor.analisis.AnalisisRecorrido
import app.trombito.rallycopilot.motor.analisis.CurvasPorGrado
import app.trombito.rallycopilot.motor.analisis.Marcha
import app.trombito.rallycopilot.motor.analisis.ResumenCarreteras
import app.trombito.rallycopilot.motor.analisis.RitmoViaje
import app.trombito.rallycopilot.motor.analisis.UsoViaMarcha
import app.trombito.rallycopilot.motor.analisis.ViajeParaFichas
import app.trombito.rallycopilot.ui.fuerzas.RepositorioEstiloFalso
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.ZonedDateTime

class CalculadorTableroTest {
    private val ma10 = viaFalsa(1, "Ma-10", 0, 6_000)

    private fun TestScope.calculador(
        recorridos: RecorridosFalsos,
        estilo: RepositorioEstilo? = null,
        carreteras: CalculoCarreteras? = null,
    ): CalculadorTablero {
        val dispatcher = StandardTestDispatcher(testScheduler)
        return CalculadorTablero(
            carreteras ?: CalculadorCarreteras(recorridos, viasFalsas(listOf(ma10)), dispatcher),
            recorridos,
            dispatcher,
            zona = { ZoneOffset.UTC },
            estilo = estilo,
        )
    }

    private fun epoch(
        dia: Int,
        hora: Int,
        mes: Int = 11,
    ) = ZonedDateTime.of(2026, mes, dia, hora, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()

    private suspend fun CalculadorTablero.tablero(): TableroPiloto = observar().first()

    @Test
    fun `sin viajes el tablero esta vacio`() =
        runTest {
            val tablero = calculador(RecorridosFalsos(emptyMap())).tablero()
            assertEquals(TableroPiloto(), tablero)
        }

    @Test
    fun `la cabecera sale de los viajes y el ultimo es el mas reciente`() =
        runTest {
            val repo = RecorridosFalsos(mapOf(1L to lineaEste(0, 900), 2L to lineaEste(0, 900)))
            repo.lista.value =
                listOf(
                    Recorrido(2L, 5_000L, 6_000L, 12_000.0, "Sóller"),
                    Recorrido(1L, 1_000L, 2_000L, 3_000.0, null),
                )
            val tablero = calculador(repo).tablero()
            assertEquals(2, tablero.viajes)
            assertEquals(15.0, tablero.kmTotales, 1e-9)
            assertEquals(1_000L, tablero.primerViajeMs)
            assertEquals(2L, tablero.ultimoViaje?.id)
            assertEquals("Sóller", tablero.ultimoViaje?.destinoNombre)
            assertEquals(12_000.0, tablero.ultimoViaje?.distanciaM ?: 0.0, 0.0)
        }

    @Test
    fun `el ritmo es la media en marcha de las vias`() =
        runTest {
            // Puntos cada 10 m y 1 s: 36 km/h durante 6 km en la Ma-10.
            val repo = RecorridosFalsos(mapOf(1L to lineaEste(0, 6_000)))
            assertEquals(36, calculador(repo).tablero().ritmoKmh)
        }

    @Test
    fun `sin kilometros suficientes no hay ritmo pero si cabecera`() =
        runTest {
            val tablero = calculador(RecorridosFalsos(mapOf(1L to lineaEste(0, 900)))).tablero()
            assertEquals(1, tablero.viajes)
            assertNull(tablero.ritmoKmh)
        }

    @Test
    fun `no vuelve a leer los puntos de un viaje ya analizado`() =
        runTest {
            val repo = RecorridosFalsos(mapOf(1L to lineaEste(0, 900)))
            val calculador = calculador(repo)
            calculador.tablero()
            // Una lectura para las carreteras y otra para la velocidad por grado.
            assertEquals(2, repo.lecturas)
            calculador.tablero()
            assertEquals(2, repo.lecturas)
            // Un viaje nuevo solo lee lo nuevo.
            repo.trazas[2L] = lineaEste(0, 900)
            repo.lista.value = repo.lista.value + Recorrido(2L, 2L, 3L, 2_000.0, null)
            calculador.tablero()
            assertEquals(4, repo.lecturas)
        }

    @Test
    fun `un fallo al leer los puntos se propaga para que la pantalla lo cuente`() =
        runTest {
            val repo = RecorridosFalsos(mapOf(1L to lineaEste(0, 900)))
            repo.fallo = IOException("puntos")
            try {
                calculador(repo).tablero()
                fail("Debía fallar")
            } catch (esperado: IOException) {
                assertEquals("puntos", esperado.message)
            }
        }

    @Test
    fun `el ritmo y el del ultimo viaje son numeros y no hay que leerlos de las frases`() =
        runTest {
            // Dos viajes de 6 km a 36 km/h: el ritmo global y el del último, igual al habitual.
            val repo = RecorridosFalsos(mapOf(1L to lineaEste(0, 6_000), 2L to lineaEste(0, 6_000)))
            val tablero = calculador(repo).tablero()
            assertEquals(36, tablero.ritmoKmh)
            assertEquals(RitmoViaje(36, 36, 0), tablero.ritmoUltimoViaje)
            assertTrue(tablero.ritmoUltimoViaje?.comoSiempre == true)
        }

    @Test
    fun `sin kilometros suficientes los ritmos son null`() =
        runTest {
            val tablero = calculador(RecorridosFalsos(mapOf(1L to lineaEste(0, 900)))).tablero()
            assertNull(tablero.ritmoKmh)
            assertNull(tablero.ritmoUltimoViaje)
        }

    @Test
    fun `las salidas se cuentan por franja del dia y dia de la semana`() =
        runTest {
            val trazas = (1L..3L).associateWith { lineaEste(0, 900) }
            val repo = RecorridosFalsos(trazas)
            repo.lista.value =
                listOf(
                    // Martes 3 de noviembre de 2026 a las 10 h: franja 0, día 1.
                    Recorrido(1L, epoch(3, 10), epoch(3, 11), 2_000.0, null),
                    Recorrido(2L, epoch(10, 9), epoch(10, 10), 2_000.0, null),
                    // Sábado 7 a las 23 h: franja 3 (22-5 h), día 5.
                    Recorrido(3L, epoch(7, 23), epoch(8, 0), 2_000.0, null),
                )
            val salidas = calculador(repo).tablero().analisis.salidas
            assertEquals(28, salidas?.size)
            assertEquals(2, salidas?.get(1))
            assertEquals(1, salidas?.get(3 * 7 + 5))
            assertEquals(3, salidas?.sum())
        }

    @Test
    fun `las curvas y los viajes con G salen del analisis sin repetir lecturas`() =
        runTest {
            val repo = RecorridosFalsos(mapOf(1L to lineaEste(0, 900)))
            val sinCurvas = calculador(repo).tablero().analisis
            // Una recta no tiene curvas ni velocidad de paso, y sin estilo no se sabe lo de la G.
            assertNull(sinCurvas.curvas)
            assertNull(sinCurvas.velocidad)
            assertNull(sinCurvas.viajesConG)

            val estilo = RepositorioEstiloFalso()
            estilo.viajesConEstiloFlujo.value = 2
            val curvas = CurvasPorGrado(porGrado = listOf(1, 2, 3, 4, 5, 6), escuadras = 2, horquillas = 1)
            val carreteras =
                object : CalculoCarreteras {
                    override fun observar() =
                        flowOf(MisCarreteras(ResumenCarreteras(1, 900.0, curvas, emptyList(), emptyList()), true))
                }
            val analisis = calculador(repo, estilo = estilo, carreteras = carreteras).tablero().analisis
            assertEquals(curvas, analisis.curvas)
            assertEquals(2, analisis.viajesConG)
        }

    @Test
    fun `los meses suman horas curvas y ritmo en marcha de sus viajes`() =
        runTest {
            val trazas = (1L..3L).associateWith { lineaEste(0, 900) }
            val repo = RecorridosFalsos(trazas)
            repo.lista.value =
                listOf(
                    Recorrido(3L, epoch(5, 10), epoch(5, 12), 2_000.0, null),
                    Recorrido(2L, epoch(3, 10), epoch(3, 11), 2_000.0, null),
                    Recorrido(1L, epoch(20, 10, mes = 10), epoch(20, 10, mes = 10) + 1_800_000L, 2_000.0, null),
                )

            fun viaje(
                recorrido: Recorrido,
                curvas: Int,
                kmEnMarcha: Double,
            ): ViajeParaFichas {
                val marcha = Marcha(kmEnMarcha * 1_000.0, (kmEnMarcha * 1_000.0 / 10.0 * 1_000.0).toLong())
                return ViajeParaFichas(
                    recorrido.inicioMs,
                    AnalisisRecorrido(2_000.0, emptyList(), CurvasPorGrado(porGrado = listOf(curvas, 0, 0, 0, 0, 0))),
                    AnalisisMarcha(listOf(UsoViaMarcha(ma10, marcha, Marcha()))),
                )
            }
            val lista = repo.lista.value
            val viajes = listOf(viaje(lista[0], 10, 6.0), viaje(lista[1], 5, 4.0), viaje(lista[2], 7, 8.0))
            val carreteras =
                object : CalculoCarreteras {
                    override fun observar() =
                        flowOf(
                            MisCarreteras(
                                ResumenCarreteras(3, 6_000.0, CurvasPorGrado(), emptyList(), emptyList()),
                                hayVias = true,
                                viajes = viajes,
                            ),
                        )
                }
            val meses = calculador(repo, carreteras = carreteras).tablero().analisis.meses
            assertEquals(listOf(YearMonth.of(2026, 10), YearMonth.of(2026, 11)), meses.map { it.mes })
            val octubre = meses[0]
            assertEquals(0.5, octubre.horas, 1e-9)
            assertEquals(7, octubre.curvas)
            // 8 km en marcha a 10 m/s son 36 km/h.
            assertEquals(36, octubre.ritmoKmh)
            val noviembre = meses[1]
            assertEquals(3.0, noviembre.horas, 1e-9)
            assertEquals(15, noviembre.curvas)
            assertEquals(36, noviembre.ritmoKmh)
        }
}
