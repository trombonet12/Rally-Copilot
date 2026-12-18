package app.trombito.rallycopilot.data.perfil

import app.trombito.rallycopilot.data.carreteras.RecorridosFalsos
import app.trombito.rallycopilot.data.recorridos.Recorrido
import app.trombito.rallycopilot.domain.perfil.AporteViaje
import app.trombito.rallycopilot.domain.perfil.TemporadaPiloto
import app.trombito.rallycopilot.motor.analisis.CurvasPorGrado
import app.trombito.rallycopilot.motor.analisis.RecorridoTemporada
import app.trombito.rallycopilot.motor.analisis.Temporada
import app.trombito.rallycopilot.motor.perfil.CarreteraUsada
import app.trombito.rallycopilot.motor.perfil.DatoFaltante
import app.trombito.rallycopilot.motor.perfil.EstadoMedalla
import app.trombito.rallycopilot.motor.perfil.Medallas
import app.trombito.rallycopilot.motor.perfil.NivelMedalla
import app.trombito.rallycopilot.motor.perfil.ResumenVias
import app.trombito.rallycopilot.motor.perfil.TipoVia
import app.trombito.rallycopilot.ui.fuerzas.RepositorioEstiloFalso
import app.trombito.rallycopilot.ui.fuerzas.estiloDePrueba
import app.trombito.rallycopilot.ui.perfil.AHORA_PRUEBA_MS
import app.trombito.rallycopilot.ui.perfil.diaMs
import app.trombito.rallycopilot.ui.perfil.temporadaDePrueba
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class CalculadorMedallasTest {
    private fun ms(local: String) = LocalDateTime.parse(local).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun recorrido(
        id: Long,
        inicio: String,
        horas: Double,
        km: Double,
    ): Recorrido {
        val inicioMs = ms(inicio)
        return Recorrido(id, inicioMs, inicioMs + (horas * 3_600_000).toLong(), km * 1_000.0, null)
    }

    private val recorridos =
        listOf(
            recorrido(1, "2026-11-03T06:00:00", 1.0, 120.0),
            recorrido(2, "2026-11-10T23:30:00", 1.5, 100.0),
            recorrido(3, "2026-11-17T10:00:00", 2.5, 200.0),
        )

    private fun piloto(vias: ResumenVias? = null) = temporadaDePrueba().copy(vias = vias)

    /** La temporada de prueba con curvas por viaje: 5 horquillas en cada uno (15 en total) y 180 curvas. */
    private fun pilotoConCurvas() =
        piloto().copy(
            curvas = 180,
            horquillas = 15,
            aportes =
                listOf(
                    AporteViaje(diaMs(3), curvas = 100, horquillas = 5),
                    AporteViaje(diaMs(10), curvas = 50, horquillas = 5),
                    AporteViaje(diaMs(17), curvas = 30, horquillas = 5),
                ),
        )

    private fun List<EstadoMedalla>.de(id: String) = first { it.medalla.id == id }

    private fun calculador(
        estilo: RepositorioEstiloFalso = RepositorioEstiloFalso(),
        repo: RecorridosFalsos = RecorridosFalsos(emptyMap()),
    ) = CalculadorMedallas(estilo, repo)

    private suspend fun medallasDe(
        piloto: TemporadaPiloto,
        calculador: CalculadorMedallas = calculador(),
    ) = calculador.observar(flowOf(piloto)).first().medallas

    @Test
    fun `arma el resumen con tiempos horarios y viaje mas largo`() {
        val resumen = armarResumen(piloto(), null, recorridos, ZoneOffset.UTC)
        assertEquals(420.0, resumen.kmTotales, 1e-6)
        assertEquals(3, resumen.viajes)
        assertEquals(5.0, resumen.horas, 1e-6)
        assertEquals(84.0, resumen.velocidadMediaKmh!!, 1e-6)
        assertEquals(200.0, resumen.viajeMasLargoKm, 1e-6)
        assertEquals(1, resumen.viajesMadrugada)
        assertEquals(1, resumen.viajesNocturnos)
        assertEquals(1, resumen.tramos)
        assertEquals(1, resumen.records)
        assertNull(resumen.estilo)
    }

    @Test
    fun `el estilo pasa con las cifras por 100 km`() {
        val resumen = armarResumen(piloto(), estiloDePrueba(), recorridos, ZoneOffset.UTC)
        val estilo = resumen.estilo!!
        assertEquals(250.0, estilo.km, 1e-6)
        assertEquals(2.0, estilo.frenadasPor100Km!!, 1e-6)
        assertEquals(4.0, estilo.curvasPor100Km!!, 1e-6)
        assertEquals(0.6f, estilo.maxLateralG)
    }

    @Test
    fun `las horquillas del resumen son las de la temporada y sin medir quedan en null`() {
        assertEquals(15, armarResumen(pilotoConCurvas(), null, recorridos, ZoneOffset.UTC).horquillas)
        assertNull(armarResumen(piloto(), null, recorridos, ZoneOffset.UTC).horquillas)
    }

    @Test
    fun `sin vias ni estilo salen los 25 trofeos y los de via y estilo llevan candado`() =
        runTest {
            val conduccion = calculador().observar(flowOf(piloto(vias = null))).first()
            val medallas = conduccion.medallas
            assertNull(conduccion.resumen.vias)
            assertNull(conduccion.resumen.carreterasDistintas)
            assertEquals(Medallas.todas.size, medallas.size)
            assertEquals(25, medallas.size)
            assertEquals(DatoFaltante.VIAS_SIN_INSTALAR, medallas.de("rey_de_las_secundarias").motivoBloqueo?.dato)
            assertEquals(DatoFaltante.VIAS_SIN_INSTALAR, medallas.de("explorador").motivoBloqueo?.dato)
            assertEquals(DatoFaltante.FUERZAS_G, medallas.de("seda").motivoBloqueo?.dato)
            assertTrue(medallas.de("seda").bloqueada)
            assertFalse(medallas.de("kilometros").bloqueada)
        }

    @Test
    fun `con vias estilo y recorridos evalua los trofeos`() =
        runTest {
            val vias =
                ResumenVias(
                    mapOf(TipoVia.SECUNDARIA to 300.0, TipoVia.AUTOVIA to 100.0),
                    listOf(CarreteraUsada("Ma-10", 250.0, TipoVia.SECUNDARIA)),
                )
            val repo = RecorridosFalsos(emptyMap())
            repo.lista.value = recorridos
            val estilo = RepositorioEstiloFalso(total = estiloDePrueba(suavidad = 90))
            val medallas = medallasDe(piloto(vias), calculador(estilo, repo))
            assertEquals(NivelMedalla.BRONCE, medallas.de("kilometros").nivel)
            assertTrue(medallas.de("rey_de_las_secundarias").conseguida)
            assertTrue(medallas.de("seda").conseguida)
            assertTrue(medallas.de("fuerza_g").conseguida)
            assertFalse(medallas.de("pie_de_plomo").conseguida)
            assertEquals(1.0, medallas.de("explorador").valor!!, 1e-9)
            assertEquals(5.0, medallas.de("horas_de_vuelo").valor!!, 1e-9)
            assertEquals(NivelMedalla.BRONCE, medallas.de("horas_de_vuelo").nivel)
        }

    @Test
    fun `sin viajes salen los 25 trofeos sin nivel ni ritmo`() =
        runTest {
            val temporada = Temporada.de(emptyList(), emptyList(), ZoneOffset.UTC, AHORA_PRUEBA_MS)
            val conduccion = calculador().observar(flowOf(TemporadaPiloto(temporada, emptyList()))).first()
            assertEquals(25, conduccion.medallas.size)
            assertTrue(conduccion.medallas.none { it.conseguida && it.medalla.porNiveles })
            assertTrue(conduccion.resumen.ritmoSemanal.isEmpty())
            assertNull(conduccion.medallas.de("kilometros").nivel)
            assertTrue(
                conduccion.medallas
                    .de("kilometros")
                    .fechas
                    .isEmpty(),
            )
        }

    @Test
    fun `las horquillas dan el nivel del trofeo y su fecha sale del hito de la temporada`() =
        runTest {
            val medallas = medallasDe(pilotoConCurvas())
            val horquillas = medallas.de("horquillas")
            assertEquals(15.0, horquillas.valor!!, 1e-9)
            assertEquals(NivelMedalla.BRONCE, horquillas.nivel)
            // Con 5 por viaje, las 10 del bronce se alcanzan en el segundo viaje.
            assertEquals(mapOf(NivelMedalla.BRONCE to diaMs(10)), horquillas.fechas)
            assertEquals(diaMs(10), horquillas.fechaActual)
            assertEquals(180.0, medallas.de("cazacurvas").valor!!, 1e-9)
        }

    @Test
    fun `sin curvas medidas las horquillas y las curvas salen con candado`() =
        runTest {
            val medallas = medallasDe(piloto().copy(curvas = null, horquillas = null))
            assertEquals(DatoFaltante.CURVAS_SIN_MEDIR, medallas.de("horquillas").motivoBloqueo?.dato)
            assertEquals(DatoFaltante.CURVAS_SIN_MEDIR, medallas.de("cazacurvas").motivoBloqueo?.dato)
        }

    @Test
    fun `los kilometros y la constancia traen la fecha de cada nivel que tiene hito`() =
        runTest {
            val medallas = medallasDe(piloto())
            val km = medallas.de("kilometros")
            // 420 km: el bronce (100 km) llegó con el primer viaje; la plata (500) aún no.
            assertEquals(NivelMedalla.BRONCE, km.nivel)
            assertEquals(mapOf(NivelMedalla.BRONCE to diaMs(3)), km.fechas)
            // La racha llega a 3 semanas: el bronce pide 4.
            assertTrue(medallas.de("constancia").fechas.isEmpty())
            // El resto no tiene hito y no inventa fechas.
            assertTrue(medallas.de("viaje_largo").fechas.isEmpty())
        }

    @Test
    fun `el ritmo semanal sale de las semanas completas anteriores a la actual`() {
        // Semanas completas: 2, 9 y 16 de noviembre (la del 23 está en curso y no cuenta).
        val ritmo = armarResumen(pilotoConCurvas(), null, recorridos, ZoneOffset.UTC).ritmoSemanal
        assertEquals(140.0, ritmo.getValue("kilometros"), 1e-9)
        assertEquals(5.0 / 3.0, ritmo.getValue("horas_de_vuelo"), 1e-9)
        assertEquals(1.0, ritmo.getValue("habitual"), 1e-9)
        assertEquals(60.0, ritmo.getValue("cazacurvas"), 1e-9)
        assertEquals(5.0, ritmo.getValue("horquillas"), 1e-9)
        assertEquals(1.0 / 3.0, ritmo.getValue("record_man"), 1e-9)
        assertEquals(1.0, ritmo.getValue("constancia"), 1e-9)
        // Lo que no se acumula por viaje no lleva proyección.
        assertFalse(ritmo.containsKey("viaje_largo"))
        assertFalse(ritmo.containsKey("explorador"))
        assertFalse(ritmo.containsKey("coleccionista_de_tramos"))
    }

    @Test
    fun `la proyeccion de semanas usa el ritmo semanal`() =
        runTest {
            val repo = RecorridosFalsos(emptyMap())
            repo.lista.value = recorridos
            val medallas = medallasDe(pilotoConCurvas(), calculador(repo = repo))
            // 15 horquillas, plata en 50: faltan 35 a 5 por semana.
            assertEquals(5.0, medallas.de("horquillas").ritmoSemanal!!, 1e-9)
            assertEquals(7, medallas.de("horquillas").semanasHastaSiguiente)
            // 420 km, plata en 500: faltan 80 a 140 por semana.
            assertEquals(1, medallas.de("kilometros").semanasHastaSiguiente)
            // Sin ritmo (viaje largo) no hay proyección.
            assertNull(medallas.de("viaje_largo").semanasHastaSiguiente)
        }

    @Test
    fun `el ritmo mira solo las ultimas ocho semanas y reparte entre ellas`() {
        // El 1 de septiembre queda fuera; el 3 de noviembre dentro: 80 km entre 8 semanas.
        val viajes =
            listOf(
                RecorridoTemporada(diaMs(1, mes = 9), 500_000.0, CurvasPorGrado(), emptyList()),
                RecorridoTemporada(diaMs(3), 80_000.0, CurvasPorGrado(), emptyList()),
            )
        val temporada = Temporada.de(viajes, emptyList(), ZoneOffset.UTC, AHORA_PRUEBA_MS)
        val ritmo = ritmoSemanal(TemporadaPiloto(temporada, emptyList()), emptyList(), ZoneOffset.UTC)
        assertEquals(10.0, ritmo.getValue("kilometros"), 1e-9)
        assertEquals(1.0 / 8.0, ritmo.getValue("habitual"), 1e-9)
        // La racha viva ya se apagó (hace tres semanas sin salir): la constancia no sube sola.
        assertFalse(ritmo.containsKey("constancia"))
    }

    @Test
    fun `sin semanas completas pesa la unica semana que hay`() {
        val viajes = listOf(RecorridoTemporada(diaMs(23), 60_000.0, CurvasPorGrado(horquillas = 3), emptyList()))
        val temporada = Temporada.de(viajes, emptyList(), ZoneOffset.UTC, AHORA_PRUEBA_MS)
        val piloto = TemporadaPiloto(temporada, emptyList(), aportes = listOf(AporteViaje(diaMs(23), 3, 3)))
        val ritmo = ritmoSemanal(piloto, emptyList(), ZoneOffset.UTC)
        assertEquals(60.0, ritmo.getValue("kilometros"), 1e-9)
        assertEquals(3.0, ritmo.getValue("horquillas"), 1e-9)
    }
}
