package app.trombito.rallycopilot.data.alertas

import app.trombito.rallycopilot.domain.alertas.AjustesObrasProgramadas
import app.trombito.rallycopilot.domain.alertas.AlmacenObrasAvisadas
import app.trombito.rallycopilot.domain.alertas.ErrorIncidencias
import app.trombito.rallycopilot.domain.alertas.IncidenciasVigentes
import app.trombito.rallycopilot.domain.alertas.NotificadorObras
import app.trombito.rallycopilot.domain.alertas.RepositorioIncidencias
import app.trombito.rallycopilot.domain.alertas.TrazasHabituales
import app.trombito.rallycopilot.motor.alertas.Incidencia
import app.trombito.rallycopilot.motor.alertas.TipoIncidencia
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class RevisorObrasProgramadasTest {
    private val ahora = Instant.parse("2026-12-11T07:30:00Z")
    private val manana = ahora.plusSeconds(86_400)
    private val traza = (0..20).map { PuntoGeo(39.600 + it * 0.001, 2.90) }

    private fun obra(
        id: String,
        lon: Double = 2.9003,
        fin: Instant? = manana,
    ) = Incidencia(id, TipoIncidencia.OBRAS, listOf(PuntoGeo(39.610, lon)), "Ma-10", "Obras en Ma-10", null, fin, null)

    private class RepositorioFalso(
        var vigentes: IncidenciasVigentes,
    ) : RepositorioIncidencias {
        private val estado = MutableStateFlow(IncidenciasVigentes())
        override val incidencias: StateFlow<IncidenciasVigentes> = estado
        var refrescos = 0

        override suspend fun refrescar() {
            refrescos++
            estado.value = vigentes
        }
    }

    private class AjusteFalso(
        var activo: Boolean = true,
    ) : AjustesObrasProgramadas {
        private val estado = MutableStateFlow(activo)

        override fun observar(): Flow<Boolean> = estado.map { activo }

        override suspend fun avisar() = activo

        override suspend fun fijar(activo: Boolean) {
            this.activo = activo
            estado.value = activo
        }
    }

    private class AlmacenFalso(
        var ids: Set<String> = emptySet(),
    ) : AlmacenObrasAvisadas {
        override suspend fun avisadas() = ids

        override suspend fun guardar(ids: Set<String>) {
            this.ids = ids
        }
    }

    private class NotificadorFalso(
        var puede: Boolean = true,
    ) : NotificadorObras {
        val avisos = ArrayList<List<String>>()

        override fun avisar(obras: List<Incidencia>): Boolean {
            if (puede) avisos.add(obras.map { it.id })
            return puede
        }
    }

    private val repositorio = RepositorioFalso(IncidenciasVigentes(listOf(obra("cerca"), obra("lejos", lon = 2.99))))
    private val ajuste = AjusteFalso()
    private val almacen = AlmacenFalso()
    private val notificador = NotificadorFalso()
    private var trazas: List<List<PuntoGeo>> = listOf(traza)
    private var reloj = ahora

    private fun revisor() =
        RevisorObrasProgramadas(
            repositorio,
            TrazasHabituales { trazas },
            notificador,
            ajuste,
            almacen,
            { reloj },
            ZoneOffset.UTC,
        )

    @Test
    fun `refresca y avisa una vez de las obras programadas en las carreteras habituales`() =
        runTest {
            assertEquals(ResultadoRevision.AVISADO, revisor().revisar())
            assertEquals(1, repositorio.refrescos)
            assertEquals(listOf(listOf("cerca")), notificador.avisos)
            assertEquals(setOf("cerca"), almacen.ids)
        }

    @Test
    fun `no repite el aviso de una obra ya avisada pero si avisa de una nueva`() =
        runTest {
            revisor().revisar()
            assertEquals(ResultadoRevision.SIN_OBRAS, revisor().revisar())
            assertEquals(1, notificador.avisos.size)
            repositorio.vigentes = IncidenciasVigentes(listOf(obra("cerca"), obra("otra", lon = 2.9002)))
            assertEquals(ResultadoRevision.AVISADO, revisor().revisar())
            assertEquals(listOf("otra"), notificador.avisos.last())
            assertEquals(setOf("cerca", "otra"), almacen.ids)
        }

    @Test
    fun `olvida las avisadas que el feed ya no trae`() =
        runTest {
            almacen.ids = setOf("vieja", "cerca")
            revisor().revisar()
            assertEquals(setOf("cerca"), almacen.ids)
            assertTrue(notificador.avisos.isEmpty())
        }

    @Test
    fun `con el ajuste apagado refresca pero no avisa`() =
        runTest {
            ajuste.fijar(false)
            assertEquals(ResultadoRevision.DESACTIVADO, revisor().revisar())
            assertEquals(1, repositorio.refrescos)
            assertTrue(notificador.avisos.isEmpty())
            assertTrue(almacen.ids.isEmpty())
        }

    @Test
    fun `de noche no avisa y no anota nada para avisar al dia siguiente`() =
        runTest {
            reloj = Instant.parse("2026-12-11T03:00:00Z")
            assertEquals(ResultadoRevision.FUERA_DE_HORA, revisor().revisar())
            assertTrue(notificador.avisos.isEmpty())
            assertTrue(almacen.ids.isEmpty())
            reloj = Instant.parse("2026-12-11T06:00:00Z")
            assertEquals(ResultadoRevision.AVISADO, revisor().revisar())
        }

    @Test
    fun `sin permiso para notificar no anota las obras y lo reintenta`() =
        runTest {
            notificador.puede = false
            assertEquals(ResultadoRevision.NO_NOTIFICADO, revisor().revisar())
            assertTrue(almacen.ids.isEmpty())
            notificador.puede = true
            assertEquals(ResultadoRevision.AVISADO, revisor().revisar())
        }

    @Test
    fun `sin viajes recientes no hay carreteras habituales y no avisa`() =
        runTest {
            trazas = emptyList()
            assertEquals(ResultadoRevision.SIN_OBRAS, revisor().revisar())
            assertTrue(notificador.avisos.isEmpty())
        }

    @Test
    fun `una obra en curso sin fecha de fin no se avisa por la manana`() =
        runTest {
            repositorio.vigentes = IncidenciasVigentes(listOf(obra("curso", fin = null)))
            assertEquals(ResultadoRevision.SIN_OBRAS, revisor().revisar())
            assertTrue(notificador.avisos.isEmpty())
        }

    @Test
    fun `un fallo de red pide reintentar hasta el limite y luego sigue con la copia`() =
        runTest {
            repositorio.vigentes =
                IncidenciasVigentes(listOf(obra("cerca")), errorUltimo = ErrorIncidencias.SIN_RED)
            val tope = RevisorObrasProgramadas.MAX_REINTENTOS
            assertEquals(ResultadoRevision.REINTENTAR, revisor().revisar(intento = 0))
            assertEquals(ResultadoRevision.REINTENTAR, revisor().revisar(intento = tope - 1))
            assertEquals(ResultadoRevision.AVISADO, revisor().revisar(intento = tope))
        }

    @Test
    fun `varias obras nuevas salen en una sola notificacion`() =
        runTest {
            repositorio.vigentes = IncidenciasVigentes(listOf(obra("a"), obra("b", lon = 2.9002)))
            revisor().revisar()
            assertEquals(listOf(listOf("a", "b")), notificador.avisos)
        }
}
