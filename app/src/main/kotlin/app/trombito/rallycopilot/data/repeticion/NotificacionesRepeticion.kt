package app.trombito.rallycopilot.data.repeticion

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.repeticion.MotivoFalloRepeticion
import app.trombito.rallycopilot.domain.repeticion.ProgresoRepeticion
import java.util.UUID

/**
 * Notificaciones de la generación del vídeo en segundo plano: la de progreso (primer plano, canal bajo, con
 * «Cancelar») y la de fin (canal propio, importancia normal). Tocar cualquiera abre la app.
 */
internal class NotificacionesRepeticion(
    private val contexto: Context,
) {
    /** Primer plano del trabajo [idTrabajo] con el texto y la barra del [progreso]. */
    fun primerPlano(
        idTrabajo: UUID,
        progreso: ProgresoRepeticion,
    ): ForegroundInfo {
        crearCanales()
        val (hecho, indeterminado) = barra(progreso)
        val constructor =
            NotificationCompat
                .Builder(contexto, CANAL_PROGRESO)
                .setSmallIcon(R.drawable.ic_stat_rally)
                .setContentTitle(contexto.getString(R.string.repeticion_bg_titulo))
                .setContentText(textoFase(progreso))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setProgress(PORCENTAJE_TOTAL, hecho, indeterminado)
                .addAction(
                    0,
                    contexto.getString(R.string.repeticion_bg_cancelar),
                    WorkManager.getInstance(contexto).createCancelPendingIntent(idTrabajo),
                )
        abrirApp()?.let(constructor::setContentIntent)
        return ForegroundInfo(ID_PROGRESO, constructor.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    fun avisarListo(videos: Int) {
        val titulo = contexto.resources.getQuantityString(R.plurals.repeticion_bg_listo_titulo, videos, videos)
        avisarFin(titulo, contexto.getString(R.string.repeticion_bg_listo_texto))
    }

    fun avisarError(motivo: MotivoFalloRepeticion) {
        avisarFin(contexto.getString(R.string.repeticion_bg_error_titulo), contexto.getString(textoMotivo(motivo)))
    }

    /** Porcentaje global de la barra y si es indeterminada (todavía no hay porcentaje que enseñar). */
    private fun barra(progreso: ProgresoRepeticion): Pair<Int, Boolean> =
        when (progreso) {
            is ProgresoRepeticion.Descargando -> {
                progreso.porcentaje.coerceIn(0, PORCENTAJE_TOTAL) to false
            }

            is ProgresoRepeticion.Renderizando -> {
                val total = progreso.total.coerceAtLeast(1)
                val hechos = (progreso.indice - 1).coerceIn(0, total - 1) * PORCENTAJE_TOTAL
                ((hechos + progreso.porcentaje.coerceIn(0, PORCENTAJE_TOTAL)) / total) to false
            }

            else -> {
                0 to true
            }
        }

    private fun textoFase(progreso: ProgresoRepeticion): String =
        when {
            progreso is ProgresoRepeticion.Descargando -> {
                contexto.getString(
                    R.string.repeticion_bg_fase_descargando,
                    progreso.porcentaje,
                    progreso.megabytesRestantes,
                )
            }

            progreso is ProgresoRepeticion.Renderizando && progreso.total > 1 -> {
                contexto.getString(
                    R.string.repeticion_bg_fase_renderizando,
                    progreso.indice,
                    progreso.total,
                    progreso.porcentaje,
                )
            }

            progreso is ProgresoRepeticion.Renderizando -> {
                contexto.getString(R.string.repeticion_bg_fase_renderizando_uno, progreso.porcentaje)
            }

            else -> {
                contexto.getString(R.string.repeticion_bg_fase_preparando)
            }
        }

    /** Notificación de fin: canal propio, se descarta al tocarla y abre la app. */
    private fun avisarFin(
        titulo: String,
        texto: String,
    ) {
        crearCanales()
        val constructor =
            NotificationCompat
                .Builder(contexto, CANAL_FIN)
                .setSmallIcon(R.drawable.ic_stat_rally)
                .setContentTitle(titulo)
                .setContentText(texto)
                .setAutoCancel(true)
        abrirApp()?.let(constructor::setContentIntent)
        contexto.getSystemService(NotificationManager::class.java).notify(ID_FIN, constructor.build())
    }

    private fun crearCanales() {
        val gestor = contexto.getSystemService(NotificationManager::class.java)
        gestor.createNotificationChannel(
            NotificationChannel(
                CANAL_PROGRESO,
                contexto.getString(R.string.repeticion_bg_canal_progreso_nombre),
                NotificationManager.IMPORTANCE_LOW,
            ).apply { description = contexto.getString(R.string.repeticion_bg_canal_progreso_descripcion) },
        )
        gestor.createNotificationChannel(
            NotificationChannel(
                CANAL_FIN,
                contexto.getString(R.string.repeticion_bg_canal_fin_nombre),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = contexto.getString(R.string.repeticion_bg_canal_fin_descripcion) },
        )
    }

    private fun abrirApp(): PendingIntent? =
        contexto.packageManager.getLaunchIntentForPackage(contexto.packageName)?.let { abrir ->
            val banderas = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            PendingIntent.getActivity(contexto, 0, abrir, banderas)
        }

    companion object {
        const val CANAL_PROGRESO = "repeticion-progreso"
        const val CANAL_FIN = "repeticion-fin"
        private const val ID_PROGRESO = 4201
        private const val ID_FIN = 4202
        private const val PORCENTAJE_TOTAL = 100

        /** Texto (recurso) con el que se explica un [MotivoFalloRepeticion] al usuario. */
        fun textoMotivo(motivo: MotivoFalloRepeticion): Int =
            when (motivo) {
                MotivoFalloRepeticion.VIAJE_NO_ENCONTRADO -> R.string.repeticion_bg_error_viaje
                MotivoFalloRepeticion.SIN_ESPACIO -> R.string.repeticion_bg_error_espacio
                MotivoFalloRepeticion.DESCARGA -> R.string.repeticion_bg_error_descarga
                MotivoFalloRepeticion.CODIFICADOR -> R.string.repeticion_bg_error_codificador
                MotivoFalloRepeticion.NO_DISPONIBLE -> R.string.repeticion_bg_error_no_disponible
                MotivoFalloRepeticion.DESCONOCIDO -> R.string.repeticion_bg_error_desconocido
            }
    }
}
