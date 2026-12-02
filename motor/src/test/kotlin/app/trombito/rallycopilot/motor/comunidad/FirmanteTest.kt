package app.trombito.rallycopilot.motor.comunidad

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

class FirmanteTest {
    private val mensaje = Vectores.CUERPO.toByteArray(Charsets.UTF_8)

    private fun generada(curva: String): ByteArray =
        KeyPairGenerator
            .getInstance("EC")
            .apply { initialize(ECGenParameterSpec(curva)) }
            .generateKeyPair()
            .public.encoded

    @Test
    fun `vector fijo - una firma ECDSA DER hecha por otra implementacion verifica`() {
        val firma = Base64Url.decodificar(Vectores.FIRMA)
        assertTrue(Verificador.verificar(Vectores.SPKI_BYTES, mensaje, firma))
    }

    @Test
    fun `vector fijo - manipular un byte del mensaje o de la firma la invalida`() {
        val firma = Base64Url.decodificar(Vectores.FIRMA)
        for (i in mensaje.indices step 7) {
            val roto = mensaje.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            assertFalse("byte $i del mensaje", Verificador.verificar(Vectores.SPKI_BYTES, roto, firma))
        }
        for (i in firma.indices) {
            val rota = firma.copyOf().also { it[i] = (it[i].toInt() xor 0x80).toByte() }
            assertFalse("byte $i de la firma", Verificador.verificar(Vectores.SPKI_BYTES, mensaje, rota))
        }
    }

    @Test
    fun `una firma ajena o basura nunca lanza, da false`() {
        val otro = FirmanteSoftware.generar()
        assertFalse(Verificador.verificar(Vectores.SPKI_BYTES, mensaje, otro.firmar(mensaje)))
        assertFalse(Verificador.verificar(Vectores.SPKI_BYTES, mensaje, ByteArray(0)))
        assertFalse(Verificador.verificar(Vectores.SPKI_BYTES, mensaje, ByteArray(64) { 1 }))
        assertFalse(Verificador.verificar(ByteArray(10), mensaje, Base64Url.decodificar(Vectores.FIRMA)))
    }

    @Test
    fun `firmar y verificar con un par generado`() {
        val f = FirmanteSoftware.generar()
        val firma = f.firmar(mensaje)
        assertTrue(Verificador.verificar(f.clavePublicaSpki(), mensaje, firma))
        assertFalse(Verificador.verificar(f.clavePublicaSpki(), mensaje + 0, firma))
        assertEquals(0x30, firma[0].toInt()) // DER: SEQUENCE
        assertTrue(Verificador.esClaveValida(f.clavePublicaSpki()))
    }

    @Test
    fun `dos pares generados son distintos y su clave publica es una copia`() {
        val a = FirmanteSoftware.generar()
        val b = FirmanteSoftware.generar()
        assertFalse(a.clavePublicaSpki().contentEquals(b.clavePublicaSpki()))
        a.clavePublicaSpki()[0] = 0
        assertTrue(Verificador.esClaveValida(a.clavePublicaSpki()))
    }

    @Test
    fun `el par se exporta y se restaura para la copia de seguridad`() {
        val original = FirmanteSoftware.generar()
        val restaurado =
            FirmanteSoftware.deClaves(original.clavePublicaSpki(), original.clavePrivadaPkcs8())
        assertArrayEquals(original.clavePublicaSpki(), restaurado.clavePublicaSpki())
        assertTrue(Verificador.verificar(original.clavePublicaSpki(), mensaje, restaurado.firmar(mensaje)))
        // y el firmante de los vectores se restaura desde su par fijo
        assertTrue(Verificador.verificar(Vectores.SPKI_BYTES, mensaje, Vectores.firmante().firmar(mensaje)))
    }

    @Test
    fun `restaurar rechaza claves que no son pareja o no son P-256`() {
        val a = FirmanteSoftware.generar()
        val b = FirmanteSoftware.generar()
        assertThrows(IllegalArgumentException::class.java) {
            FirmanteSoftware.deClaves(a.clavePublicaSpki(), b.clavePrivadaPkcs8())
        }
        assertThrows(IllegalArgumentException::class.java) {
            FirmanteSoftware.deClaves(a.clavePublicaSpki(), ByteArray(40))
        }
        assertThrows(IllegalArgumentException::class.java) {
            FirmanteSoftware.deClaves(ByteArray(40), a.clavePrivadaPkcs8())
        }
    }

    @Test
    fun `solo se aceptan claves P-256 canonicas sobre la curva`() {
        val spki = Vectores.SPKI_BYTES
        assertTrue(Verificador.esClaveValida(spki))
        assertFalse(Verificador.esClaveValida(ByteArray(0)))
        assertFalse(Verificador.esClaveValida(spki.copyOf(spki.size - 1)))
        assertFalse(Verificador.esClaveValida(spki + 0))
        assertFalse("otra curva", Verificador.esClaveValida(generada("secp384r1")))
        // coordenada Y alterada: el punto ya no esta en la curva
        val fuera = spki.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        assertFalse("punto fuera de la curva", Verificador.esClaveValida(fuera))
    }
}
