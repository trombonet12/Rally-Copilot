package app.trombito.rallycopilot.data.fuerzas

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.data.db.RallyDatabase
import app.trombito.rallycopilot.data.recorridos.PuntoRecorrido
import app.trombito.rallycopilot.data.recorridos.RepositorioRecorridosRoom
import app.trombito.rallycopilot.domain.diagnostico.NivelRegistro
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.ubicacion.PosicionEstimada
import app.trombito.rallycopilot.motor.fuerzas.PicoG
import app.trombito.rallycopilot.motor.fuerzas.ResumenEstilo
import app.trombito.rallycopilot.motor.fuerzas.RosaG
import app.trombito.rallycopilot.motor.fuerzas.TipoPicoG
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.velocidad.Fijacion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** El estilo de conducción guardado por recorrido y su total, con Room en memoria y el seguidor de verdad. */
@RunWith(RobolectricTestRunner::class)
class RepositorioEstiloTest {
    private class Registro : RegistroDiagnostico {
        val lineas = mutableListOf<String>()

        override fun registrar(
            nivel: NivelRegistro,
            etiqueta: String,
            mensaje: String,
        ) {
            lineas += "$nivel $etiqueta $mensaje"
        }

        override fun registrarSincrono(
            nivel: NivelRegistro,
            etiqueta: String,
            mensaje: String,
        ) = registrar(nivel, etiqueta, mensaje)
    }

    private lateinit var base: RallyDatabase
    private lateinit var estilos: RepositorioEstiloRoom
    private lateinit var recorridos: RepositorioRecorridosConEstilo
    private val alcance = CoroutineScope(Dispatchers.Unconfined)
    private val posiciones = MutableSharedFlow<PosicionEstimada>()
    private val registro = Registro()

    @Before
    fun preparar() {
        val contexto = ApplicationProvider.getApplicationContext<Context>()
        base = Room.inMemoryDatabaseBuilder(contexto, RallyDatabase::class.java).allowMainThreadQueries().build()
        estilos = RepositorioEstiloRoom(base.estiloDao())
        val estado = MutableStateFlow<EstadoNavegacion>(EstadoNavegacion.Libre(desdeMs = 0, distanciaM = 0.0))
        val seguidor = SeguidorFuerzas(estado, { posiciones }, { null }, alcance)
        recorridos =
            RepositorioRecorridosConEstilo(
                RepositorioRecorridosRoom(base.recorridosDao(), Dispatchers.Unconfined) { 1_000L },
                seguidor,
                estilos,
                registro,
            )
    }

    @After
    fun cerrar() {
        alcance.cancel()
        base.close()
    }

    private suspend fun fijar(
        tiempoMs: Long,
        velocidadMs: Double,
    ) = posiciones.emit(
        PosicionEstimada(
            Fijacion(PuntoGeo(39.6, 2.9), tiempoMs, velocidadMs, 90.0, 5.0),
            velocidadMs,
            90.0,
        ),
    )

    /** 1,2 km hacia el norte, un punto por segundo (el mínimo para que el recorrido se conserve es 1 km). */
    private fun ruta() = List(12) { PuntoRecorrido(39.5 + it * 0.001, 2.9, 10_000L + it * 1_000L, 30.0) }

    private var reloj = 0L

    /** Una fijación por segundo a cada velocidad (m/s); el reloj sigue entre viajes, como el del GPS. */
    private suspend fun conducir(vararg velocidades: Double) {
        for (v in velocidades) {
            reloj += 1_000
            fijar(reloj, v)
        }
    }

    /** Un viaje de 4 s con una frenada fuerte (de 20 a 14 m/s) si [frena]; si no, a 14 m/s constantes. */
    private suspend fun viaje(frena: Boolean): Long {
        val id = recorridos.empezar()
        if (frena) conducir(20.0, 20.0, 14.0, 14.0, 14.0) else conducir(14.0, 14.0, 14.0, 14.0, 14.0)
        recorridos.anadirPuntos(id, ruta())
        assertNotNull(recorridos.terminar(id))
        return id
    }

    @Test
    fun `sin viajes no hay estilo`() =
        runBlocking {
            assertNull(estilos.total().first())
            assertNull(estilos.delViaje(1).first())
        }

