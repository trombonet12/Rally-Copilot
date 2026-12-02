package app.trombito.rallycopilot.data.comunidad.nostr

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Base64
import kotlin.concurrent.thread

/**
 * El adaptador de OkHttp contra un servidor WebSocket mínimo en la propia máquina (apretón de manos, una trama de
 * texto de ida y vuelta y cierre), sin dependencias de prueba nuevas.
 */
class AbridorRelayOkHttpTest {
    private val servidor = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
    private val abridor = AbridorRelayOkHttp()

    @After
    fun cerrar() {
        servidor.close()
    }

    private fun servirUnaVez() =
        thread(isDaemon = true) {
            try {
                servidor.accept().use(::atender)
            } catch (_: IOException) {
                // el test ya terminó
            }
        }

    private fun atender(socket: Socket) {
        socket.soTimeout = ESPERA_MS
        val entrada = socket.getInputStream()
        val salida = socket.getOutputStream()
        val cabeceras = leerCabeceras(entrada)
        val patron = Regex("Sec-WebSocket-Key: (.+)", RegexOption.IGNORE_CASE)
        val clave = checkNotNull(patron.find(cabeceras)).groupValues[1]
        val aceptado =
            Base64.getEncoder().encodeToString(
                MessageDigest.getInstance("SHA-1").digest((clave.trim() + GUID).toByteArray()),
            )
        salida.write(
            (
                "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n" +
                    "Sec-WebSocket-Accept: $aceptado\r\n\r\n"
            ).toByteArray(),
        )
        salida.flush()
        val respuesta = "eco:" + leerTramaDeTexto(entrada)
        val bytes = respuesta.toByteArray()
        salida.write(byteArrayOf(0x81.toByte(), bytes.size.toByte()) + bytes)
        salida.write(byteArrayOf(0x88.toByte(), 0x00)) // cierre
        salida.flush()
        runCatching { while (entrada.read() >= 0) Unit } // hasta que el cliente cierre
    }

    private fun leerCabeceras(entrada: InputStream): String {
        val texto = StringBuilder()
        while (!texto.endsWith("\r\n\r\n")) texto.append(entrada.read().also { check(it >= 0) }.toChar())
        return texto.toString()
    }

    /** Una trama de texto del cliente (enmascarada, de menos de 126 bytes). */
    private fun leerTramaDeTexto(entrada: InputStream): String {
        entrada.read() // 0x81
        val largo = entrada.read() and 0x7F
        val mascara = ByteArray(4) { entrada.read().toByte() }
        val datos = ByteArray(largo) { (entrada.read() xor mascara[it % 4].toInt()).toByte() }
        return datos.toString(Charsets.UTF_8)
    }

    @Test
    fun `abre, envia, recibe y ve el cierre del servidor como fin`() =
        runBlocking {
            servirUnaVez()
            withTimeout(ESPERA_MS.toLong()) {
                val enlace = abridor.abrir("ws://127.0.0.1:${servidor.localPort}/")
                enlace.enviar("hola")
                assertEquals("eco:hola", enlace.recibir())
                assertNull("el cierre del servidor termina la recepcion", enlace.recibir())
                enlace.cerrar()
            }
        }

    @Test
    fun `sin servidor la apertura falla con IOException`() =
        runBlocking {
            val puerto = servidor.localPort
            servidor.close()
            try {
                withTimeout(ESPERA_MS.toLong()) { abridor.abrir("ws://127.0.0.1:$puerto/") }
                fail("debía lanzar")
            } catch (_: IOException) {
                // esperado
            }
        }

    @Test
    fun `una URL ilegible falla con IOException`() =
        runBlocking {
            try {
                abridor.abrir("esto no es una url")
                fail("debía lanzar")
            } catch (_: IOException) {
                // esperado
            }
        }

    private companion object {
        const val ESPERA_MS = 10_000
        const val GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
    }
}
