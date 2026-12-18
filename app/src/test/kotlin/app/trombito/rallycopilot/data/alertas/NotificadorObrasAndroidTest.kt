package app.trombito.rallycopilot.data.alertas

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.motor.alertas.Incidencia
import app.trombito.rallycopilot.motor.alertas.TipoIncidencia
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class NotificadorObrasAndroidTest {
    private lateinit var contexto: Context
    private lateinit var gestor: NotificationManager

    @Before
    fun preparar() {
        contexto = ApplicationProvider.getApplicationContext()
        gestor = contexto.getSystemService(NotificationManager::class.java)
    }

    private fun obra(
        id: String,
        carretera: String?,
        descripcion: String = "Obras en $carretera",
    ) = Incidencia(
        id,
        TipoIncidencia.OBRAS,
        listOf(PuntoGeo(39.6, 2.9)),
        carretera,
        descripcion,
        null,
        Instant.parse("2027-01-12T12:00:00Z"),
        null,
    )

    @Test
    fun `una notificacion resume las obras con su canal propio`() {
        val publicado = NotificadorObrasAndroid(contexto).avisar(listOf(obra("a", "Ma-10"), obra("b", "Ma-13")))

        assertTrue(publicado)
        val notificacion = shadowOf(gestor).allNotifications.single()
        val extras = notificacion.extras
        assertEquals("2 obras programadas en tus carreteras", extras.getCharSequence(Notification.EXTRA_TITLE))
        assertEquals("En Ma-10, Ma-13", extras.getCharSequence(Notification.EXTRA_TEXT))
        assertEquals(NotificadorObrasAndroid.CANAL_OBRAS, notificacion.channelId)
        assertEquals(1, gestor.notificationChannels.count { it.id == NotificadorObrasAndroid.CANAL_OBRAS })
    }

    @Test
    fun `una sola obra usa el singular`() {
        NotificadorObrasAndroid(contexto).avisar(listOf(obra("a", "Ma-10")))
        val titulo =
            shadowOf(gestor)
                .allNotifications
                .single()
                .extras
                .getCharSequence(Notification.EXTRA_TITLE)
        assertEquals("Obra programada en tus carreteras", titulo)
    }

    @Test
    fun `sin nombre de carretera el texto es la descripcion de la primera`() {
        NotificadorObrasAndroid(contexto).avisar(listOf(obra("a", null, "Obras, carril cortado")))
        val texto =
            shadowOf(gestor)
                .allNotifications
                .single()
                .extras
                .getCharSequence(Notification.EXTRA_TEXT)
        assertEquals("En Obras, carril cortado", texto)
    }

    @Test
    fun `con las notificaciones apagadas no publica nada y lo dice`() {
        shadowOf(gestor).setNotificationsEnabled(false)
        assertFalse(NotificadorObrasAndroid(contexto).avisar(listOf(obra("a", "Ma-10"))))
        assertTrue(shadowOf(gestor).allNotifications.isEmpty())
    }

    @Test
    fun `sin obras no publica nada`() {
        assertFalse(NotificadorObrasAndroid(contexto).avisar(emptyList()))
        assertTrue(shadowOf(gestor).allNotifications.isEmpty())
    }
}
