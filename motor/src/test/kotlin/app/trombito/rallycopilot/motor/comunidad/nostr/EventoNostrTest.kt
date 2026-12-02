package app.trombito.rallycopilot.motor.comunidad.nostr

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EventoNostrTest {
    private val sk = Hex.decodificar("0000000000000000000000000000000000000000000000000000000000000003")
    private val pubkey = "f9308a019258c31049344f85f89d5229b531c845836f99b08601f113bce036f9"
    private val tags = listOf(listOf("d", "abc"), listOf("t", "0011223344556677"), listOf("expiration", "1702592000"))

    // Con todos los escapes de NIP-01: comillas, barra, salto de linea, retorno, tabulador, retroceso, salto de pagina.
    private val contenido = "hola \"mundo\" \\ barra\nlinea\ttab\r é ñ \b \u000C fin"

    // Valores calculados con una implementación independiente (scripts/prueba-relays.mjs, probada contra BIP-340).
    private val serializacionOro =
        "[0,\"$pubkey\",1700000000,30078," +
            "[[\"d\",\"abc\"],[\"t\",\"0011223344556677\"],[\"expiration\",\"1702592000\"]]," +
            "\"hola \\\"mundo\\\" \\\\ barra\\nlinea\\ttab\\r é ñ \\b \\f fin\"]"
    private val idOro = "30e328d9ceb81100f3cdc7429f0371f8f1326da5e500f32e653a43f59632f40d"
    private val firmaOro =
        "40654cf9fd02446bda6193463235b958957c63cdbea71d1892e1fc55bb7e6e4e" +
            "c6bd217610beb98d34a95b5a526873a93cdd958fcc9fc9c1e96b4f0784761965"

    private fun evento(aux: ByteArray = ByteArray(32)) =
        EventoNostr.crear(sk, 1_700_000_000, 30_078, tags, contenido, aux)

    @Test
    fun `la serializacion NIP-01 es la exacta`() {
        assertEquals(serializacionOro, EventoNostr.serializar(pubkey, 1_700_000_000, 30_078, tags, contenido))
    }

    @Test
    fun `el id y la firma coinciden con la implementacion independiente`() {
        val e = evento()
        assertEquals(pubkey, e.pubkey)
        assertEquals(idOro, e.id)
        assertEquals(firmaOro, e.sig)
        assertTrue(e.valido())
    }

    @Test
    fun `el JSON del evento se lee de vuelta igual`() {
        val e = evento()
        val json = e.json()
        val cabecera = """{"id":"$idOro","pubkey":"$pubkey","created_at":1700000000,"kind":30078,"tags":"""
        assertTrue(json.startsWith(cabecera + """[["d","abc"],["t","0011223344556677"]"""))
        assertEquals(e, EventoNostr.desdeJson(json))
        assertTrue(EventoNostr.desdeJson(json).valido())
    }

    @Test
    fun `alterar cualquier campo hace que no valide`() {
        val e = evento()
        assertFalse(e.copy(content = "otro").valido())
        assertFalse(e.copy(createdAt = e.createdAt + 1).valido())
        assertFalse(e.copy(kind = 1).valido())
        assertFalse(e.copy(tags = emptyList()).valido())
        assertFalse(e.copy(sig = e.sig.replaceRange(0, 1, if (e.sig[0] == '0') "1" else "0")).valido())
        assertFalse(e.copy(pubkey = "dff1d77f2a671c5f36183726db2341be58feae1da2deced843240f7b502ba659").valido())
        assertFalse(e.copy(id = "0".repeat(64)).valido())
    }

    @Test
    fun `etiqueta devuelve el primer valor o null`() {
        val e = evento()
        assertEquals("abc", e.etiqueta("d"))
        assertEquals("1702592000", e.etiqueta("expiration"))
        assertNull(e.etiqueta("x"))
    }

    @Test
    fun `desdeJson ignora campos de mas y rechaza lo malformado`() {
        val e = evento()
        val conExtra = e.json().removeSuffix("}") + ""","extra":1}"""
        assertEquals(e, EventoNostr.desdeJson(conExtra))
        assertFailsWith<NostrInvalido> { EventoNostr.desdeJson("no es json") }
        assertFailsWith<NostrInvalido> { EventoNostr.desdeJson("[]") }
        val json = e.json()
        assertFailsWith<NostrInvalido> { EventoNostr.desdeJson(json.replace("\"kind\":30078", "\"kind\":\"30078\"")) }
        assertFailsWith<NostrInvalido> { EventoNostr.desdeJson(json.replace(e.id, "XYZ")) }
        assertFailsWith<NostrInvalido> { EventoNostr.desdeJson(json.replace("\"tags\":[[", "\"tags\":[[1,")) }
        assertFailsWith<NostrInvalido> { EventoNostr.desdeJson(json.replace("\"created_at\":1700000000,", "")) }
    }
}
