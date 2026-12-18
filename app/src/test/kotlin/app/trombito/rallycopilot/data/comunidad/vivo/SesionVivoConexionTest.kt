package app.trombito.rallycopilot.data.comunidad.vivo

import app.trombito.rallycopilot.data.comunidad.nostr.AbridorRelay
import app.trombito.rallycopilot.data.comunidad.nostr.EnlaceRelay
import app.trombito.rallycopilot.data.comunidad.nostr.FuenteRelays
import app.trombito.rallycopilot.data.comunidad.nostr.RegistroEnMemoria
import app.trombito.rallycopilot.domain.comunidad.EstadoComunidad
import app.trombito.rallycopilot.domain.comunidad.EstadoSesion
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.ui.comunidad.EjemploComunidad
import app.trombito.rallycopilot.ui.comunidad.FalsoRepositorioComunidad
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

/**
 * La «conexión» de la salida es el estado de los WebSocket con los relays, no haber recibido algo de otros coches:
 * solo yo con un relay abierto no es «sin conexión»; sin ningún relay, sí; y cuando llega otro coche, somos dos.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SesionVivoConexionTest {
    private val reloj = RelojFalso()
    private val relay = RelayVivoFalso(reloj)
    private val tiempos =
        TiemposVivo(
            graciaNavegacionMs = 60_000,
            refrescoMs = 1_000,
            reconvocarMs = 100,
            reconexionBaseMs = 20,
            reconexionMaxMs = 50,
            plazoEnvioMs = 1_000,
        )
    private val joan = EjemploComunidad.yo
    private val ana = EjemploComunidad.ana
    private val grupo = EjemploComunidad.grupo()

    /** Un abridor que se puede «tumbar»: con [caido] ningún relay deja abrir conexión. */
    private inner class AbridorConmutable : AbridorRelay {
        @Volatile var caido = false

        override suspend fun abrir(url: String): EnlaceRelay {
            if (caido) throw IOException("relay caído")
            return relay.abrir(url)
        }
    }

    /**
     * Un relay que acepta la conexión y la corta él mismo: la apertura número `n` (0, 1, 2... por URL) dura
     * [duracionMs]`(n)` ms virtuales (el reloj de la sesión sigue al virtual) y acaba en [IOException].
     */
    private inner class AbridorQueCae(
        private val ahoraVirtualMs: () -> Long,
        private val duracionMs: (Int) -> Long = { 0L },
    ) : AbridorRelay {
        val aperturas = mutableMapOf<String, MutableList<Long>>()
        private val inicioMs = reloj.ms

        override suspend fun abrir(url: String): EnlaceRelay {
            sincronizarReloj()
            val lista = aperturas.getOrPut(url) { mutableListOf() }
            val duracion = duracionMs(lista.size)
            lista += ahoraVirtualMs()
            return object : EnlaceRelay {
                override suspend fun enviar(texto: String) = Unit

                override suspend fun recibir(): String? {
                    delay(duracion)
                    sincronizarReloj()
                    throw IOException("relay que cae")
                }

                override fun cerrar() = Unit
            }
        }

        /** El reloj de la sesión sigue al tiempo virtual (se fija, no se suma: varios relays comparten reloj). */
        private fun sincronizarReloj() {
            reloj.ms = inicioMs + ahoraVirtualMs()
        }

        fun huecos(url: String): List<Long> = aperturas.getValue(url).zipWithNext { a, b -> b - a }
    }

    private val tiemposBackoff =
        TiemposVivo(
            graciaNavegacionMs = 600_000,
            refrescoMs = 1_000,
            reconexionBaseMs = 1_000,
            reconexionMaxMs = 8_000,
            conexionEstableMs = 60_000,
            plazoEnvioMs = 1_000,
        )

    private inner class Movil(
        escena: TestScope,
        yo: Miembro,
        abridor: AbridorRelay,
        tiemposMovil: TiemposVivo = tiempos,
    ) {
        private val ambito = escena.backgroundScope
        val ubicacion = UbicacionFalsa()
        val registro = RegistroEnMemoria()
        val sesion =
            SesionVivoNostr(
                repositorio = FalsoRepositorioComunidad(EstadoComunidad(true, yo), listOf(grupo)),
                ubicacion = ubicacion,
                estadoNavegacion = { MutableStateFlow<EstadoNavegacion>(EstadoNavegacion.Libre(0, 0.0)) },
                relays = FuenteRelays { listOf("wss://a", "wss://b") },
                abridor = abridor,
                registro = registro,
                ambito = ambito,
                tiempos = tiemposMovil,
                ahoraMs = { reloj.ms },
                monotonicoMs = { reloj.ms },
            )

        fun oirConvocatorias() = ambito.launch { sesion.convocatorias.collect { } }

        val activa get() = sesion.estado.value as? EstadoSesion.Activa
    }

    private fun TestScope.asentar() = runCurrent()

    private fun TestScope.pasar(ms: Long) {
        advanceTimeBy(ms)
        asentar()
    }

    private fun TestScope.esperar(condicion: () -> Boolean) {
        asentar()
        var esperado = 0L
        while (!condicion()) {
            if (esperado >= ESPERA_MS) fail("La condición no se cumplió en $ESPERA_MS ms de tiempo virtual")
            pasar(PASO_MS)
            esperado += PASO_MS
        }
    }

    @Test
    fun `solo yo con los relays abiertos no es sin conexion en cuanto conectan`() =
        runTest {
            val movil = Movil(this, joan, relay)

            movil.sesion.convocar(grupo.id, null)
            asentar() // sin pasar el refresco periódico: el estado sigue a la conexión, no al reloj

            val activa = checkNotNull(movil.activa)
            assertTrue("hay relays abiertos", relay.abiertas > 0)
            assertFalse("estar solo no es no tener conexión", activa.sinConexion)
            assertTrue(activa.coches.isEmpty())
        }

    @Test
    fun `solo yo sigue conectado pasado el tiempo sin recibir nada de nadie`() =
        runTest {
            val movil = Movil(this, joan, relay)

            movil.sesion.convocar(grupo.id, null)
            pasar(tiempos.refrescoMs * 5)

            assertFalse(checkNotNull(movil.activa).sinConexion)
        }

    @Test
    fun `con todos los relays caidos es sin conexion y al volver deja de serlo`() =
        runTest {
            val abridor = AbridorConmutable().also { it.caido = true }
            val movil = Movil(this, joan, abridor)

            movil.sesion.convocar(grupo.id, null)
            pasar(tiempos.refrescoMs * 3)
            assertTrue(checkNotNull(movil.activa).sinConexion)

            abridor.caido = false
            esperar { movil.activa?.sinConexion == false }
        }

    @Test
    fun `si cae la conexion en plena salida pasa a sin conexion`() =
        runTest {
            val abridor = AbridorConmutable()
            val movil = Movil(this, joan, abridor)
            movil.sesion.convocar(grupo.id, null)
            asentar()
            assertFalse(checkNotNull(movil.activa).sinConexion)

            abridor.caido = true
            relay.caerTodas()
            esperar { movil.activa?.sinConexion == true }
        }

    @Test
    fun `cuando llega otro coche son dos y no hay sin conexion`() =
        runTest {
            val a = Movil(this, joan, relay)
            val b = Movil(this, ana, relay)
            val oyente = b.oirConvocatorias()
            a.sesion.convocar(grupo.id, null)
            esperar {
                b.sesion.convocatorias.value
                    .isNotEmpty()
            }
            assertTrue("solo él: 1 coche", checkNotNull(a.activa).coches.isEmpty())
            assertFalse(checkNotNull(a.activa).sinConexion)

            b.sesion.unirse(
                b.sesion.convocatorias.value
                    .single(),
            )
            oyente.cancel()
            val destino = PuntoGeo(LAT, LON)
            esperar {
                b.ubicacion.emitir(destino, reloj.ms, 72.0, 0.0)
                reloj.ms += AVANCE_MS
                a.activa?.coches?.isNotEmpty() == true
            }
            val activa = checkNotNull(a.activa)
            assertEquals("dos coches: yo y Ana", 2, activa.coches.size + 1)
            assertFalse(activa.sinConexion)
        }

    @Test
    fun `un relay que cae nada mas conectar se reintenta con backoff exponencial hasta el tope`() =
        runTest {
            val abridor = AbridorQueCae({ testScheduler.currentTime })
            val movil = Movil(this, joan, abridor, tiemposBackoff)

            movil.sesion.convocar(grupo.id, null)
            pasar(40_000)

            assertEquals(listOf(1_000L, 2_000L, 4_000L, 8_000L, 8_000L), abridor.huecos("wss://a").take(5))
        }

    @Test
    fun `el backoff solo vuelve a la base si la conexion aguanto al menos 60 s`() =
        runTest {
            val abridor = AbridorQueCae({ testScheduler.currentTime }, { n -> if (n == 3) 60_000L else 0L })
            val movil = Movil(this, joan, abridor, tiemposBackoff)

            movil.sesion.convocar(grupo.id, null)
            pasar(75_000)

            val huecos = abridor.huecos("wss://a")
            assertEquals(listOf(1_000L, 2_000L, 4_000L, 61_000L, 2_000L), huecos.take(5))
        }

    @Test
    fun `una conexion de menos de 60 s no reinicia el backoff aunque llegara a suscribirse`() =
        runTest {
            val abridor = AbridorQueCae({ testScheduler.currentTime }, { n -> if (n == 3) 59_000L else 0L })
            val movil = Movil(this, joan, abridor, tiemposBackoff)

            movil.sesion.convocar(grupo.id, null)
            pasar(75_000)

            assertEquals(listOf(1_000L, 2_000L, 4_000L, 67_000L), abridor.huecos("wss://a").take(4))
        }

    @Test
    fun `el log identifica el relay por su indice y no por la URL`() =
        runTest {
            val abridor = AbridorQueCae({ testScheduler.currentTime })
            val movil = Movil(this, joan, abridor, tiemposBackoff)

            movil.sesion.convocar(grupo.id, null)
            pasar(2_000)

            val avisos = movil.registro.lineas.filter { it.startsWith("Relay del vivo") }
            assertTrue(avisos.any { it.startsWith("Relay del vivo #0 sin conexión") })
            assertTrue(avisos.any { it.startsWith("Relay del vivo #1 sin conexión") })
            assertTrue("sin URLs en el log: $avisos", avisos.none { it.contains("wss://") })
        }

    @Test
    fun `por defecto el tope del backoff es de 5 min y la conexion estable de 60 s`() {
        assertEquals(300_000L, TiemposVivo().reconexionMaxMs)
        assertEquals(60_000L, TiemposVivo().conexionEstableMs)
    }

    private companion object {
        const val LAT = 39.6
        const val LON = 2.65
        const val ESPERA_MS = 15_000L
        const val PASO_MS = 15L
        const val AVANCE_MS = 1_600L
    }
}
