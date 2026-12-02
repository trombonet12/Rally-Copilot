package app.trombito.rallycopilot.motor.comunidad.vivo

import app.trombito.rallycopilot.motor.comunidad.MensajeGrupo
import app.trombito.rallycopilot.motor.comunidad.MensajeInvalido
import app.trombito.rallycopilot.motor.comunidad.nostr.NostrDeGrupo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CifradoVivoTest {
    private val clave = ByteArray(32) { it.toByte() }
    private val otraClave = ByteArray(32) { (it + 1).toByte() }
    private val nonce = ByteArray(12) { (0xA0 + it).toByte() }
    private val sesion = "0123456789abcdef"

    // Calculado con Node (HKDF y AES-256-GCM de node:crypto): implementación independiente.
    private val fijoOro =
        "oKGio6SlpqeoqaqrqRsCM4Z0FHtl3Rfo1zUaaBWkU8Idbno7Wc3Fs73MIRQesgYDHkR0OqgUUsYidEsLKETeeX6UjaSi"
    private val temaVivoOro = "b5a30b16dc631e60"

    @Test
    fun `el cifrado coincide byte a byte con la implementacion independiente`() {
        assertEquals(fijoOro, CifradoVivo(clave).cifrar(Fin(sesion, "ab"), nonce))
        assertEquals(Fin(sesion, "ab"), CifradoVivo(clave).descifrar(fijoOro))
    }

    @Test
    fun `cada tipo de mensaje se cifra y se descifra igual`() {
        val cifrado = CifradoVivo(clave)
        val mensajes =
            listOf(
                PosicionCompartida("ab12", 1_700_000_000_000, 39.57, 2.65, 270, 88, 1500, CeldaParcial("c.1", 4200)),
                Convocatoria(sesion, "00112233445566aa", "ab12", "_p~iF~ps|U"),
                Union(sesion, "cd34"),
                Orden(sesion, listOf("ab12", "cd34")),
                Fin(sesion, "ab12"),
            )
        for (m in mensajes) assertEquals(m, cifrado.descifrar(cifrado.cifrar(m)), m.json())
    }

    @Test
    fun `el nonce aleatorio hace distintos dos cifrados del mismo mensaje`() {
        val cifrado = CifradoVivo(clave)
        assertNotEquals(cifrado.cifrar(Fin(sesion, "ab")), cifrado.cifrar(Fin(sesion, "ab")))
    }

    @Test
    fun `otra clave, un byte alterado o texto ajeno no se aceptan`() {
        val texto = CifradoVivo(clave).cifrar(Fin(sesion, "ab"))
        assertFailsWith<MensajeVivoInvalido> { CifradoVivo(otraClave).descifrar(texto) }
        val alterado = texto.replaceRange(30, 31, if (texto[30] == 'A') "B" else "A")
        assertFailsWith<MensajeVivoInvalido> { CifradoVivo(clave).descifrar(alterado) }
        assertFailsWith<MensajeVivoInvalido> { CifradoVivo(clave).descifrar("no es b64u!") }
        assertFailsWith<MensajeVivoInvalido> { CifradoVivo(clave).descifrar("AAAA") }
    }

    @Test
    fun `un mensaje en vivo no descifra como mensaje de grupo`() {
        val texto = CifradoVivo(clave).cifrar(Fin(sesion, "ab"))
        assertFailsWith<MensajeInvalido> { MensajeGrupo.descifrar(texto, clave) }
    }

    @Test
    fun `la clave del grupo debe medir 32 bytes y el nonce 12`() {
        assertFailsWith<IllegalArgumentException> { CifradoVivo(ByteArray(16)) }
        assertFailsWith<IllegalArgumentException> { CifradoVivo(clave).cifrar(Fin(sesion, "ab"), ByteArray(8)) }
    }

    @Test
    fun `el evento en vivo es efimero con el tema vivo y solo lo acepta su grupo`() {
        val g = NostrDeGrupo(clave)
        val contenido = CifradoVivo(clave).cifrar(Fin(sesion, "ab"), nonce)
        val e = g.eventoVivo(contenido, 1_700_000_000)

        assertEquals(temaVivoOro, g.temaVivo)
        assertEquals(21_777, e.kind)
        assertEquals(listOf(listOf("t", temaVivoOro)), e.tags)
        assertEquals(g.clavePublica, e.pubkey)
        assertTrue(e.valido())
        assertEquals(contenido, g.contenidoVivo(e))
        assertNull(NostrDeGrupo(otraClave).contenidoVivo(e))
        assertNull(g.contenidoVivo(e.copy(kind = 30_078)))
        assertNull(g.contenidoVivo(e.copy(tags = listOf(listOf("t", g.tema)))), "el tema de sincronia no es el vivo")
        assertNull(g.contenidoVivo(e.copy(sig = "0".repeat(128)), verificarFirma = true))
        assertTrue(g.filtroVivo(5).coincide(e.copy(createdAt = 6)))
        assertEquals(
            """{"authors":["${g.clavePublica}"],"kinds":[21777],"#t":["$temaVivoOro"],"since":5}""",
            g.filtroVivo(5).json(),
        )
    }
}
