package app.trombito.rallycopilot.data.perfil

import app.trombito.rallycopilot.data.carreteras.RecorridosFalsos
import app.trombito.rallycopilot.data.recorridos.Recorrido
import app.trombito.rallycopilot.domain.perfil.TemporadaPiloto
import app.trombito.rallycopilot.motor.perfil.CarreteraUsada
import app.trombito.rallycopilot.motor.perfil.NivelMedalla
import app.trombito.rallycopilot.motor.perfil.ResumenVias
import app.trombito.rallycopilot.motor.perfil.TipoVia
import app.trombito.rallycopilot.ui.fuerzas.RepositorioEstiloFalso
import app.trombito.rallycopilot.ui.fuerzas.estiloDePrueba
import app.trombito.rallycopilot.ui.perfil.temporadaDePrueba
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
    fun `sin vias no hay carreteras distintas ni medallas de via`() =
        runTest {
            val calculador = CalculadorMedallas(RepositorioEstiloFalso(), RecorridosFalsos(emptyMap()))
            val conduccion = calculador.observar(flowOf(piloto(vias = null))).first()
            assertNull(conduccion.resumen.vias)
            assertNull(conduccion.resumen.carreterasDistintas)
            assertTrue(conduccion.medallas.none { it.medalla.id == "rey_de_las_secundarias" })
            assertTrue(conduccion.medallas.none { it.medalla.id == "explorador" })
            assertNull(conduccion.medallas.firstOrNull { it.medalla.id == "seda" })
        }

    @Test
    fun `con vias estilo y recorridos evalua las medallas`() =
        runTest {
            val vias =
                ResumenVias(
                    mapOf(TipoVia.SECUNDARIA to 300.0, TipoVia.AUTOVIA to 100.0),
                    listOf(CarreteraUsada("Ma-10", 250.0, TipoVia.SECUNDARIA)),
                )
            val repo = RecorridosFalsos(emptyMap())
            repo.lista.value = recorridos
            val calculador = CalculadorMedallas(RepositorioEstiloFalso(total = estiloDePrueba(suavidad = 90)), repo)
            val medallas = calculador.observar(flowOf(piloto(vias))).first().medallas
            assertEquals(NivelMedalla.BRONCE, medallas.first { it.medalla.id == "kilometros" }.nivel)
            assertTrue(medallas.first { it.medalla.id == "rey_de_las_secundarias" }.conseguida)
            assertTrue(medallas.first { it.medalla.id == "seda" }.conseguida)
            assertTrue(medallas.first { it.medalla.id == "fuerza_g" }.conseguida)
            assertFalse(medallas.first { it.medalla.id == "pie_de_plomo" }.conseguida)
            assertNotNull(medallas.firstOrNull { it.medalla.id == "explorador" })
        }

    @Test
    fun `sin viajes no hay medallas`() =
        runTest {
            val vacio = TemporadaPiloto(temporadaDePrueba().temporada.copy(viajes = 0, kmTotales = 0.0), emptyList())
            val calculador = CalculadorMedallas(RepositorioEstiloFalso(), RecorridosFalsos(emptyMap()))
            assertTrue(
                calculador
                    .observar(flowOf(vacio))
                    .first()
                    .medallas
                    .isEmpty(),
            )
        }
}
