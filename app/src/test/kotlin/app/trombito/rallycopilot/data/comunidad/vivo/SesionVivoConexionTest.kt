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

    private inner class Movil(
        escena: TestScope,
        yo: Miembro,
        abridor: AbridorRelay,
    ) {
        private val ambito = escena.backgroundScope
        val ubicacion = UbicacionFalsa()
        val sesion =
            SesionVivoNostr(
                repositorio = FalsoRepositorioComunidad(EstadoComunidad(true, yo), listOf(grupo)),
                ubicacion = ubicacion,
                estadoNavegacion = { MutableStateFlow<EstadoNavegacion>(EstadoNavegacion.Libre(0, 0.0)) },
                relays = FuenteRelays { listOf("wss://a", "wss://b") },
                abridor = abridor,
                registro = RegistroEnMemoria(),
                ambito = ambito,
                tiempos = tiempos,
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

    private companion object {
        const val LAT = 39.6
        const val LON = 2.65
        const val ESPERA_MS = 15_000L
        const val PASO_MS = 15L
        const val AVANCE_MS = 1_600L
    }
}
