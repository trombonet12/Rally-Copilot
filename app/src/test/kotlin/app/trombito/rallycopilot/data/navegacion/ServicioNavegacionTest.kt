package app.trombito.rallycopilot.data.navegacion

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.RallyCopilotApplication
import app.trombito.rallycopilot.data.db.RallyDatabase
import app.trombito.rallycopilot.data.db.RecorridoEntity
import app.trombito.rallycopilot.domain.ajustes.AjustesConduccion
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.ritmo.SinPerfilRitmo
import app.trombito.rallycopilot.domain.ubicacion.FuenteUbicacion
import app.trombito.rallycopilot.motor.velocidad.Fijacion
import app.trombito.rallycopilot.ui.comun.FalsoRepositorioAjustesConduccion
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController

@Suppress("DEPRECATION") // ServiceController.withIntent: no hay alternativa para reenviar intents al mismo servicio
@RunWith(RobolectricTestRunner::class)
class ServicioNavegacionTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    @Before
    fun preparar() {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    private val controladores = mutableListOf<ServiceController<ServicioNavegacion>>()

    private fun crearServicio(): ServiceController<ServicioNavegacion> =
        Robolectric.buildService(ServicioNavegacion::class.java).create().also { controladores += it }

    /**
     * Un servicio que el test no destruye seguiría con su scope vivo: al acabar su sesión posaría tareas en el hilo
     * principal de un test posterior (o ya sin aplicación) y fallaría allí. `onDestroy` es idempotente. Después, el
     * scope de proceso del grafo Hilt, que no se cancela solo: sus colectores no deben sobrevivir al test.
     */
    @After
    fun limpiar() {
        controladores.forEach { it.destroy() }
        controladores.clear()
        (app as RallyCopilotApplication).segundoPlano.cancel()
    }

    @Test
    fun `la sesion de conduccion usa el perfil de ritmo aprendido y no el de partida`() {
        val servicio = crearServicio().get()

        // Con SinPerfilRitmo la estimacion de llegada se quedaba siempre en Valhalla x 1,12, aunque hubiera historico.
        assertNotSame(SinPerfilRitmo, servicio.crearSesion(1L).perfilRitmo)
    }

    @Test
    fun `empezar arranca el servicio y este pasa a primer plano con la notificacion del canal Conduccion`() {
        val controlador = crearServicio()
        val servicio = controlador.get()

        servicio.control.empezarLibre()
        val arrancado = shadowOf(app).nextStartedService
        assertEquals(ServicioNavegacion::class.java.name, arrancado.component?.className)
        assertTrue(servicio.control.estado.value is EstadoNavegacion.Libre)

        controlador.withIntent(arrancado).startCommand(0, 1)

        val notificacion = checkNotNull(shadowOf(servicio).lastForegroundNotification)
        assertEquals(NotificacionNavegacion.CANAL, notificacion.channelId)
        assertEquals(NotificacionNavegacion.ID_NOTIFICACION, shadowOf(servicio).lastForegroundNotificationId)
        assertEquals(1, notificacion.actions.size)
        assertNotNull(notificacion.contentIntent)

        val gestor = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertEquals("Conducción", gestor.getNotificationChannel(NotificacionNavegacion.CANAL).name.toString())

        controlador.destroy()
        assertEquals(EstadoNavegacion.Inactiva, servicio.control.estado.value)
    }

    @Test
    fun `la accion Terminar de la notificacion para la conduccion`() {
        val controlador = crearServicio()
        val servicio = controlador.get()
        servicio.control.empezarLibre()
        controlador.withIntent(shadowOf(app).nextStartedService).startCommand(0, 1)

        val terminar = Intent(app, ServicioNavegacion::class.java).setAction(ServicioNavegacion.ACCION_TERMINAR)
        controlador.withIntent(terminar).startCommand(0, 2)

        assertEquals(EstadoNavegacion.Inactiva, servicio.control.estado.value)
        assertNotNull(shadowOf(app).nextStoppedService)
    }

    @Test
    fun `tras Terminar no queda notificacion fantasma de Iniciando`() {
        val controlador = crearServicio()
        val servicio = controlador.get()
        servicio.control.empezarLibre()
        controlador.withIntent(shadowOf(app).nextStartedService).startCommand(0, 1)
        val gestor = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        servicio.control.terminar()
        controlador.destroy()
        // Deja que cualquier colector pendiente llegue al hilo principal y a los hilos de Default.
        repeat(20) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }

        assertEquals(EstadoNavegacion.Inactiva, servicio.control.estado.value)
        assertTrue(gestor.activeNotifications.none { it.id == NotificacionNavegacion.ID_NOTIFICACION })
    }

    @Test
    fun `sin permiso de ubicacion empezar publica Error y no arranca el servicio`() {
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val servicio = crearServicio().get()

        servicio.control.empezarLibre()

        assertTrue(servicio.control.estado.value is EstadoNavegacion.Error)
        assertEquals(null, shadowOf(app).nextStartedService)
    }

    private fun servicioEnPrimerPlano(
        copiloto: Boolean,
    ): Pair<ServiceController<ServicioNavegacion>, ServicioNavegacion> {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val controlador = crearServicio()
        val servicio = controlador.get()
        runBlocking { servicio.ajustes.elegirActivarConCopiloto(copiloto) }
        esperarAjusteCopiloto(servicio, copiloto)
        servicio.control.empezarLibre()
        controlador.withIntent(shadowOf(app).nextStartedService).startCommand(0, 1)
        return controlador to servicio
    }

    /**
     * El servicio lee «Copiloto» de [AjusteCopilotoEnArranque] (sin bloquear el hilo principal); la aplicación lo
     * mantiene al día en segundo plano, así que tras guardar el ajuste hay que esperar a que llegue.
     */
    private fun esperarAjusteCopiloto(
        servicio: ServicioNavegacion,
        esperado: Boolean,
    ) {
        val limite = System.currentTimeMillis() + PLAZO_ESPERA_MS
        while (servicio.copilotoEnArranque.activo != esperado && System.currentTimeMillis() < limite) Thread.sleep(10)
        assertEquals(esperado, servicio.copilotoEnArranque.activo)
    }

    // Service.getForegroundServiceType (API 29): lo que Robolectric guarda de la última llamada a startForeground.
    private fun tipoDe(servicio: ServicioNavegacion): Int = servicio.foregroundServiceType

    private fun esperarTipo(
        servicio: ServicioNavegacion,
        esperado: Int,
    ) {
        repeat(150) {
            shadowOf(Looper.getMainLooper()).idle()
            if (tipoDe(servicio) == esperado) return
            Thread.sleep(20)
        }
        assertEquals(esperado, tipoDe(servicio))
    }

    @Test
    fun `con Copiloto desactivado el primer plano no pide el tipo microfono aunque haya permiso`() {
        val (controlador, servicio) = servicioEnPrimerPlano(copiloto = false)

        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION, tipoDe(servicio))
        controlador.destroy()
    }

    @Test
    fun `con Copiloto activado y permiso el primer plano pide ubicacion y microfono`() {
        val (controlador, servicio) = servicioEnPrimerPlano(copiloto = true)

        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            tipoDe(servicio),
        )
        controlador.destroy()
    }

    @Test
    fun `con Copiloto activado pero sin permiso de microfono solo pide ubicacion`() {
        val controlador = crearServicio()
        val servicio = controlador.get()
        runBlocking { servicio.ajustes.elegirActivarConCopiloto(true) }
        esperarAjusteCopiloto(servicio, true)
        servicio.control.empezarLibre()
        controlador.withIntent(shadowOf(app).nextStartedService).startCommand(0, 1)

        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION, tipoDe(servicio))
        controlador.destroy()
    }

    @Test
    fun `al cambiar Copiloto en marcha se vuelve a declarar el primer plano con el tipo nuevo`() {
        val controlador = crearServicio()
        val servicio = controlador.get()
        servicio.fuente = FuenteSinPosiciones
        // Ajustes falsos solo para el servicio: sin la base real no hay carreras con la escucha de Vosk, que no
        // carga en la JVM del test (la real espera 5 s sin permiso y el test acaba antes).
        val ajustes = FalsoRepositorioAjustesConduccion(AjustesConduccion(activarConCopiloto = false))
        servicio.ajustes = ajustes
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        servicio.control.empezarLibre()
        controlador.withIntent(shadowOf(app).nextStartedService).startCommand(0, 1)
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION, tipoDe(servicio))

        runBlocking { ajustes.elegirActivarConCopiloto(true) }
        esperarTipo(
            servicio,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
        )

        runBlocking { ajustes.elegirActivarConCopiloto(false) }
        esperarTipo(servicio, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        controlador.destroy()
    }

    // --- Reinicio, fallo y huérfanos (QA-31) ---------------------------------------------------------

    /** Deja correr el hilo principal hasta que se cumpla [condicion] (el servicio actúa por su `Executor`). */
    private fun esperarEnPrincipal(condicion: () -> Boolean) =
        runBlocking {
            withTimeout(PLAZO_ESPERA_MS) {
                while (true) {
                    shadowOf(Looper.getMainLooper()).idle()
                    if (condicion()) break
                    delay(PASO_ESPERA_MS)
                }
            }
        }

    @Test
    fun `un reinicio sin solicitud pendiente se detiene a si mismo`() {
        val controlador = crearServicio()
        val servicio = controlador.get()

        // El sistema relanza el servicio (o llega un segundo arranque) sin que haya nada que recoger.
        controlador.withIntent(Intent(app, ServicioNavegacion::class.java)).startCommand(0, 7)

        assertTrue(shadowOf(servicio).isStoppedBySelf)
        assertEquals(7, shadowOf(servicio).stopSelfResultId)
        assertEquals(EstadoNavegacion.Inactiva, servicio.control.estado.value)
        controlador.destroy()
    }

    @Test
    fun `si la conduccion falla con una excepcion publica el error de arranque y se detiene`() {
        val controlador = crearServicio()
        val servicio = controlador.get()
        servicio.fuente = FuenteQueFalla
        servicio.control.empezarLibre()

        controlador.withIntent(shadowOf(app).nextStartedService).startCommand(0, 1)

        val estado =
            runBlocking {
                withTimeout(
                    PLAZO_ESPERA_MS,
                ) { servicio.control.estado.first { it is EstadoNavegacion.Error } }
            }
        assertEquals(app.getString(R.string.navegacion_error_arranque), (estado as EstadoNavegacion.Error).motivo)
        esperarEnPrincipal { shadowOf(servicio).isStoppedBySelf }
        controlador.destroy()
    }

    @Test
    fun `una conduccion nueva cierra la anterior antes de abrir su recorrido y nunca hay dos abiertos`() {
        val controlador = crearServicio()
        val servicio = controlador.get()
        servicio.fuente = FuenteSinPosiciones
        servicio.control.empezarReconocimiento("t1")
        controlador.withIntent(shadowOf(app).nextStartedService).startCommand(0, 1)
        val primero = esperarUnRecorridoAbierto(servicio)

        // Sustituye a la anterior: la vieja se cierra y se espera antes de que corra la nueva.
        servicio.control.empezarSegundaPasada("t1")
        controlador.withIntent(shadowOf(app).nextStartedService).startCommand(0, 2)
        var maximo = 0
        var ids = emptyList<Long>()
        runBlocking {
            withTimeout(PLAZO_ESPERA_MS) {
                while (ids.singleOrNull()?.let { it != primero } != true) {
                    ids = servicio.recorridos.idsEnCurso()
                    maximo = maxOf(maximo, ids.size)
                    delay(PASO_ESPERA_MS)
                }
            }
        }

        assertEquals(1, maximo)
        assertEquals(1, ids.size)
        controlador.destroy()
    }

    private fun esperarUnRecorridoAbierto(servicio: ServicioNavegacion): Long =
        runBlocking {
            withTimeout(PLAZO_ESPERA_MS) {
                var ids = servicio.recorridos.idsEnCurso()
                while (ids.size != 1) {
                    delay(PASO_ESPERA_MS)
                    ids = servicio.recorridos.idsEnCurso()
                }
                ids.single()
            }
        }

    @Test
    fun `al crearse cierra el recorrido que dejo abierto un proceso anterior`() {
        // Un recorrido sin fin, como el que deja un proceso muerto en plena conducción.
        val previa =
            Room
                .databaseBuilder(
                    app,
                    RallyDatabase::class.java,
                    RallyDatabase.NOMBRE,
                ).allowMainThreadQueries()
                .build()
        val huerfano =
            runBlocking {
                previa.recorridosDao().insertar(
                    RecorridoEntity(inicioMs = 1L, finMs = null, distanciaM = 0.0, destinoNombre = null),
                )
            }
        assertTrue(huerfano > 0)
        previa.close()

        val controlador = crearServicio()
        val servicio = controlador.get()

        val pendientes =
            runBlocking {
                withTimeout(PLAZO_ESPERA_MS) {
                    var ids = servicio.recorridos.idsEnCurso()
                    while (ids.isNotEmpty()) {
                        delay(PASO_ESPERA_MS)
                        ids = servicio.recorridos.idsEnCurso()
                    }
                    ids
                }
            }
        assertTrue(pendientes.isEmpty())
        controlador.destroy()
    }
}

private const val PLAZO_ESPERA_MS = 10_000L
private const val PASO_ESPERA_MS = 20L

/** GPS cuyo flujo revienta: la conducción cae con una excepción que no es de cancelación. */
private object FuenteQueFalla : FuenteUbicacion {
    override fun fijaciones(): Flow<Fijacion> = flow { throw IllegalStateException("GPS roto") }

    override fun tienePermiso(): Boolean = true
}

/** GPS que nunca da posiciones: la conducción queda esperando y el servicio sigue en primer plano. */
private object FuenteSinPosiciones : FuenteUbicacion {
    override fun fijaciones(): Flow<Fijacion> = flow { awaitCancellation() }

    override fun tienePermiso(): Boolean = true
}
