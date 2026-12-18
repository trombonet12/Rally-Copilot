package app.trombito.rallycopilot.data.repeticion.corredor

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.net.InetSocketAddress

/** Servidor falso en el JDK: una redirección 302 y un «asset» con rangos, como las releases de GitHub. */
class FuenteBytesHttpTest {
    @get:Rule
    val carpeta = TemporaryFolder()

    private val contenido = ByteArray(10_000) { (it * 7 % 251).toByte() }
    private lateinit var servidor: HttpServer
    private val rangosPedidos = ArrayList<String>()
    private var fallosPrevios = 0
    private var admiteRangos = true
    private var base = ""

    @Before
    fun arrancar() {
        servidor = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        servidor.createContext("/release/archivo.pmtiles") { ex ->
            ex.responseHeaders.add("Location", "/cdn/archivo.pmtiles")
            ex.sendResponseHeaders(302, -1)
            ex.close()
        }
        servidor.createContext("/cdn/archivo.pmtiles") { ex ->
            val rango = ex.requestHeaders.getFirst("Range")
            rangosPedidos += rango.orEmpty()
            if (fallosPrevios > 0) {
                fallosPrevios--
                ex.sendResponseHeaders(503, -1)
            } else if (!admiteRangos || rango == null) {
                ex.sendResponseHeaders(200, contenido.size.toLong())
                ex.responseBody.write(contenido)
            } else {
                val (a, b) = rango.removePrefix("bytes=").split("-").map { it.toInt() }
                if (a >= contenido.size) {
                    ex.sendResponseHeaders(416, -1)
                } else {
                    val trozo = contenido.copyOfRange(a, minOf(b + 1, contenido.size))
                    ex.sendResponseHeaders(206, trozo.size.toLong())
                    ex.responseBody.write(trozo)
                }
            }
            ex.close()
        }
        servidor.start()
        base = "http://127.0.0.1:${servidor.address.port}"
    }

    @After
    fun parar() = servidor.stop(0)

    private fun abridor() =
        AbridorRangoHttp("Prueba/1", hostPermitido = { true }, timeoutMs = 2_000, exigirHttps = false)

    private fun fuente(
        cache: CacheRangos = CacheRangos(carpeta.newFolder(), 1_000_000L),
        reintentos: Int = 2,
    ) = FuenteBytesHttp("$base/release/archivo.pmtiles", abridor(), cache, reintentos)

    @Test
    fun `sigue la redireccion y devuelve exactamente el rango pedido`() {
        val bytes = fuente().leer(1_000, 200)
        assertArrayEquals(contenido.copyOfRange(1_000, 1_200), bytes)
        assertEquals(listOf("bytes=1000-1199"), rangosPedidos)
    }

    @Test
    fun `lo ya leido sale de la cache sin volver a la red`() {
        val f = fuente()
        f.leer(0, 127)
        f.leer(0, 127)
        assertEquals(1, rangosPedidos.size)
    }

    @Test
    fun `la cache sobrevive a una fuente nueva y sirve sin servidor`() {
        val cache = CacheRangos(carpeta.newFolder(), 1_000_000L)
        fuente(cache).leer(500, 100)
        servidor.stop(0)
        assertArrayEquals(contenido.copyOfRange(500, 600), fuente(cache).leer(500, 100))
    }

    @Test
    fun `reintenta ante un 503 y acaba dando los bytes`() {
        fallosPrevios = 2
        assertArrayEquals(contenido.copyOfRange(0, 50), fuente().leer(0, 50))
        assertEquals(3, rangosPedidos.size)
    }

    @Test
    fun `si el servidor sigue fallando lanza IOException`() {
        fallosPrevios = 10
        try {
            fuente(reintentos = 1).leer(0, 50)
            fail("debía fallar")
        } catch (e: IOException) {
            assertTrue(e.message.orEmpty().contains("503"))
        }
        assertEquals(2, rangosPedidos.size)
    }

    @Test
    fun `un servidor sin rangos se detecta y no se reintenta`() {
        admiteRangos = false
        try {
            fuente().leer(0, 50)
            fail("debía fallar")
        } catch (e: RespuestaInutilException) {
            assertTrue(e.message.orEmpty().contains("HTTP 200"))
        }
        assertEquals(1, rangosPedidos.size)
    }

    @Test
    fun `leer pasado el final da menos bytes sin error`() {
        val f = fuente()
        assertEquals(0, f.leer(20_000, 100).size)
        assertEquals(100, f.leer(9_900, 500).size)
    }

    @Test
    fun `la cache se acota al limite y borra lo menos reciente`() {
        val cache = CacheRangos(carpeta.newFolder(), 1_000L)
        val f = fuente(cache)
        repeat(5) { f.leer(it * 400L, 400) }
        assertTrue("ocupa ${cache.bytes()}", cache.bytes() <= 1_000L)
        // Lo último pedido sigue en la cache; lo primero ya no.
        assertTrue(cache.obtener("$base/release/archivo.pmtiles", 1_600, 400) != null)
        assertTrue(cache.obtener("$base/release/archivo.pmtiles", 0, 400) == null)
    }

    @Test
    fun `un rango mayor que el limite no se guarda`() {
        val cache = CacheRangos(carpeta.newFolder(), 100L)
        fuente(cache).leer(0, 400)
        assertEquals(0L, cache.bytes())
    }

    @Test
    fun `el abridor real rechaza http y hosts ajenos`() {
        val real = AbridorRangoHttp("Prueba/1")
        try {
            real.pedir("http://github.com/x", 0, 10)
            fail("http debía rechazarse")
        } catch (e: IOException) {
            assertTrue(e.message.orEmpty().contains("no permitido"))
        }
        try {
            real.pedir("https://ejemplo.org/x", 0, 10)
            fail("host ajeno debía rechazarse")
        } catch (e: IOException) {
            assertTrue(e.message.orEmpty().contains("no permitido"))
        }
    }
}
