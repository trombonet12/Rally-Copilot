package app.trombito.rallycopilot.data.comunidad.nostr

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

/** La sesión con un relay: publicar con OK, leer hasta EOSE, backoff y cierre limpio. */
class ClienteRelayTest {
    private val g = grupo()
    private val relay = RelayFalso()
    private val esperas = mutableListOf<Long>()

    private fun cliente(
        abridor: AbridorRelay = relay,
        intentos: Int = 3,
        plazoMs: Long = 2_000,
    ) = ClienteRelay(abridor, plazoMs, intentos, retardoInicialMs = 1_000, esperar = { esperas += it })

    private fun evento(nombre: String) = g.nostr.evento(texto(nombre), AHORA_INICIAL)

    @Test
    fun `publica, recibe lo almacenado y cierra la conexion`() =
        runBlocking {
            val a = evento("1")
            val b = evento("2")

            val publicado = cliente().sincronizar("wss://x", listOf(a, b), listOf(g.nostr.filtro()))

            assertEquals(setOf(a.id, b.id), publicado.aceptados)
            assertEquals(0, publicado.rechazados)
            assertTrue(publicado.completo)
            assertEquals(setOf(a.id, b.id), publicado.recibidos.map { it.id }.toSet())
            assertEquals(1, relay.cerradas)
        }

    @Test
    fun `un duplicado cuenta como aceptado y un rechazo no es un fallo de conexion`() =
        runBlocking {
            val a = evento("1")
            cliente().sincronizar("wss://x", listOf(a), emptyList())

            val repetido = cliente().sincronizar("wss://x", listOf(a), emptyList())
            assertEquals(setOf(a.id), repetido.aceptados)

            relay.rechazaTodo = true
            val rechazado = cliente().sincronizar("wss://x", listOf(evento("2")), emptyList())
            assertTrue(rechazado.aceptados.isEmpty())
            assertEquals(1, rechazado.rechazados)
            assertTrue(esperas.isEmpty())
        }

    @Test
    fun `sin OK a tiempo el evento cuenta como no entregado`() =
        runBlocking {
            relay.silencioso = true

            val resultado = cliente(plazoMs = 50).sincronizar("wss://x", listOf(evento("1")), listOf(g.nostr.filtro()))

            assertTrue(resultado.aceptados.isEmpty())
            assertEquals(1, resultado.rechazados)
            assertTrue("el REQ se contesta aunque no haya OK", resultado.completo)
        }

    @Test
    fun `reintenta con backoff exponencial y acaba funcionando`() =
        runBlocking {
            var fallos = 2
            val abridor =
                AbridorRelay { url ->
                    if (fallos-- > 0) throw IOException("sin red") else relay.abrir(url)
                }

            val resultado = cliente(abridor).sincronizar("wss://x", listOf(evento("1")), emptyList())

            assertEquals(1, resultado.aceptados.size)
            assertEquals(listOf(1_000L, 2_000L), esperas)
        }

    @Test
    fun `agotados los intentos lanza IOException`() =
        runBlocking {
            relay.caido = true
            try {
                cliente().sincronizar("wss://x", emptyList(), emptyList())
                fail("debía lanzar")
            } catch (e: IOException) {
                assertTrue(e.message.orEmpty().contains("3 intentos"))
            }
            assertEquals(listOf(1_000L, 2_000L), esperas)
        }

    @Test
    fun `si el relay corta a mitad se reintenta y cada conexion se cierra`() =
        runBlocking {
            relay.cierraAlRecibirEvento = true

            try {
                cliente().sincronizar("wss://x", listOf(evento("1")), emptyList())
                fail("debía lanzar")
            } catch (_: IOException) {
                // esperado: tres intentos cortados
            }

            assertEquals(3, relay.conexiones)
            assertEquals(3, relay.cerradas)
        }

    @Test
    fun `ignora la basura del relay y respeta el cierre de la suscripcion`() =
        runBlocking {
            val guion = Channel<String>(Channel.UNLIMITED)

            fun abridor(vararg mensajes: String) =
                AbridorRelay {
                    mensajes.forEach { guion.trySend(it) }
                    object : EnlaceRelay {
                        override suspend fun enviar(texto: String) = Unit

                        override suspend fun recibir(): String? = guion.receive()

                        override fun cerrar() = Unit
                    }
                }

            val ruido = abridor("basura", """["NOTICE","hola"]""", """["AUTH","reto"]""", """["EOSE","rc1"]""")
            val conBasura = cliente(ruido)
            assertTrue(conBasura.sincronizar("wss://x", emptyList(), listOf(g.nostr.filtro())).completo)

            val cerrada = cliente(abridor("""["CLOSED","rc1","restricted: no"]"""))
            val resultado = cerrada.sincronizar("wss://x", emptyList(), listOf(g.nostr.filtro()))
            assertFalse(resultado.completo)
            assertTrue(resultado.recibidos.isEmpty())
        }

    @Test
    fun `sin eventos ni filtros no hace nada en la sesion`() =
        runBlocking {
            val resultado = cliente().sincronizar("wss://x", emptyList(), emptyList())
            assertTrue(resultado.aceptados.isEmpty() && resultado.recibidos.isEmpty())
            assertTrue(resultado.completo)
            assertEquals(0, relay.eventosRecibidos)
        }
}