    @Test
    fun `al terminar el recorrido se guarda su estilo`() =
        runBlocking {
            val id = viaje(frena = true)

            val estilo = checkNotNull(estilos.delViaje(id).first())
            assertEquals(1, estilo.frenadasBruscas)
            assertEquals(0, estilo.aceleracionesBruscas + estilo.curvasBruscas)
            assertEquals(4L, estilo.segundos)
            assertEquals(62.0, estilo.distanciaM, 1e-6) // 20 + 14 + 14 + 14 m en los 4 intervalos
            assertTrue(estilo.maxFrenadaG in 0.3f..0.4f)
            assertEquals(0f, estilo.fraccionSobreLimite, 0f)
            assertTrue(estilo.suavidad in 0..100)
            assertEquals(estilo, estilos.total().first())
        }

    @Test
    fun `un recorrido descartado por corto no deja estilo`() =
        runBlocking {
            val id = recorridos.empezar()
            conducir(20.0, 20.0, 14.0, 14.0, 14.0)
            recorridos.anadirPuntos(id, ruta().take(2))

            assertNull(recorridos.terminar(id))

            assertNull(estilos.delViaje(id).first())
            assertNull(estilos.total().first())
        }

    @Test
    fun `el total suma los viajes y borrar uno lo quita`() =
        runBlocking {
            val primero = viaje(frena = true)
            // El GPS no se corta entre viajes y la fuerza se suaviza (media móvil): se deja asentar a velocidad
            // constante para que la frenada del primero no se cuele como un resto en el segundo.
            conducir(14.0, 14.0, 14.0, 14.0, 14.0, 14.0)
            val segundo = viaje(frena = false)

            val total = checkNotNull(estilos.total().first())
            val a = checkNotNull(estilos.delViaje(primero).first())
            val b = checkNotNull(estilos.delViaje(segundo).first())
            assertEquals(1, total.frenadasBruscas)
            assertEquals(a.segundos + b.segundos, total.segundos)
            assertEquals(a.distanciaM + b.distanciaM, total.distanciaM, 1e-6)
            assertEquals(a.maxFrenadaG, total.maxFrenadaG, 0f)
            assertTrue(b.maxFrenadaG < 0.01f)

            recorridos.borrar(primero)

            assertEquals(estilos.delViaje(segundo).first(), estilos.total().first())
            assertNull(estilos.delViaje(primero).first())
        }

    @Test
    fun `cerrar un recorrido huerfano no consume el viaje abierto`() =
        runBlocking {
            val id = recorridos.empezar()
            conducir(20.0, 20.0, 14.0, 14.0, 14.0)
            recorridos.anadirPuntos(id, ruta())

            assertNull(recorridos.terminar(999)) // un huérfano de otro proceso, que ya no existe
            assertNotNull(recorridos.terminar(id))

            assertEquals(1, checkNotNull(estilos.delViaje(id).first()).frenadasBruscas)
        }

    @Test
    fun `guardar de nuevo el mismo recorrido reemplaza su estilo`() =
        runBlocking {
            val id = viaje(frena = true)
            val vacio =
                ResumenEstilo(
                    segundos = 10.0,
                    distanciaM = 100.0,
                    maxFrenadaG = 0f,
                    maxAceleracionG = 0f,
                    maxLateralG = 0f,
                    frenadasBruscas = 0,
                    aceleracionesBruscas = 0,
                    curvasBruscas = 0,
                    segundosConLimite = 0.0,
                    segundosSobreLimite = 0.0,
                    excesoKmhSegundos = 0.0,
                    suavidad = 100,
                )

            estilos.guardar(id, vacio)

            assertEquals(0, checkNotNull(estilos.delViaje(id).first()).frenadasBruscas)
            assertEquals(
                1,
                base
                    .estiloDao()
                    .observarTodos()
                    .first()
                    .size,
            )
            assertTrue(registro.lineas.isEmpty())
        }

