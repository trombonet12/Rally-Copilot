package app.trombito.rallycopilot.data.comunidad.wifi

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

class ProtocoloWifiTest {
    /** Copia en [grabado] todo lo que pasa por [destino]. */
    private class Grabador(
        private val destino: OutputStream,
        private val grabado: ByteArrayOutputStream,
    ) : OutputStream() {
        override fun write(b: Int) {
            synchronized(grabado) { grabado.write(b) }
            destino.write(b)
        }

        override fun write(
            b: ByteArray,
            off: Int,
            len: Int,
        ) {
            synchronized(grabado) { grabado.write(b, off, len) }
            destino.write(b, off, len)
        }

        override fun flush() = destino.flush()
    }

    private class Par(
        val servidor: Result<ResultadoSesionWifi>,
        val cliente: Result<ResultadoSesionWifi>,
        val trafico: String,
    )

    /** Un servidor y un cliente reales sobre TCP local; [Par.trafico] es todo lo que viajó, en los dos sentidos. */
    private fun sesion(
        servidor: ProtocoloWifi,
        cliente: ProtocoloWifi,
    ): Par =
        runBlocking {
            val lo = InetAddress.getLoopbackAddress()
            val grabado = ByteArrayOutputStream()
            ServerSocket(0, 1, lo).use { escuchando ->
                val s =
                    async(Dispatchers.IO) {
                        runCatching {
                            escuchando.accept().use {
                                it.soTimeout = ESPERA_MS
                                servidor.comoServidor(it.getInputStream(), Grabador(it.getOutputStream(), grabado))
                            }
                        }
                    }
                val c =
                    async(Dispatchers.IO) {
                        runCatching {
                            Socket(lo, escuchando.localPort).use {
                                it.soTimeout = ESPERA_MS
                                cliente.comoCliente(it.getInputStream(), Grabador(it.getOutputStream(), grabado))
                            }
                        }
                    }
                val resultadoServidor = s.await()
                val resultadoCliente = c.await()
                Par(resultadoServidor, resultadoCliente, synchronized(grabado) { grabado.toString(Charsets.UTF_8) })
            }
        }

    private fun protocolo(
        fuente: FuenteFalsa,
        id: String = "",
        maxLinea: Int = LimitesWifi.MAX_LINEA_BYTES,
    ) = ProtocoloWifi(fuente, id, maxLinea = maxLinea)

    @Test
    fun `dos moviles del mismo grupo intercambian lo que le falta a cada uno`() {
        val a = FuenteFalsa(listOf(grupoDePrueba(GRUPO_A)), mapOf(GRUPO_A to setOf(mensaje("1"), mensaje("2"))))
        val b = FuenteFalsa(listOf(grupoDePrueba(GRUPO_A)), mapOf(GRUPO_A to setOf(mensaje("2"), mensaje("3"))))

        val par = sesion(protocolo(a), protocolo(b, "aaaaaaaaaaaaaaaa"))

        val esperado = setOf(mensaje("1"), mensaje("2"), mensaje("3"))
        assertEquals(esperado, a.mensajesDe(GRUPO_A))
        assertEquals(esperado, b.mensajesDe(GRUPO_A))
        assertEquals(ResultadoSesionWifi("aaaaaaaaaaaaaaaa", 1, 1, 0), par.servidor.getOrThrow())
        assertEquals(1, par.cliente.getOrThrow().grupos)
        assertEquals(1, par.cliente.getOrThrow().nuevos)
    }

    @Test
    fun `grupos distintos no se reconocen ni intercambian nada`() {
        val a = FuenteFalsa(listOf(grupoDePrueba(GRUPO_A)), mapOf(GRUPO_A to setOf(mensaje("1"))))
        val b = FuenteFalsa(listOf(grupoDePrueba(GRUPO_B)), mapOf(GRUPO_B to setOf(mensaje("9"))))

        val par = sesion(protocolo(a), protocolo(b))

        assertEquals(0, par.servidor.getOrThrow().grupos)
        assertEquals(0, par.cliente.getOrThrow().grupos)
        assertEquals(setOf(mensaje("1")), a.mensajesDe(GRUPO_A))
        assertEquals(setOf(mensaje("9")), b.mensajesDe(GRUPO_B))
        assertEquals(0, a.importaciones + b.importaciones)
    }

    @Test
    fun `mismo id de grupo con otra clave no se reconoce`() {
        val a = FuenteFalsa(listOf(grupoDePrueba(GRUPO_A, semilla = 1)), mapOf(GRUPO_A to setOf(mensaje("1"))))
        val b = FuenteFalsa(listOf(grupoDePrueba(GRUPO_A, semilla = 2)), mapOf(GRUPO_A to setOf(mensaje("2"))))

        val par = sesion(protocolo(a), protocolo(b))

        assertEquals(0, par.servidor.getOrThrow().grupos)
        assertEquals(setOf(mensaje("1")), a.mensajesDe(GRUPO_A))
        assertEquals(setOf(mensaje("2")), b.mensajesDe(GRUPO_A))
    }

