package app.trombito.rallycopilot.motor.comunidad

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class MensajeGrupoTest {
    private val pasada = PasadaFirmada.desdeJson(Vectores.PASADA_FIRMADA)
    private val miembro = MiembroFirmado.desdeJson(Vectores.MIEMBRO_FIRMADO)

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    private fun invalido(
        texto: String,
        clave: ByteArray = Vectores.CLAVE_GRUPO,
    ): MensajeInvalido = assertThrows(MensajeInvalido::class.java) { MensajeGrupo.descifrar(texto, clave) }

    @Test
    fun `HKDF cumple los vectores de la RFC 5869`() {
        // A.1: SHA-256 con sal e info
        val okm1 =
            Hkdf.derivar(
                material = ByteArray(22) { 0x0b },
                sal = ByteArray(13) { it.toByte() },
                info = ByteArray(10) { (0xf0 + it).toByte() },
                largo = 42,
            )
        assertEquals("3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865", hex(okm1))
        // A.3: sin sal ni info (sal de ceros)
        val okm3 = Hkdf.derivar(ByteArray(22) { 0x0b }, null, ByteArray(0), 42)
        assertEquals("8da4e775a563c18f715f802a063c5a31b8a11f5c5ee1879ec3454e5f3c738d2d9d201395faa4b61a96c8", hex(okm3))
    }

    @Test
    fun `la clave AES sale de HKDF-SHA256 con info rallycopilot-grupo-v1`() {
        assertEquals(Vectores.CLAVE_DERIVADA_HEX, hex(MensajeGrupo.claveDerivada(Vectores.CLAVE_GRUPO)))
    }

    @Test
    fun `vector fijo - cifrar con nonce fijo da exactamente el mensaje de la otra implementacion`() {
        val cifrado = MensajeGrupo.DePasada(pasada).cifrar(Vectores.CLAVE_GRUPO, Vectores.NONCE)
        assertEquals(Vectores.MENSAJE_PASADA, cifrado)
    }

    @Test
    fun `vector fijo - descifrar el mensaje de la otra implementacion`() {
        val m = MensajeGrupo.descifrar(Vectores.MENSAJE_PASADA, Vectores.CLAVE_GRUPO)
        assertEquals(MensajeGrupo.DePasada(pasada), m)
        assertEquals(TipoMensaje.PASADA, m.tipo)
        assertEquals("{\"tipo\":\"pasada\",\"contenido\":${Vectores.PASADA_FIRMADA}}", m.textoPlano())
    }

    @Test
    fun `el mensaje empieza por el nonce`() {
        val bytes = Base64Url.decodificar(Vectores.MENSAJE_PASADA)
        assertArrayEquals(Vectores.NONCE, bytes.copyOfRange(0, 12))
    }

    @Test
    fun `mensaje de miembro ida y vuelta`() {
        val texto = MensajeGrupo.DeMiembro(miembro).cifrar(Vectores.CLAVE_GRUPO, Vectores.NONCE)
        val m = MensajeGrupo.descifrar(texto, Vectores.CLAVE_GRUPO)
        assertEquals(MensajeGrupo.DeMiembro(miembro), m)
        assertEquals(TipoMensaje.MIEMBRO, m.tipo)
    }

    @Test
    fun `manipular cualquier byte del mensaje lo rechaza (nonce, cifrado o etiqueta)`() {
        val bytes = Base64Url.decodificar(Vectores.MENSAJE_PASADA)
        for (i in bytes.indices) {
            val roto = bytes.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            invalido(Base64Url.codificar(roto))
        }
    }

    @Test
    fun `quitar o anadir bytes lo rechaza`() {
        val bytes = Base64Url.decodificar(Vectores.MENSAJE_PASADA)
        invalido(Base64Url.codificar(bytes.copyOf(bytes.size - 1)))
        invalido(Base64Url.codificar(bytes + 0))
        invalido(Base64Url.codificar(bytes.copyOfRange(1, bytes.size)))
    }

    @Test
    fun `la clave de otro grupo no descifra`() {
        val otra = ByteArray(32) { (it + 1).toByte() }
        invalido(Vectores.MENSAJE_PASADA, otra)
    }

    @Test
    fun `texto que no es un mensaje se rechaza con MensajeInvalido`() {
        listOf("", "@@@", "AAAA", Base64Url.codificar(ByteArray(12)), Base64Url.codificar(ByteArray(28))).forEach {
            invalido(it)
        }
    }

    @Test
    fun `contenido con firma falsa no se acepta aunque este bien cifrado`() {
        val falso = Vectores.PASADA_FIRMADA.replace("\"totalMs\":7400", "\"totalMs\":1000")
        val texto = cifrarPlano("{\"tipo\":\"pasada\",\"contenido\":$falso}")
        val e = invalido(texto)
        assertTrue(e.message!!.contains("FIRMA"))
    }

    @Test
    fun `tipo desconocido, claves sobrantes o JSON roto se rechazan`() {
        listOf(
            "{\"tipo\":\"voz\",\"contenido\":${Vectores.PASADA_FIRMADA}}",
            "{\"tipo\":\"pasada\",\"contenido\":${Vectores.PASADA_FIRMADA},\"x\":1}",
            "{\"tipo\":\"pasada\"}",
            "{\"tipo\":\"pasada\",\"contenido\":1}",
            "[]",
            "no es json",
            "",
        ).forEach { invalido(cifrarPlano(it)) }
    }

    @Test
    fun `una pasada dentro de un mensaje de miembro se rechaza`() {
        invalido(cifrarPlano("{\"tipo\":\"miembro\",\"contenido\":${Vectores.PASADA_FIRMADA}}"))
        invalido(cifrarPlano("{\"tipo\":\"pasada\",\"contenido\":${Vectores.MIEMBRO_FIRMADO}}"))
    }

    @Test
    fun `con azar real el mismo contenido da textos distintos que descifran igual`() {
        val m = MensajeGrupo.DePasada(pasada)
        val a = m.cifrar(Vectores.CLAVE_GRUPO)
        val b = m.cifrar(Vectores.CLAVE_GRUPO)
        assertNotEquals(a, b)
        assertEquals(m, MensajeGrupo.descifrar(a, Vectores.CLAVE_GRUPO))
        assertEquals(m, MensajeGrupo.descifrar(b, Vectores.CLAVE_GRUPO))
    }

    @Test
    fun `el texto cifrado no contiene nada legible del contenido`() {
        val texto = MensajeGrupo.DePasada(pasada).cifrar(Vectores.CLAVE_GRUPO, Vectores.NONCE)
        assertFalse(texto.contains("Joan"))
        assertFalse(String(Base64Url.decodificar(texto), Charsets.ISO_8859_1).contains("es.07"))
    }

    @Test
    fun `claves y nonces de tamano incorrecto se rechazan`() {
        val m = MensajeGrupo.DePasada(pasada)
        assertThrows(IllegalArgumentException::class.java) { m.cifrar(ByteArray(16), Vectores.NONCE) }
        assertThrows(IllegalArgumentException::class.java) { m.cifrar(Vectores.CLAVE_GRUPO, ByteArray(11)) }
        assertThrows(IllegalArgumentException::class.java) { m.cifrar(Vectores.CLAVE_GRUPO, ByteArray(13)) }
        assertThrows(IllegalArgumentException::class.java) {
            MensajeGrupo.descifrar(Vectores.MENSAJE_PASADA, ByteArray(31))
        }
    }

    @Test
    fun `una pasada firmada con otro firmante tambien viaja`() {
        val otro = FirmanteSoftware.generar()
        val id = Identidad.crear(otro.clavePublicaSpki(), "Pep")
        val compartida = pasada.pasada.copy(autor = id.autor, seudonimo = id.seudonimo, color = id.color)
        val firmada = PasadaFirmada.firmar(compartida, otro)
        val texto = MensajeGrupo.DePasada(firmada).cifrar(Vectores.CLAVE_GRUPO)
        assertEquals(MensajeGrupo.DePasada(firmada), MensajeGrupo.descifrar(texto, Vectores.CLAVE_GRUPO))
        assertNotEquals(MensajeGrupo.DePasada(pasada), MensajeGrupo.descifrar(texto, Vectores.CLAVE_GRUPO))
    }

    /** Cifra un texto plano arbitrario con la mecánica del contrato, para probar el contenido erróneo. */
    private fun cifrarPlano(plano: String): String {
        val cifrador = Cipher.getInstance("AES/GCM/NoPadding")
        val clave = SecretKeySpec(MensajeGrupo.claveDerivada(Vectores.CLAVE_GRUPO), "AES")
        cifrador.init(Cipher.ENCRYPT_MODE, clave, GCMParameterSpec(128, Vectores.NONCE))
        return Base64Url.codificar(Vectores.NONCE + cifrador.doFinal(plano.toByteArray(Charsets.UTF_8)))
    }
}
