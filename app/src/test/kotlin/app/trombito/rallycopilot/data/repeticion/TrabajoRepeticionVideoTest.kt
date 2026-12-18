package app.trombito.rallycopilot.data.repeticion

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import app.trombito.rallycopilot.domain.repeticion.GeneradorRepeticion
import app.trombito.rallycopilot.domain.repeticion.MotivoFalloRepeticion
import app.trombito.rallycopilot.domain.repeticion.Preparacion
import app.trombito.rallycopilot.domain.repeticion.ProgresoRepeticion
import app.trombito.rallycopilot.motor.repeticion.FormatoRender
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import app.trombito.rallycopilot.motor.repeticion.ZonaPrivada
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File

@RunWith(RobolectricTestRunner::class)
class TrabajoRepeticionVideoTest {
    @get:Rule val carpeta = TemporaryFolder()

    private lateinit var contexto: Context
    private lateinit var gestor: NotificationManager

    private class GeneradorFalso(
        private val pasos: Flow<ProgresoRepeticion>,
    ) : GeneradorRepeticion {
        val generaciones = mutableListOf<Triple<Long, OpcionesRepeticion, Boolean>>()
        var cancelaciones = 0

        override suspend fun preparar(
            idRecorrido: Long,
            opciones: OpcionesRepeticion,
        ): Preparacion = error("El trabajo no prepara")

        override fun generar(
            idRecorrido: Long,
            opciones: OpcionesRepeticion,
            permitirDatosMoviles: Boolean,
        ): Flow<ProgresoRepeticion> {
            generaciones += Triple(idRecorrido, opciones, permitirDatosMoviles)
            return pasos
        }

        override fun cancelar() {
            cancelaciones++
        }
    }

    @Before
    fun preparar() {
        contexto = ApplicationProvider.getApplicationContext()
        gestor = contexto.getSystemService(NotificationManager::class.java)
    }

    private fun construir(
        generador: GeneradorRepeticion,
        entrada: Data,
    ): TrabajoRepeticionVideo {
        val fabrica =
            object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ): ListenableWorker = TrabajoRepeticionVideo(appContext, workerParameters, generador)
            }
        return TestListenableWorkerBuilder<TrabajoRepeticionVideo>(contexto)
            .setWorkerFactory(fabrica)
            .setInputData(entrada)
            .build()
    }

    private fun pedido(opciones: OpcionesRepeticion = OpcionesRepeticion()) =
        PedidoRepeticion(idRecorrido = 5L, opciones = opciones, permitirDatosMoviles = true)

    private fun titulosPublicados(): List<String?> =
        shadowOf(gestor).allNotifications.map { it.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() }

    @Test
    fun `genera con el pedido recibido y termina con las rutas y la notificacion de vídeo listo`() {
        val opciones = OpcionesRepeticion(fps = 24, zonasPrivadas = listOf(ZonaPrivada(39.7, 3.0, 200.0, 10.0, -20.0)))
        val generador =
            GeneradorFalso(
                flowOf(
                    ProgresoRepeticion.Preparando,
                    ProgresoRepeticion.Renderizando(50, FormatoRender.VERTICAL_9_16),
                    ProgresoRepeticion.Terminado(listOf("/v/a.mp4", "/v/b.mp4")),
                ),
            )
        val trabajo = construir(generador, pedido(opciones).aDatos(carpeta.newFolder("pedidos")))

        val resultado = runBlocking { trabajo.doWork() }

        assertEquals(Triple(5L, opciones, true), generador.generaciones.single())
        assertEquals(Result.success(MapeoTrabajoRepeticion.salidaExito(listOf("/v/a.mp4", "/v/b.mp4"))), resultado)
        assertEquals(listOf("2 vídeos listos"), titulosPublicados())
        assertEquals(0, generador.cancelaciones)
    }

    @Test
    fun `un fallo del generador da failure con el motivo y su notificacion`() {
        val generador =
            GeneradorFalso(
                flowOf(ProgresoRepeticion.Preparando, ProgresoRepeticion.Fallo(MotivoFalloRepeticion.SIN_ESPACIO)),
            )
        val trabajo = construir(generador, pedido().aDatos(carpeta.newFolder("pedidos")))

        val resultado = runBlocking { trabajo.doWork() }

        assertEquals(Result.failure(MapeoTrabajoRepeticion.salidaFallo(MotivoFalloRepeticion.SIN_ESPACIO)), resultado)
        assertEquals(listOf("No se pudo generar el vídeo"), titulosPublicados())
    }

    @Test
    fun `un flujo que acaba sin paso final es un fallo desconocido`() {
        val trabajo = construir(GeneradorFalso(flowOf(ProgresoRepeticion.Preparando)), pedido().aDatos(carpeta.root))

        val resultado = runBlocking { trabajo.doWork() }

        assertEquals(Result.failure(MapeoTrabajoRepeticion.salidaFallo(MotivoFalloRepeticion.DESCONOCIDO)), resultado)
    }

    @Test
    fun `una excepcion imprevista del generador es un fallo y aborta el render`() {
        val generador = GeneradorFalso(flow { throw IllegalStateException("fallo del codificador") })
        val trabajo = construir(generador, pedido().aDatos(carpeta.root))

        val resultado = runBlocking { trabajo.doWork() }

        assertEquals(Result.failure(MapeoTrabajoRepeticion.salidaFallo(MotivoFalloRepeticion.DESCONOCIDO)), resultado)
        assertEquals(1, generador.cancelaciones)
    }

    @Test
    fun `sin pedido legible falla sin llamar al generador`() {
        val generador = GeneradorFalso(flowOf(ProgresoRepeticion.Terminado(emptyList())))
        val trabajo = construir(generador, Data.EMPTY)

        val resultado = runBlocking { trabajo.doWork() }

        assertEquals(Result.failure(MapeoTrabajoRepeticion.salidaFallo(MotivoFalloRepeticion.DESCONOCIDO)), resultado)
        assertTrue(generador.generaciones.isEmpty())
    }

    @Test
    fun `el pedido en archivo se borra al terminar`() {
        val muchasZonas = List(400) { ZonaPrivada(39.0 + it / 1000.0, 3.0, 100.0 + it) }
        val entrada = pedido(OpcionesRepeticion(zonasPrivadas = muchasZonas)).aDatos(carpeta.newFolder("pedidos"))
        val archivo = File(requireNotNull(entrada.getString(PedidoRepeticion.CLAVE_ARCHIVO)))
        assertTrue(archivo.isFile)
        val generador = GeneradorFalso(flowOf(ProgresoRepeticion.Terminado(listOf("/v/a.mp4"))))

        runBlocking { construir(generador, entrada).doWork() }

        assertEquals(
            muchasZonas,
            generador.generaciones
                .single()
                .second.zonasPrivadas,
        )
        assertFalse(archivo.exists())
    }

    @Test
    fun `cancelar el trabajo aborta el generador y relanza la cancelacion`() =
        runBlocking {
            val arrancado = CompletableDeferred<Unit>()
            val generador =
                GeneradorFalso(
                    flow {
                        emit(ProgresoRepeticion.Preparando)
                        arrancado.complete(Unit)
                        awaitCancellation()
                    },
                )
            val entrada = pedido().aDatos(carpeta.newFolder("pedidos"))
            val trabajo = construir(generador, entrada)
            val tarea = async(Dispatchers.Default) { trabajo.doWork() }
            arrancado.await()

            tarea.cancelAndJoin()

            assertTrue(tarea.isCancelled)
            assertEquals(1, generador.cancelaciones)
            assertTrue("Cancelado no avisa de fin", titulosPublicados().isEmpty())
        }
}