    private fun resumenBase() =
        ResumenEstilo(
            segundos = 10.0,
            distanciaM = 100.0,
            maxFrenadaG = 0f,
            maxAceleracionG = 0f,
            maxLateralG = 0f,
            frenadasBruscas = 0,
            aceleracionesBruscas = 0,
            curvasBruscas = 0,
            segundosConLimite = 0.0,
            segundosSobreLimite = 0.0,
            excesoKmhSegundos = 0.0,
            suavidad = 100,
        )

    private fun pico(
        g: Double,
        segundo: Double = 0.0,
    ) = PicoG(TipoPicoG.FRENADA, g, segundo, 39.6, 2.9)

    @Test
    fun `la rosa G se guarda con el viaje y el total la suma celda a celda`() =
        runBlocking {
            val primero = viaje(frena = true)
            val segundo = viaje(frena = false)
            val resumen = resumenBase()

            estilos.guardar(primero, resumen.copy(rosa = RosaG(List(32) { 1.0 })))
            estilos.guardar(segundo, resumen.copy(rosa = RosaG(List(32) { it.toDouble() })))

            assertEquals(List(32) { 1.0 }, checkNotNull(checkNotNull(estilos.delViaje(primero).first()).rosa).segundos)
            assertEquals(emptyList<Any>(), checkNotNull(estilos.delViaje(primero).first()).picos)
            assertEquals(
                List(32) { 1.0 + it },
                checkNotNull(checkNotNull(estilos.total().first()).rosa).segundos,
            )
        }

    @Test
    fun `los picos G hacen ida y vuelta y el total se queda con los cinco mayores`() =
        runBlocking {
            val primero = viaje(frena = false)
            val segundo = viaje(frena = false)
            val resumen = resumenBase()
            val picosPrimero = listOf(pico(0.40, 5.0), pico(0.55, 30.0), pico(0.20, 60.0))
            val picosSegundo = listOf(pico(0.70, 4.0), pico(0.10, 8.0), pico(0.30, 90.0), pico(0.35, 120.0))

            estilos.guardar(primero, resumen.copy(picos = picosPrimero))
            estilos.guardar(segundo, resumen.copy(picos = picosSegundo))

            val delPrimero = checkNotNull(estilos.delViaje(primero).first())
            assertEquals(listOf(0.55, 0.40, 0.20), delPrimero.picos.map { it.g })
            assertEquals(39.6, delPrimero.picos.first().lat, 1e-6)
            assertEquals(30.0, delPrimero.picos.first().segundo, 1e-6)
            assertEquals(TipoPicoG.FRENADA, delPrimero.picos.first().tipo)
            val total = checkNotNull(estilos.total().first())
            assertEquals(listOf(0.70, 0.55, 0.40, 0.35, 0.30), total.picos.map { it.g })
        }

    @Test
    fun `un viaje anterior a la v30 no tiene rosa ni picos y no estropea el total`() =
        runBlocking {
            val antiguo = viaje(frena = false)
            val nuevo = viaje(frena = false)
            val resumen = resumenBase()

            // Un viaje guardado antes de la v30: sin columnas de rosa ni de picos.
            base.estiloDao().guardar(resumen.aEntidad(antiguo).copy(rosaG = null, picosG = null))
            estilos.guardar(nuevo, resumen.copy(rosa = RosaG(List(32) { 2.0 }), picos = listOf(pico(0.5))))

            val delAntiguo = checkNotNull(estilos.delViaje(antiguo).first())
            assertNull(delAntiguo.rosa)
            assertTrue(delAntiguo.picos.isEmpty())
            val total = checkNotNull(estilos.total().first())
            assertEquals(List(32) { 2.0 }, checkNotNull(total.rosa).segundos)
            assertEquals(1, total.picos.size)
        }

    @Test
    fun `al terminar el recorrido se guardan la rosa y los picos con posicion`() =
        runBlocking {
            val id = viaje(frena = true)

            val estilo = checkNotNull(estilos.delViaje(id).first())

            assertTrue(checkNotNull(estilo.rosa).total() > 0.0)
            val mayor = estilo.picos.first()
            assertEquals(TipoPicoG.FRENADA, mayor.tipo)
            assertEquals(39.6, mayor.lat, 1e-6)
            assertEquals(2.9, mayor.lon, 1e-6)
            assertTrue(mayor.g > 0.3)
        }
}
