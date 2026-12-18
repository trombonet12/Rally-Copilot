package app.trombito.rallycopilot.data.alertas

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.alertas.NotificadorObras
import app.trombito.rallycopilot.motor.alertas.Incidencia
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * [NotificadorObras] con una sola notificación (canal `obras_programadas`, importancia normal) que resume las obras:
 * en el título, cuántas; en el texto, las carreteras; desplegada, una línea por obra con su fecha de fin. Al tocarla
 * abre la app. Sin permiso de notificaciones (Android 13+) o con ellas apagadas no hace nada y devuelve `false`.
 * No lleva coordenadas.
 */
class NotificadorObrasAndroid(
    private val contexto: Context,
    private val zona: ZoneId = ZoneId.systemDefault(),
) : NotificadorObras {
    @Suppress("MissingPermission") // se comprueba antes con areNotificationsEnabled (incluye POST_NOTIFICATIONS)
    override fun avisar(obras: List<Incidencia>): Boolean {
        val gestor = NotificationManagerCompat.from(contexto)
        if (obras.isEmpty() || !gestor.areNotificationsEnabled()) return false
        contexto.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CANAL_OBRAS,
                contexto.getString(R.string.obras_canal_nombre),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = contexto.getString(R.string.obras_canal_descripcion) },
        )
        val estilo = NotificationCompat.InboxStyle()
        lineas(obras).forEach { estilo.addLine(it) }
        val titulo = contexto.resources.getQuantityString(R.plurals.obras_aviso_titulo, obras.size, obras.size)
        val constructor =
            NotificationCompat
                .Builder(contexto, CANAL_OBRAS)
                .setSmallIcon(R.drawable.ic_stat_rally)
                .setContentTitle(titulo)
                .setContentText(contexto.getString(R.string.obras_aviso_en, carreteras(obras)))
                .setStyle(estilo)
                .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                .setAutoCancel(true)
        contexto.packageManager.getLaunchIntentForPackage(contexto.packageName)?.let { abrir ->
            val banderas = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            constructor.setContentIntent(PendingIntent.getActivity(contexto, 0, abrir, banderas))
        }
        gestor.notify(ID_NOTIFICACION, constructor.build())
        return true
    }

    /** Hasta [MAX_CARRETERAS] carreteras distintas de [obras]; sin nombres, la descripción de la primera. */
    private fun carreteras(obras: List<Incidencia>): String {
        val nombres = obras.mapNotNull { it.carretera }.distinct()
        return if (nombres.isEmpty()) obras.first().descripcion else nombres.take(MAX_CARRETERAS).joinToString(", ")
    }

    /** Una línea por obra: su descripción y, si se conoce, «hasta el 12 ene». */
    private fun lineas(obras: List<Incidencia>): List<String> =
        obras.take(MAX_LINEAS).map { obra ->
            val fin = obra.fin?.let { FORMATO_FECHA.format(it.atZone(zona)) }
            if (fin == null) obra.descripcion else contexto.getString(R.string.obras_aviso_hasta, obra.descripcion, fin)
        }

    companion object {
        const val CANAL_OBRAS = "obras_programadas"
        private const val ID_NOTIFICACION = 4101
        private const val MAX_CARRETERAS = 4
        private const val MAX_LINEAS = 6
        private val FORMATO_FECHA = DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("es-ES"))
    }
}
