package app.trombito.rallycopilot.motor.comunidad.vivo

import app.trombito.rallycopilot.motor.comunidad.Azar
import app.trombito.rallycopilot.motor.comunidad.Base64Url
import app.trombito.rallycopilot.motor.comunidad.Hkdf
import app.trombito.rallycopilot.motor.comunidad.MensajeGrupo
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cifrado de los mensajes de la sesión en vivo con la clave del grupo: `b64u(nonce 12 B ‖ AES-256-GCM(clave, JSON del
 * [MensajeVivo]))`, con `clave = HKDF-SHA256(clave del grupo, sin sal, info "rallycopilot-vivo-v1")`. Es el mismo
 * esquema que [MensajeGrupo] pero con otra clave derivada (separación de dominios): un mensaje en vivo nunca
 * descifra como mensaje de grupo ni al revés. La autenticación GCM garantiza que lo escribió alguien con la clave del
 * grupo; el campo `autor` del contenido no está firmado, así que dentro del grupo se confía en los demás miembros.
 */
class CifradoVivo(
    claveGrupo: ByteArray,
) {
    private val clave: SecretKeySpec

    init {
        require(claveGrupo.size == MensajeGrupo.LARGO_CLAVE_GRUPO) {
            "La clave del grupo debe medir ${MensajeGrupo.LARGO_CLAVE_GRUPO} bytes"
        }
        clave = SecretKeySpec(Hkdf.derivar(claveGrupo, null, INFO, MensajeGrupo.LARGO_CLAVE_GRUPO), "AES")
    }

    /** Cifra [mensaje]. [nonce] (12 bytes) es aleatorio salvo en los tests: nunca repetirlo con la misma clave. */
    fun cifrar(
        mensaje: MensajeVivo,
        nonce: ByteArray = Azar.bytes(MensajeGrupo.LARGO_NONCE),
    ): String {
        require(nonce.size == MensajeGrupo.LARGO_NONCE) { "El nonce debe medir ${MensajeGrupo.LARGO_NONCE} bytes" }
        val cifrado = cifrador(Cipher.ENCRYPT_MODE, nonce).doFinal(mensaje.json().toByteArray(Charsets.UTF_8))
        return Base64Url.codificar(nonce + cifrado)
    }

    /** @throws MensajeVivoInvalido si no es base64url, es corto, no autentica (otra clave o alterado) o no vale. */
    fun descifrar(texto: String): MensajeVivo {
        val bytes = Base64Url.decodificarONulo(texto) ?: throw MensajeVivoInvalido("El mensaje no es base64url")
        if (bytes.size <= MensajeGrupo.LARGO_NONCE + LARGO_ETIQUETA) {
            throw MensajeVivoInvalido("Mensaje demasiado corto")
        }
        return MensajeVivo.desdeJson(descifrarBytes(bytes).toString(Charsets.UTF_8))
    }

    private fun descifrarBytes(bytes: ByteArray): ByteArray =
        try {
            cifrador(Cipher.DECRYPT_MODE, bytes.copyOfRange(0, MensajeGrupo.LARGO_NONCE))
                .doFinal(bytes, MensajeGrupo.LARGO_NONCE, bytes.size - MensajeGrupo.LARGO_NONCE)
        } catch (e: GeneralSecurityException) {
            throw MensajeVivoInvalido("No se puede descifrar: ${e.javaClass.simpleName}", e)
        }

    private fun cifrador(
        modo: Int,
        nonce: ByteArray,
    ): Cipher = Cipher.getInstance(ALGORITMO).apply { init(modo, clave, GCMParameterSpec(LARGO_ETIQUETA_BITS, nonce)) }

    private companion object {
        const val ALGORITMO = "AES/GCM/NoPadding"
        const val LARGO_ETIQUETA_BITS = 128
        const val LARGO_ETIQUETA = LARGO_ETIQUETA_BITS / Byte.SIZE_BITS
        val INFO = "rallycopilot-vivo-v1".toByteArray(Charsets.UTF_8)
    }
}
