package app.trombito.rallycopilot.data.alertas

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * La pasada diaria de las obras programadas en segundo plano (trabajo periódico `obras-programadas`, ver
 * [ProgramadorObrasWork]): delega en [RevisorObrasProgramadas]. Un fallo de red reintenta con backoff (hasta
 * [RevisorObrasProgramadas.MAX_REINTENTOS] veces); lo demás termina con éxito, y un error inesperado solo cuenta como
 * fallo de esta pasada (la siguiente corre igual).
 */
@HiltWorker
class TrabajoObrasProgramadas
    @AssistedInject
    constructor(
        @Assisted contexto: Context,
        @Assisted parametros: WorkerParameters,
        private val revisor: RevisorObrasProgramadas,
    ) : CoroutineWorker(contexto, parametros) {
        @Suppress("TooGenericExceptionCaught") // accesorio en segundo plano: nada debe tumbar el trabajo periódico
        override suspend fun doWork(): Result =
            try {
                when (revisor.revisar(runAttemptCount)) {
                    ResultadoRevision.REINTENTAR -> Result.retry()
                    else -> Result.success()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(ETIQUETA_LOG, "Revisión de obras interrumpida: ${e.javaClass.simpleName}")
                Result.failure()
            }

        companion object {
            const val NOMBRE_TRABAJO = "obras-programadas"
            const val HORAS = 24L
            private const val ETIQUETA_LOG = "TrabajoObras"
        }
    }

/** Programa la revisión diaria de obras (en la app, WorkManager). Idempotente. */
fun interface ProgramadorObras {
    fun programar()
}

/**
 * [ProgramadorObras] con un trabajo periódico único de [TrabajoObrasProgramadas.HORAS] h (`KEEP`: llamarlo en cada
 * arranque no lo reinicia), con red y sin batería baja. El primer disparo se retrasa hasta las [HORA_MANANA]:
 * [MINUTO_MANANA] locales, para que el aviso salga por la mañana; los siguientes siguen a 24 h (con la deriva que
 * meta el sistema; la pasada no avisa de noche, ver [RevisorObrasProgramadas]).
 */
class ProgramadorObrasWork(
    private val contexto: Context,
    private val ahora: () -> ZonedDateTime = { ZonedDateTime.now(ZoneId.systemDefault()) },
) : ProgramadorObras {
    override fun programar() {
        val restricciones =
            Constraints
                .Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
        val peticion =
            PeriodicWorkRequestBuilder<TrabajoObrasProgramadas>(TrabajoObrasProgramadas.HORAS, TimeUnit.HOURS)
                .setConstraints(restricciones)
                .setInitialDelay(retrasoHastaManana(ahora()).toMillis(), TimeUnit.MILLISECONDS)
                .build()
        WorkManager
            .getInstance(contexto)
            .enqueueUniquePeriodicWork(
                TrabajoObrasProgramadas.NOMBRE_TRABAJO,
                ExistingPeriodicWorkPolicy.KEEP,
                peticion,
            )
    }

    companion object {
        const val HORA_MANANA = 7
        const val MINUTO_MANANA = 30

        /** Lo que falta desde [ahora] hasta las 07:30 locales de hoy (si ya pasaron, de mañana). */
        fun retrasoHastaManana(ahora: ZonedDateTime): Duration {
            val hoy =
                ahora
                    .withHour(HORA_MANANA)
                    .withMinute(MINUTO_MANANA)
                    .withSecond(0)
                    .withNano(0)
            val objetivo = if (hoy.isAfter(ahora)) hoy else hoy.plusDays(1)
            return Duration.between(ahora, objetivo)
        }
    }
}
