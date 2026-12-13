package app.trombito.rallycopilot.data.region

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.data.datosmapa.TrabajoDatosMapa
import app.trombito.rallycopilot.motor.region.NivelSatelite
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.IOException

/**
 * Descarga del satélite PNOA de una comunidad (trabajo único `satelite-region-<id>`) en primer plano con notificación
 * de progreso. Un corte de red reintenta con espera y lo ya bajado no se repite ([EjecutorSateliteRegion]); llegar al
 * límite de espacio termina sin reintentar.
 */
@HiltWorker
class TrabajoSateliteRegion
    @AssistedInject
    constructor(
        @Assisted private val contexto: Context,
        @Assisted parametros: WorkerParameters,
        private val ejecutor: EjecutorSateliteRegion,
    ) : CoroutineWorker(contexto, parametros) {
        private var ultimoAviso = 0L

        override suspend fun doWork(): Result {
            val id = inputData.getString(CLAVE_ID)
            val nivel = NivelSatelite.entries.firstOrNull { it.name == inputData.getString(CLAVE_NIVEL) }
            return if (id == null || nivel == null || nivel == NivelSatelite.NINGUNO) {
                Result.failure()
            } else {
                descargar(id, nivel)
            }
        }

        private suspend fun descargar(
            id: String,
            nivel: NivelSatelite,
        ): Result =
            try {
                when (ejecutor.ejecutar(id, nivel, ::publicarProgreso)) {
                    ResultadoSateliteRegion.HECHO -> Result.success()
                    ResultadoSateliteRegion.LIMITE, ResultadoSateliteRegion.SIN_REGION -> Result.failure()
                }
            } catch (e: IOException) {
                Log.w(ETIQUETA_LOG, "Satélite de $id interrumpido (intento $runAttemptCount)", e)
                if (runAttemptCount >= MAX_INTENTOS) Result.failure() else Result.retry()
            }

        override suspend fun getForegroundInfo(): ForegroundInfo = infoPrimerPlano(0, 0)

        private suspend fun publicarProgreso(
            hechas: Int,
            totales: Int,
        ) {
            val ahora = System.currentTimeMillis()
            val terminado = totales > 0 && hechas >= totales
            if (!terminado && ahora - ultimoAviso < INTERVALO_AVISO_MS && ultimoAviso != 0L) return
            ultimoAviso = ahora
            setProgress(workDataOf(CLAVE_HECHAS to hechas, CLAVE_TOTALES to totales))
            try {
                setForeground(infoPrimerPlano(hechas, totales))
            } catch (_: IllegalStateException) {
                // Android 12+ no deja pasar a primer plano desde segundo plano: la descarga sigue sin notificación.
            }
        }

        private fun infoPrimerPlano(
            hechas: Int,
            totales: Int,
        ): ForegroundInfo {
            val gestor = contexto.getSystemService(NotificationManager::class.java)
            gestor.createNotificationChannel(
                NotificationChannel(
                    TrabajoDatosMapa.CANAL_DESCARGAS,
                    contexto.getString(R.string.descargas_canal_nombre),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
            val porcentaje = if (totales > 0) (hechas * PORCENTAJE_TOTAL / totales).coerceIn(0, PORCENTAJE_TOTAL) else 0
            val notificacion =
                NotificationCompat
                    .Builder(contexto, TrabajoDatosMapa.CANAL_DESCARGAS)
                    .setSmallIcon(R.drawable.ic_stat_rally)
                    .setContentTitle(contexto.getString(R.string.satelite_region_titulo))
                    .setContentText(contexto.getString(R.string.detalle_progreso, hechas, totales))
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setProgress(PORCENTAJE_TOTAL, porcentaje, totales <= 0)
                    .addAction(
                        0,
                        contexto.getString(R.string.descargas_cancelar),
                        WorkManager.getInstance(contexto).createCancelPendingIntent(id),
                    ).build()
            return ForegroundInfo(ID_NOTIFICACION, notificacion, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        }

        companion object {
            const val ETIQUETA = "satelite-region"
            const val PREFIJO_NOMBRE = "satelite-region-"
            const val PREFIJO_ETIQUETA_ID = "satelite-region-id:"
            const val CLAVE_HECHAS = "hechas"
            const val CLAVE_TOTALES = "totales"
            private const val CLAVE_ID = "region"
            private const val CLAVE_NIVEL = "nivel"
            private const val ETIQUETA_LOG = "TrabajoSateliteRegion"
            private const val ID_NOTIFICACION = 4013
            private const val MAX_INTENTOS = 10
            private const val INTERVALO_AVISO_MS = 1_000L
            private const val PORCENTAJE_TOTAL = 100

            /** Datos de entrada de la descarga de [nivel] de la comunidad [id]. */
            fun datos(
                id: String,
                nivel: NivelSatelite,
            ): Data = workDataOf(CLAVE_ID to id, CLAVE_NIVEL to nivel.name)
        }
    }
