package app.trombito.rallycopilot.data.alertas

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.ListenableWorker.Result
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import app.trombito.rallycopilot.domain.alertas.AjustesObrasProgramadas
import app.trombito.rallycopilot.domain.alertas.AlmacenObrasAvisadas
import app.trombito.rallycopilot.domain.alertas.ErrorIncidencias
import app.trombito.rallycopilot.domain.alertas.IncidenciasVigentes
import app.trombito.rallycopilot.domain.alertas.NotificadorObras
import app.trombito.rallycopilot.domain.alertas.RepositorioIncidencias
import app.trombito.rallycopilot.motor.alertas.Incidencia
import app.trombito.rallycopilot.motor.alertas.TipoIncidencia
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/** El trabajo diario con un WorkManager de pruebas: ejecución del trabajo y su programación periódica. */
@RunWith(RobolectricTestRunner::class)
class TrabajoObrasProgramadasTest {
    private lateinit var contexto: Context

    private val ahora = Instant.parse("2026-12-11T07:30:00Z")
    private val traza = (0..20).map { PuntoGeo(39.600 + it * 0.001, 2.90) }
    private val obra =
        Incidencia(
            "plan",
            TipoIncidencia.OBRAS,
            listOf(PuntoGeo(39.610, 2.9003)),
            "Ma-10",
            "Obras en Ma-10",
            null,
            ahora.plusSeconds(86_400),
            null,
        )

    private class Repositorio(
        val vigentes: IncidenciasVigentes,
    ) : RepositorioIncidencias {
        private val estado = MutableStateFlow(IncidenciasVigentes())
        override val incidencias: StateFlow<IncidenciasVigentes> = estado

        override suspend fun refrescar() {
            estado.value = vigentes
        }
    }

    private class Almacen : AlmacenObrasAvisadas {
        var ids: Set<String> = emptySet()

        override suspend fun avisadas() = ids

        override suspend fun guardar(ids: Set<String>) {
            this.ids = ids
        }
    }

    private class AjusteActivo : AjustesObrasProgramadas {
        override fun observar(): Flow<Boolean> = MutableStateFlow(true).map { it }

        override suspend fun avisar() = true

        override suspend fun fijar(activo: Boolean) = Unit
    }

    private val avisos = ArrayList<List<String>>()
    private val almacen = Almacen()

    @Before
    fun preparar() {
        contexto = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            contexto,
            Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
    }

    private fun ejecutar(
        vigentes: IncidenciasVigentes,
        intento: Int = 0,
        trazas: suspend () -> List<List<PuntoGeo>> = { listOf(traza) },
    ): Result {
        val revisor =
            RevisorObrasProgramadas(
                Repositorio(vigentes),
                { trazas() },
                NotificadorObras { obras ->
                    avisos.add(obras.map { it.id })
                    true
                },
                AjusteActivo(),
                almacen,
                { ahora },
                ZoneOffset.UTC,
            )
        val fabrica =
            object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ): ListenableWorker = TrabajoObrasProgramadas(appContext, workerParameters, revisor)
            }
        val trabajo =
            TestListenableWorkerBuilder<TrabajoObrasProgramadas>(contexto)
                .setWorkerFactory(fabrica)
                .setRunAttemptCount(intento)
                .build()
        return runBlocking { trabajo.doWork() }
    }

    @Test
    fun `el trabajo refresca, avisa de la obra en la carretera habitual y termina con exito`() {
        assertEquals(Result.success(), ejecutar(IncidenciasVigentes(listOf(obra))))
        assertEquals(listOf(listOf("plan")), avisos)
        assertEquals(setOf("plan"), almacen.ids)
    }

    @Test
    fun `sin red reintenta con backoff y tras los reintentos termina con exito`() {
        val sinRed = IncidenciasVigentes(emptyList(), errorUltimo = ErrorIncidencias.SIN_RED)
        assertEquals(Result.retry(), ejecutar(sinRed, intento = 0))
        assertTrue(avisos.isEmpty())
        assertEquals(Result.success(), ejecutar(sinRed, intento = RevisorObrasProgramadas.MAX_REINTENTOS))
    }

    @Test
    fun `un error inesperado es un fallo de esta pasada y no lanza`() {
        val resultado = ejecutar(IncidenciasVigentes(listOf(obra))) { error("Room roto") }
        assertEquals(Result.failure(), resultado)
        assertTrue(avisos.isEmpty())
    }

    @Test
    fun `programar deja un trabajo periodico unico de 24 horas con red y bateria no baja`() {
        val programador = ProgramadorObrasWork(contexto)
        programador.programar()
        programador.programar()

        val trabajos =
            WorkManager
                .getInstance(contexto)
                .getWorkInfosForUniqueWork(TrabajoObrasProgramadas.NOMBRE_TRABAJO)
                .get()
        assertEquals("KEEP: una sola petición", 1, trabajos.size)
        val trabajo = trabajos.single()
        assertEquals(WorkInfo.State.ENQUEUED, trabajo.state)
        val cada = TimeUnit.HOURS.toMillis(TrabajoObrasProgramadas.HORAS)
        assertEquals(cada, trabajo.periodicityInfo?.repeatIntervalMillis)
        assertEquals(NetworkType.CONNECTED, trabajo.constraints.requiredNetworkType)
        assertTrue(trabajo.constraints.requiresBatteryNotLow())
        assertFalse(trabajo.constraints.requiresCharging())
    }

    private fun retraso(
        hora: Int,
        minuto: Int,
    ) = ProgramadorObrasWork.retrasoHastaManana(
        ZonedDateTime.of(2026, 12, 11, hora, minuto, 0, 0, ZoneId.of("Europe/Madrid")),
    )

    @Test
    fun `el primer disparo espera a las 07 30 de la manana`() {
        assertEquals(Duration.ofMinutes(150), retraso(5, 0))
        assertEquals(Duration.ofMinutes(23 * 60 + 30), retraso(8, 0))
        assertEquals("a las 07:30 en punto, mañana", Duration.ofHours(24), retraso(7, 30))
        assertEquals(Duration.ofMinutes(7 * 60 + 30), retraso(0, 0))
    }
}
