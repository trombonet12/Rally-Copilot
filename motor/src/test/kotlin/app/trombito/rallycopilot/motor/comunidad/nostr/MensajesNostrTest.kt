package app.trombito.rallycopilot.motor.comunidad.nostr

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MensajesNostrTest {
    private val sk = Hex.decodificar("b7e151628aed2a6abf7158809cf4f3c762e7160f38b4da56a784d9045190cfef")

    private fun evento(
        creadoEn: Long = 1_700_000_000,
        kind: Int = 30_078,
        etiquetas: List<List<String>> = listOf(listOf("d", "x"), listOf("t", "tema1")),
    ) = EventoNostr.crear(sk, creadoEn, kind, etiquetas, "contenido")

    @Test
    fun `el filtro se serializa con las claves de NIP-01 en orden`() {
        val filtro =
            FiltroNostr(
                ids = listOf("ab"),
                authors = listOf("cd"),
                kinds = listOf(30_078, 1),
                etiquetas = mapOf("t" to listOf("a", "b")),
                since = 10,
                until = 20,
                limit = 5,
            )
        assertEquals(
            """{"ids":["ab"],"authors":["cd"],"kinds":[30078,1],"#t":["a","b"],"since":10,"until":20,"limit":5}""",
            filtro.json(),
        )
        assertEquals("{}", FiltroNostr().json())
    }

    @Test
    fun `el filtro coincide solo si cumple todas las condiciones`() {
        val e = evento()
        val base =
            FiltroNostr(authors = listOf(e.pubkey), kinds = listOf(30_078), etiquetas = mapOf("t" to listOf("tema1")))
        assertTrue(base.coincide(e))
        assertTrue(base.copy(authors = listOf(e.pubkey.take(8))).coincide(e), "prefijo de autor")
        assertTrue(base.copy(ids = listOf(e.id.take(6))).coincide(e), "prefijo de id")
        assertFalse(base.copy(kinds = listOf(1)).coincide(e))
        assertFalse(base.copy(etiquetas = mapOf("t" to listOf("otro"))).coincide(e))
        assertFalse(base.copy(etiquetas = mapOf("p" to listOf("tema1"))).coincide(e))
        assertFalse(base.copy(authors = listOf("00")).coincide(e))
        assertTrue(base.copy(since = e.createdAt, until = e.createdAt).coincide(e))
        assertFalse(base.copy(since = e.createdAt + 1).coincide(e))
        assertFalse(base.copy(until = e.createdAt - 1).coincide(e))
    }

    @Test
    fun `los mensajes del cliente se escriben y se leen de vuelta`() {
        val e = evento()
        val filtros =
            listOf(FiltroNostr(kinds = listOf(1)), FiltroNostr(etiquetas = mapOf("t" to listOf("z")), since = 3))
        val mensajes =
            listOf(
                MensajeCliente.Publicar(e),
                MensajeCliente.Suscribir("sub-1", filtros),
                MensajeCliente.Cerrar("sub-1"),
            )
        for (m in mensajes) assertEquals(m, MensajeCliente.leer(m.json()), m.json())
        assertEquals("""["CLOSE","sub-1"]""", MensajeCliente.Cerrar("sub-1").json())
        assertEquals("""["REQ","s",{"kinds":[1]}]""", MensajeCliente.Suscribir("s", filtros.take(1)).json())
        assertEquals("""["EVENT",${e.json()}]""", MensajeCliente.Publicar(e).json())
    }

    @Test
    fun `los mensajes del relay se leen`() {
        val e = evento()
        assertEquals(MensajeRelay.Evento("s", e), MensajeRelay.leer("""["EVENT","s",${e.json()}]"""))
        assertEquals(MensajeRelay.Respuesta(e.id, true, ""), MensajeRelay.leer("""["OK","${e.id}",true,""]"""))
        assertEquals(
            MensajeRelay.Respuesta(e.id, false, "blocked: no"),
            MensajeRelay.leer("""["OK","${e.id}",false,"blocked: no"]"""),
        )
        assertEquals(MensajeRelay.Respuesta(e.id, true, ""), MensajeRelay.leer("""["OK","${e.id}",true]"""))
        assertEquals(MensajeRelay.FinAlmacenados("s"), MensajeRelay.leer("""["EOSE","s"]"""))
        assertEquals(MensajeRelay.Aviso("hola"), MensajeRelay.leer("""["NOTICE","hola"]"""))
        assertEquals(
            MensajeRelay.Cerrada("s", "restricted: x"),
            MensajeRelay.leer("""["CLOSED","s","restricted: x"]"""),
        )
        assertEquals(MensajeRelay.Desconocido("AUTH"), MensajeRelay.leer("""["AUTH","reto"]"""))
    }

    @Test
    fun `los mensajes del relay se escriben y se leen de vuelta`() {
        val e = evento()
        val mensajes =
            listOf(
                MensajeRelay.Evento("s", e),
                MensajeRelay.Respuesta(e.id, false, "rate-limited: \"calma\""),
                MensajeRelay.FinAlmacenados("s"),
                MensajeRelay.Aviso("a\nb"),
                MensajeRelay.Cerrada("s", "motivo"),
            )
        for (m in mensajes) assertEquals(m, MensajeRelay.leer(m.json()), m.json())
    }

    @Test
    fun `lo malformado del relay se rechaza`() {
        assertFailsWith<NostrInvalido> { MensajeRelay.leer("basura") }
        assertFailsWith<NostrInvalido> { MensajeRelay.leer("{}") }
        assertFailsWith<NostrInvalido> { MensajeRelay.leer("[]") }
        assertFailsWith<NostrInvalido> { MensajeRelay.leer("""["EVENT","s"]""") }
        assertFailsWith<NostrInvalido> { MensajeRelay.leer("""["EVENT","s",{"id":"x"}]""") }
        assertFailsWith<NostrInvalido> { MensajeRelay.leer("""["OK","id","si",""]""") }
        assertFailsWith<NostrInvalido> { MensajeRelay.leer("""["EOSE"]""") }
        assertFailsWith<NostrInvalido> { MensajeCliente.leer("""["FOO"]""") }
        assertFailsWith<NostrInvalido> { MensajeCliente.leer("""["REQ","s",5]""") }
    }
}
