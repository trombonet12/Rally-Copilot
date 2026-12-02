package app.trombito.rallycopilot.motor.comunidad

import java.util.Base64

/**
 * Base64url (RFC 4648 §5) **sin relleno**, el `b64u` del contrato v1 de grupos. Solo hay un texto por cada secuencia
 * de bytes: el relleno `=`, los alfabetos mezclados y los bits sobrantes distintos de cero se rechazan, para que dos
 * móviles nunca vean como distintos dos textos que significan lo mismo.
 */
object Base64Url {
    private val ALFABETO = Regex("^[A-Za-z0-9_-]*$")

    fun codificar(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    /** @throws IllegalArgumentException si [texto] no es base64url canónico sin relleno. */
    fun decodificar(texto: String): ByteArray {
        require(ALFABETO.matches(texto)) { "Base64url no válido: solo A-Z a-z 0-9 - _ y sin relleno" }
        val bytes = Base64.getUrlDecoder().decode(texto)
        require(codificar(bytes) == texto) { "Base64url no canónico" }
        return bytes
    }

    /** Como [decodificar], pero null si el texto no es válido. */
    fun decodificarONulo(texto: String): ByteArray? = runCatching { decodificar(texto) }.getOrNull()
}
