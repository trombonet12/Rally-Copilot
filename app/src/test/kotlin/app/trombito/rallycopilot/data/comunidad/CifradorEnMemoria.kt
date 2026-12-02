package app.trombito.rallycopilot.data.comunidad

import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** [CifradorLocal] de los tests: AES-GCM con una clave fija en memoria (el Keystore no existe en la JVM). */
class CifradorEnMemoria(
    material: ByteArray = ByteArray(TAMANO_CLAVE_BYTES) { it.toByte() },
) : CifradorLocal {
    private val clave = SecretKeySpec(material, "AES")

    override fun cifrar(plano: ByteArray): ByteArray {
        val cifrador = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, clave) }
        return cifrador.iv + cifrador.doFinal(plano)
    }

    override fun descifrar(cifrado: ByteArray): ByteArray {
        if (cifrado.size <= LARGO_IV) throw GeneralSecurityException("Contenido demasiado corto")
        val cifrador =
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, clave, GCMParameterSpec(LARGO_ETIQUETA_BITS, cifrado, 0, LARGO_IV))
            }
        return cifrador.doFinal(cifrado, LARGO_IV, cifrado.size - LARGO_IV)
    }

    private companion object {
        const val TAMANO_CLAVE_BYTES = 32
        const val LARGO_IV = 12
        const val LARGO_ETIQUETA_BITS = 128
    }
}
