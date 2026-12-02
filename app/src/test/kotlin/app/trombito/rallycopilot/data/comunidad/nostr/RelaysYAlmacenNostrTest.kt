package app.trombito.rallycopilot.data.comunidad.nostr

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** La lista de relays (por defecto y la de los datos) y el almacén de lo ya entregado. */
@RunWith(RobolectricTestRunner::class)
class RelaysYAlmacenNostrTest {
    @get:Rule
    val carpeta = TemporaryFolder()

    @Test
    fun `lee el objeto con relays o una lista simple, solo wss y sin repetidos`() {
        assertEquals(
            listOf("wss://relay.primal.net", "wss://nos.lol"),
            RelaysNostr.leer("""{"v":1,"relays":["wss://Relay.Primal.net/","wss://nos.lol","wss://nos.lol"]}"""),
        )
        assertEquals(
            listOf("wss://a.org", "wss://b.org:8443/ws"),
            RelaysNostr.leer("""["wss://a.org","wss://b.org:8443/ws"]"""),
        )
    }

    @Test
    fun `descarta lo que no es wss con host y limita a tres`() {
        assertEquals(
            listOf("wss://ok.org"),
            RelaysNostr.leer(
                """["ws://claro.org","https://web.org","wss://usuario:clave@malo.org","wss://q.org/?x=1",""" +
                    """"wss://","basura",7,"wss://ok.org"]""",
            ),
        )
        assertEquals(
            listOf("wss://a.org", "wss://b.org", "wss://c.org"),
            RelaysNostr.leer("""["wss://a.org","wss://b.org","wss://c.org","wss://d.org"]"""),
        )
    }

    @Test
    fun `un JSON malo o sin relays validos da null`() {
        assertNull(RelaysNostr.leer("no es json"))
        assertNull(RelaysNostr.leer("{}"))
        assertNull(RelaysNostr.leer("""{"relays":[]}"""))
        assertNull(RelaysNostr.leer("""{"relays":["ws://claro.org"]}"""))
    }

    @Test
    fun `la fuente usa relays-json si vale y si no la lista por defecto`() =
        runBlocking {
            val archivo = File(carpeta.root, "mapa/relays.json")
            val fuente = FuenteRelaysArchivo(archivo, Dispatchers.Unconfined)
            assertEquals("sin archivo", RelaysNostr.POR_DEFECTO, fuente.urls())

            archivo.parentFile?.mkdirs()
            archivo.writeText("""{"v":1,"relays":["wss://propio.example"]}""")
            assertEquals(listOf("wss://propio.example"), fuente.urls())

            archivo.writeText("{ ilegible")
            assertEquals("archivo malo", RelaysNostr.POR_DEFECTO, fuente.urls())

            archivo.writeText("""{"relays":["ws://claro.org"]}""")
            assertEquals("sin relays validos", RelaysNostr.POR_DEFECTO, fuente.urls())
        }

    @Test
    fun `la lista por defecto son los tres relays que aceptaron la prueba`() {
        assertEquals(
            listOf("wss://relay.primal.net", "wss://relay.nostr.net", "wss://nos.lol"),
            RelaysNostr.POR_DEFECTO,
        )
        val comoJson = RelaysNostr.POR_DEFECTO.joinToString(",", "[", "]") { "\"$it\"" }
        assertEquals(RelaysNostr.POR_DEFECTO, RelaysNostr.leer(comoJson))
    }

    @Test
    fun `el almacen recuerda lo publicado y lo visto por relay y grupo`() {
        val contexto = ApplicationProvider.getApplicationContext<Context>()
        val almacen = AlmacenNostrPreferencias(contexto)
        assertEquals(emptyMap<String, Long>(), almacen.publicados("wss://a", "g1"))
        assertNull(almacen.visto("wss://a", "g1"))

        almacen.marcarPublicados("wss://a", "g1", mapOf("d-1_x" to 100L, "d2" to 200L))
        almacen.marcarPublicados("wss://a", "g1", mapOf("d2" to 300L))
        almacen.guardarVisto("wss://a", "g1", 555L)

        assertEquals(mapOf("d-1_x" to 100L, "d2" to 300L), almacen.publicados("wss://a", "g1"))
        assertEquals(555L, almacen.visto("wss://a", "g1"))
        assertEquals(emptyMap<String, Long>(), almacen.publicados("wss://b", "g1"))
        assertEquals(emptyMap<String, Long>(), almacen.publicados("wss://a", "g2"))
        assertNull(almacen.visto("wss://b", "g1"))
        assertEquals("persiste entre instancias", 555L, AlmacenNostrPreferencias(contexto).visto("wss://a", "g1"))
    }
}
