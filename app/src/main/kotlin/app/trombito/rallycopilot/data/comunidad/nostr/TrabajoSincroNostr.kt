package app.trombito.rallycopilot.data.comunidad.nostr

import android.content.Context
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
import java.util.concurrent.TimeUnit

/** Sincronización de los grupos por Nostr cada 6 h, con red y sin tocar la interfaz. [SincroNostr] no lanza. */
@HiltWorker
class TrabajoSincroNostr
    @AssistedInject
    constructor(
        @Assisted contexto: Context,
        @Assisted parametros: WorkerParameters,
        private val sincro: SincroNostr,
    ) : CoroutineWorker(contexto, parametros) {
        override suspend fun doWork(): Result {
            sincro.sincronizar()
            return Result.success()
        }

        companion object {
            const val NOMBRE_TRABAJO = "sincro-nostr"
            const val HORAS = 6L
        }
    }

/** [ProgramadorSincroNostr] con un trabajo periódico único (`KEEP`: llamarlo otra vez no lo reinicia). */
class ProgramadorSincroNostrWork(
    private val contexto: Context,
) : ProgramadorSincroNostr {
    override fun programar() {
        val peticion =
            PeriodicWorkRequestBuilder<TrabajoSincroNostr>(TrabajoSincroNostr.HORAS, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
        WorkManager
            .getInstance(contexto)
            .enqueueUniquePeriodicWork(TrabajoSincroNostr.NOMBRE_TRABAJO, ExistingPeriodicWorkPolicy.KEEP, peticion)
    }
}
