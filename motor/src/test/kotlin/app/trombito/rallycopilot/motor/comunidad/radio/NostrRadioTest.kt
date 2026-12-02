package app.trombito.rallycopilot.motor.comunidad.radio

import app.trombito.rallycopilot.motor.comunidad.nostr.NostrDeGrupo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NostrRadioTest {
    private val clave = ByteArray(32) { (it * 3).toByte() }
    private val otraClave = ByteArray(32) { (it * 5 + 1).toByte() }
    private val radio = NostrRadio(clave)
    private val nota = NotaRadio(SESION_RADIO, miembroDePrueba(), 3_000, audioDePrueba(500))
    private val contenido = CifradoRadio(clave).cifrar(nota)
    private val ahoraS = 1_700_000_000L

    @Test
    fun `la identidad Nostr es la misma que la del grupo y el kind es el efimero de la radio`() {
        assertEquals(NostrDeGrupo(clave).clavePublica, radio.clavePublica)
        assertEquals(21_778, NostrRadio.KIND)
        assertEquals(NostrDeGrupo.KIND_VIVO + 1, NostrRadio.KIND)
        assertTrue(NostrRadio.KIND in 20_000..29_999, "efimero: el relay no lo guarda")
    }

    @Test
    fun `el tema de la radio son 16 hex propios, distintos del del grupo y del de la sesion en vivo`() {
        val grupo = NostrDeGrupo(clave)
        assertTrue(Regex("[0-9a-f]{16}").matches(radio.tema))
        assertNotEquals(grupo.tema, radio.tema)
        assertNotEquals(grupo.temaVivo, radio.tema)
        assertNotEquals(NostrRadio(otraClave).tema, radio.tema)
        assertEquals(radio.tema, NostrRadio(clave).tema)
    }

    @Test
    fun `el evento es valido, efimero, sin d ni expiration y con la etiqueta t de la radio`() {
        val evento = radio.evento(contenido, ahoraS)
        assertTrue(evento.valido())
        assertEquals(NostrRadio.KIND, evento.kind)
        assertEquals(radio.clavePublica, evento.pubkey)
        assertEquals(ahoraS, evento.createdAt)
        assertEquals(listOf(listOf("t", radio.tema)), evento.tags)
        assertEquals(contenido, evento.content)
    }

    @Test
    fun `el filtro pide solo la radio del grupo desde un instante y deja pasar sus eventos`() {
        val evento = radio.evento(contenido, ahoraS)
        val filtro = radio.filtro(ahoraS - 10)
        assertEquals(listOf(NostrRadio.KIND), filtro.kinds)
        assertEquals(listOf(radio.clavePublica), filtro.authors)
        assertEquals(mapOf("t" to listOf(radio.tema)), filtro.etiquetas)
        assertEquals(ahoraS - 10, filtro.since)
        assertTrue(filtro.coincide(evento))
        assertFalse(radio.filtro(ahoraS + 1).coincide(evento))
        assertFalse(NostrRadio(otraClave).filtro().coincide(evento))
    }

    @Test
    fun `solo se acepta el contenido de eventos de esta radio, de tamano admitido y base64url`() {
        val evento = radio.evento(contenido, ahoraS)
        assertEquals(contenido, radio.contenido(evento))
        assertEquals(contenido, radio.contenido(evento, verificarFirma = true))
        // Otro grupo, otro kind y otra etiqueta no valen.
        assertNull(NostrRadio(otraClave).contenido(evento))
        assertNull(radio.contenido(evento.copy(kind = NostrDeGrupo.KIND_VIVO)))
        assertNull(radio.contenido(evento.copy(tags = listOf(listOf("t", NostrDeGrupo(clave).temaVivo)))))
        assertNull(radio.contenido(evento.copy(tags = emptyList())))
        // Contenido vacío o con caracteres que no son base64url.
        assertNull(radio.contenido(evento.copy(content = "")))
        assertNull(radio.contenido(evento.copy(content = "no es base64url!")))
        // Firma manipulada: solo se nota si se pide verificarla.
        val corrupto = evento.copy(content = contenido.dropLast(1) + if (contenido.last() == 'A') "B" else "A")
        assertEquals(corrupto.content, radio.contenido(corrupto))
        assertNull(radio.contenido(corrupto, verificarFirma = true))
    }

    @Test
    fun `mas de 60 KiB no se publica ni se acepta`() {
        val grande = "A".repeat(LimitesRadio.MAX_CONTENIDO_BYTES + 1)
        assertFailsWith<IllegalArgumentException> { radio.evento(grande, ahoraS) }
        val justo = "A".repeat(LimitesRadio.MAX_CONTENIDO_BYTES)
        val evento = radio.evento(justo, ahoraS)
        assertEquals(justo, radio.contenido(evento))
        assertNull(radio.contenido(evento.copy(content = grande)))
    }

    @Test
    fun `la clave del grupo tiene que medir 32 bytes`() {
        assertFailsWith<IllegalArgumentException> { NostrRadio(ByteArray(31)) }
    }
}