    @Test
    fun `con varios grupos solo se sincronizan los comunes`() {
        val a =
            FuenteFalsa(
                listOf(grupoDePrueba(GRUPO_A), grupoDePrueba(GRUPO_B, 5)),
                mapOf(GRUPO_A to setOf(mensaje("a1")), GRUPO_B to setOf(mensaje("b1"))),
            )
        val b = FuenteFalsa(listOf(grupoDePrueba(GRUPO_B, 5)), mapOf(GRUPO_B to setOf(mensaje("b2"))))

        val par = sesion(protocolo(a), protocolo(b))

        assertEquals(1, par.servidor.getOrThrow().grupos)
        assertEquals(setOf(mensaje("b1"), mensaje("b2")), a.mensajesDe(GRUPO_B))
        assertEquals(setOf(mensaje("b1"), mensaje("b2")), b.mensajesDe(GRUPO_B))
        assertEquals(setOf(mensaje("a1")), a.mensajesDe(GRUPO_A))
        assertTrue(b.mensajesDe(GRUPO_A).isEmpty())
    }

    @Test
    fun `por el cable no viaja el id del grupo`() {
        val a = FuenteFalsa(listOf(grupoDePrueba(GRUPO_A)), mapOf(GRUPO_A to setOf(mensaje("1"))))
        val b = FuenteFalsa(listOf(grupoDePrueba(GRUPO_A)), mapOf(GRUPO_A to setOf(mensaje("2"))))

        val par = sesion(protocolo(a), protocolo(b))

        assertFalse("el id viajó en claro", par.trafico.contains(GRUPO_A))
        assertTrue(par.trafico.contains(mensaje("1")) && par.trafico.contains(mensaje("2")))
    }

    @Test
    fun `un paquete grande se trocea y llega entero`() {
        val muchos = (1..300).map { mensaje("x$it" + "y".repeat(100)) }.toSet()
        val a = FuenteFalsa(listOf(grupoDePrueba(GRUPO_A)), mapOf(GRUPO_A to muchos))
        val b = FuenteFalsa(listOf(grupoDePrueba(GRUPO_A)))

        sesion(protocolo(a, maxLinea = 4096), protocolo(b, maxLinea = 4096)).servidor.getOrThrow()

        assertEquals(muchos, b.mensajesDe(GRUPO_A))
    }

    @Test
    fun `un mensaje que no cabe en una linea se rechaza y no se importa nada`() {
        val gigante = mensaje("g" + "z".repeat(3000))
        val emisor = FuenteFalsa(listOf(grupoDePrueba(GRUPO_A)), mapOf(GRUPO_A to setOf(gigante)))
        val receptor = FuenteFalsa(listOf(grupoDePrueba(GRUPO_A)))

        // El receptor solo admite líneas de 2 KB; el emisor cree que su límite es mayor.
        val par = sesion(protocolo(receptor, maxLinea = 2048), protocolo(emisor, maxLinea = 64 * 1024))

        assertTrue(par.servidor.exceptionOrNull() is ErrorProtocoloWifi)
        assertEquals(0, receptor.importaciones)
        assertTrue(receptor.mensajesDe(GRUPO_A).isEmpty())
    }

    @Test
    fun `una linea gigante sin salto se corta en el limite`() {
        val basura = ByteArray(LimitesWifi.MAX_LINEA_BYTES + 10) { 'a'.code.toByte() }
        val fuente = FuenteFalsa(listOf(grupoDePrueba(GRUPO_A)))

        val fallo =
            runCatching {
                runBlocking { protocolo(fuente).comoServidor(ByteArrayInputStream(basura), ByteArrayOutputStream()) }
            }.exceptionOrNull()

        assertTrue(fallo is ErrorProtocoloWifi)
    }

    @Test
    fun `una sesion que supera el total se rechaza aunque cada linea sea pequena`() {
        val grande = (1..400).map { mensaje("x$it" + "y".repeat(100)) }.toSet()
        val a = FuenteFalsa(listOf(grupoDePrueba(GRUPO_A)), mapOf(GRUPO_A to grande))
        val b = FuenteFalsa(listOf(grupoDePrueba(GRUPO_A)))

        val par =
            sesion(
                ProtocoloWifi(b, maxLinea = 4096, maxTotal = 10_000),
                ProtocoloWifi(a, maxLinea = 4096),
            )

        assertTrue(par.servidor.exceptionOrNull() is ErrorProtocoloWifi)
        assertEquals(0, b.importaciones)
    }

    @Test
    fun `un hola con json roto o de otra version se rechaza`() {
        val fuente = FuenteFalsa(listOf(grupoDePrueba(GRUPO_A)))
        val rotos = ByteArrayInputStream("esto no es json\n".toByteArray())
        val holaNuevo = "{\"t\":\"hola\",\"v\":2,\"nonce\":\"AAAAAAAAAAAAAAAAAAAAAA\"}\n"
        val otraVersion = ByteArrayInputStream(holaNuevo.toByteArray())

        val roto = runCatching { runBlocking { protocolo(fuente).comoServidor(rotos, ByteArrayOutputStream()) } }
        val version =
            runCatching { runBlocking { protocolo(fuente).comoCliente(otraVersion, ByteArrayOutputStream()) } }

        assertTrue(roto.exceptionOrNull() is ErrorProtocoloWifi)
        assertTrue(version.exceptionOrNull() is ErrorProtocoloWifi)
    }

    private companion object {
        const val ESPERA_MS = 5_000
    }
}
