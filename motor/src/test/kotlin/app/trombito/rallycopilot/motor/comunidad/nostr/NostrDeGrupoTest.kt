package app.trombito.rallycopilot.motor.comunidad.nostr

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NostrDeGrupoTest {
    private val clave = ByteArray(32) { it.toByte() }
    private val otraClave = ByteArray(32) { (it + 1).toByte() }
    private val contenido = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"
    private val ahora = 1_700_000_000L

    // Calculados con Node (HKDF/HMAC de node:crypto y scripts/prueba-relays.mjs): implementación independiente.
    private val publicaOro = "043769d3758facf8199f7c290f16cb1a6ccdb9b0a4c207d5bb4832f9e3dcbbe5"
    private val temaOro = "ec6df9b438e85f70"
    private val dOro = "zoEV6Q0hbbSfLHjZWdfjYelkiIcVy7CWZgr0FB9QZH4"

    @Test
    fun `la identidad, el tema y la etiqueta d coinciden con la implementacion independiente`() {
        val g = NostrDeGrupo(clave)
        assertEquals(publicaOro, g.clavePublica)
        assertEquals(temaOro, g.tema)
        assertEquals(dOro, g.etiquetaD(contenido))
    }

    @Test
    fun `cada grupo tiene su identidad y su tema`() {
        val a = NostrDeGrupo(clave)
        val b = NostrDeGrupo(otraClave)
        assertNotEquals(a.clavePublica, b.clavePublica)
        assertNotEquals(a.tema, b.tema)
        assertEquals(16, a.tema.length)
        assertEquals(a.clavePublica, NostrDeGrupo(clave.copyOf()).clavePublica)
    }

    @Test
    fun `el evento lleva kind, etiquetas d t y expiration a 30 dias, y su firma valida`() {
        val g = NostrDeGrupo(clave)
        val e = g.evento(contenido, ahora)
        assertEquals(30_078, e.kind)
        assertEquals(publicaOro, e.pubkey)
        assertEquals(contenido, e.content)
        assertEquals(
            listOf(listOf("d", dOro), listOf("t", temaOro), listOf("expiration", (ahora + 30 * 24 * 3600).toString())),
            e.tags,
        )
        assertEquals(ahora, e.createdAt)
        assertTrue(e.valido())
        assertEquals(contenido, g.contenido(e, ahora))
    }

    @Test
    fun `el filtro pide solo los eventos del grupo`() {
        val g = NostrDeGrupo(clave)
        val f = g.filtro(desde = 123, limite = 50)
        assertEquals(
            """{"authors":["$publicaOro"],"kinds":[30078],"#t":["$temaOro"],"since":123,"limit":50}""",
            f.json(),
        )
        val e = g.evento(contenido, ahora)
        assertTrue(f.copy(since = ahora).coincide(e))
        assertFalse(NostrDeGrupo(otraClave).filtro().coincide(e))
        assertEquals(null, g.filtro().since)
    }

    @Test
    fun `un evento de otro grupo o alterado no se acepta`() {
        val g = NostrDeGrupo(clave)
        val e = g.evento(contenido, ahora)
        assertNull(NostrDeGrupo(otraClave).contenido(e, ahora), "otro grupo")
        assertNull(g.contenido(e.copy(content = "$contenido-"), ahora), "contenido alterado: d y firma ya no valen")
        assertNull(g.contenido(e.copy(kind = 1), ahora), "kind")
        assertNull(g.contenido(e.copy(tags = e.tags.filter { it[0] != "t" }), ahora), "sin tema")
        assertNull(g.contenido(e.copy(tags = e.tags.filter { it[0] != "d" }), ahora), "sin d")
        assertNull(g.contenido(e.copy(content = ""), ahora), "vacio")
        assertNull(g.contenido(e.copy(sig = "0".repeat(128)), ahora), "firma")
    }

    @Test
    fun `sin verificar la firma solo falla lo estructural`() {
        val g = NostrDeGrupo(clave)
        val e = g.evento(contenido, ahora)
        val mala = e.copy(sig = "0".repeat(128))
        assertNull(g.contenido(mala, ahora))
        assertEquals(contenido, g.contenido(mala, ahora, verificarFirma = false))
    }

    @Test
    fun `un evento caducado no se acepta`() {
        val g = NostrDeGrupo(clave)
        val e = g.evento(contenido, ahora)
        val caducidad = ahora + NostrDeGrupo.VIDA_S
        assertEquals(contenido, g.contenido(e, caducidad - 1))
        assertNull(g.contenido(e, caducidad))
        val ilegible = e.tags.map { if (it[0] == "expiration") listOf("expiration", "x") else it }
        assertNull(g.contenido(e.copy(tags = ilegible), ahora))
    }

    @Test
    fun `un contenido que no es base64url no se acepta aunque este firmado`() {
        val g = NostrDeGrupo(clave)
        val raro = "no es b64u!"
        assertNull(g.contenido(g.evento(raro, ahora), ahora))
    }

    @Test
    fun `la clave del grupo debe medir 32 bytes`() {
        kotlin.test.assertFailsWith<IllegalArgumentException> { NostrDeGrupo(ByteArray(16)) }
    }
}
