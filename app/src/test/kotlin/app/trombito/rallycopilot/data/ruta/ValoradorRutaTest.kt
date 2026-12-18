package app.trombito.rallycopilot.data.ruta

import app.trombito.rallycopilot.domain.ruta.ProveedorIncidenciasRuta
import app.trombito.rallycopilot.domain.ruta.ProveedorParadasRuta
import app.trombito.rallycopilot.motor.alertas.GravedadIncidencia
import app.trombito.rallycopilot.motor.alertas.Incidencia
import app.trombito.rallycopilot.motor.alertas.TipoIncidencia
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.ParadaEnRuta
import app.trombito.rallycopilot.motor.ruta.PerfilRitmo
import app.trombito.rallycopilot.motor.ruta.Ruta
import app.trombito.rallycopilot.motor.ruta.TipoParada
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ValoradorRutaTest {
    private val ahora = Instant.parse("2026-12-10T10:00:00Z")
    private val ruta = Ruta(listOf(PuntoGeo(39.60, 2.90), PuntoGeo(39.70, 2.90)), emptyList(), 11_000.0, 600.0)
    private val perfil = PerfilRitmo(factorPersonal = 1.2)

    private fun incidencia(
        tipo: TipoIncidencia,
        gravedad: GravedadIncidencia? = null,
        lon: Double = 2.9003,
    ) = Incidencia("i", tipo, listOf(PuntoGeo(39.65, lon)), "Ma-13", "x", null, null, gravedad)

    private fun paradasDe(bloque: suspend () -> List<ParadaEnRuta>) =
        object : ProveedorParadasRuta {
            override suspend fun paradas(ruta: Ruta): List<ParadaEnRuta> = bloque()
        }

    private fun valorador(
        paradas: ProveedorParadasRuta = paradasDe { emptyList() },
        incidencias: List<Incidencia> = emptyList(),
    ) = ValoradorRuta(paradas, ProveedorIncidenciasRuta { incidencias }) { ahora }

    @Test
    fun `sin paradas ni incidencias es el ritmo con el factor personal`() =
        runTest {
            val t = valorador().valorar(ruta, perfil)
            assertEquals(720.0, t.ritmoS, 1e-9)
            assertEquals(1.2, t.factor, 1e-9)
            assertEquals(0.0, t.paradasS, 1e-9)
            assertEquals(0.0, t.incidenciasS, 1e-9)
            assertEquals(720.0, t.totalS, 1e-9)
        }

    @Test
    fun `las paradas suman su espera por el factor personal`() =
        runTest {
            val paradas =
                paradasDe {
                    listOf(ParadaEnRuta(1_000.0, TipoParada.SEMAFORO), ParadaEnRuta(2_000.0, TipoParada.STOP))
                }
            val t = valorador(paradas).valorar(ruta, perfil)
            assertEquals((18.0 + 8.0) * 1.2, t.paradasS, 1e-9)
            assertEquals(720.0 + 26.0 * 1.2, t.totalS, 1e-9)
        }

    @Test
    fun `las incidencias de la ruta suman su tiempo sin el factor`() =
        runTest {
            val t = valorador(incidencias = listOf(incidencia(TipoIncidencia.RETENCION))).valorar(ruta, perfil)
            assertEquals(300.0, t.incidenciasS, 1e-9)
            assertEquals(1_020.0, t.totalS, 1e-9)
            assertFalse(t.cortada)
        }

    @Test
    fun `una incidencia lejos de la ruta no cuenta`() =
        runTest {
            val lejos = incidencia(TipoIncidencia.RETENCION, lon = 2.95)
            assertEquals(0.0, valorador(incidencias = listOf(lejos)).valorar(ruta, perfil).incidenciasS, 1e-9)
        }

    @Test
    fun `una carretera cortada marca la ruta como cortada`() =
        runTest {
            val t = valorador(incidencias = listOf(incidencia(TipoIncidencia.CORTE))).valorar(ruta, perfil)
            assertTrue(t.cortada)
            assertTrue(valorador(incidencias = listOf(incidencia(TipoIncidencia.CORTE))).incidencias(ruta).corteTotal)
        }

    @Test
    fun `si las paradas tardan demasiado se cuenta sin ellas`() =
        runTest {
            val lentas =
                paradasDe {
                    delay(ValoradorRuta.ESPERA_PARADAS_MS * 2)
                    listOf(ParadaEnRuta(1_000.0, TipoParada.SEMAFORO))
                }
            assertEquals(0.0, valorador(lentas).valorar(ruta, perfil).paradasS, 1e-9)
        }

    @Test
    fun `el registro desglosa cada parte`() {
        val t = TiempoRuta(ritmoS = 1_839.4, factor = 1.2, paradasS = 45.9, incidenciasS = 300.0)
        assertEquals("personal_s=1839 factor=1.20 paradas_s=45 incidencias_s=300", t.enRegistro())
        val cortada = TiempoRuta(1.0, 1.0, 0.0, 0.0, cortada = true)
        assertEquals("personal_s=1 factor=1.00 paradas_s=0 incidencias_s=0 cortada=1", cortada.enRegistro())
    }
}
