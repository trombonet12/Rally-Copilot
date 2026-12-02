package app.trombito.rallycopilot.motor.comunidad

import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * El texto no es un mensaje de grupo utilizable: no descifra (clave errónea o byte manipulado) o su contenido no
 * vale.
 */
class MensajeInvalido(
    mensaje: String,
    causa: Throwable? = null,
) : ComunidadInvalida(mensaje, causa)

/** HKDF con HMAC-SHA256 (RFC 5869). */
internal object Hkdf {
    private const val HMAC = "HmacSHA256"
    private const val LARGO_HASH = 32
    private const val MAX_BLOQUES = 255

    /** Extract y Expand de [largo] bytes (máximo 255 bloques). Sin [sal], la RFC manda una sal de ceros. */
    fun derivar(
        material: ByteArray,
        sal: ByteArray?,
        info: ByteArray,
        largo: Int,
    ): ByteArray {
        require(largo in 1..(MAX_BLOQUES * LARGO_HASH)) { "Largo HKDF fuera de rango: $largo" }
        val prk = hmac(sal?.takeIf { it.isNotEmpty() } ?: ByteArray(LARGO_HASH), material)
        val salida = java.io.ByteArrayOutputStream()
        var bloque = ByteArray(0)
        var contador = 1
        while (salida.size() < largo) {
            bloque = hmac(prk, bloque + info + byteArrayOf(contador.toByte()))
            salida.write(bloque)
            contador++
        }
        return salida.toByteArray().copyOf(largo)
    }

    private fun hmac(
        clave: ByteArray,
        datos: ByteArray,
    ): ByteArray =
        Mac
            .getInstance(HMAC)
            .apply { init(SecretKeySpec(clave, HMAC)) }
            .doFinal(datos)
}

/** Tipo de contenido de un [MensajeGrupo]. */
enum class TipoMensaje(
    val codigo: String,
) {
    PASADA("pasada"),
    MIEMBRO("miembro"),
}

/**
 * Lo que viaja dentro de un grupo (contrato v1): `b64u(nonce 12 B ‖ AES-256-GCM(clave, JSON))`, con `clave =
 * HKDF-SHA256(clave del grupo, sin sal, info "rallycopilot-grupo-v1")` y el JSON
 * `{"tipo":"pasada"|"miembro","contenido":…}`. El contenido es una [PasadaFirmada] o un [MiembroFirmado], ya
 * verificados. Cada cifrado usa un nonce aleatorio: la misma pasada cifrada dos veces da textos distintos, así que
 * quien guarda debe deduplicar por el contenido (autor, celda, día y tiempo), no por el texto cifrado.
 */
sealed class MensajeGrupo {
    abstract val tipo: TipoMensaje

    protected abstract fun contenidoJson(): String

    /** El JSON en claro (lo que se cifra). */
    fun textoPlano(): String = """{"tipo":"${tipo.codigo}","contenido":${contenidoJson()}}"""

    /**
     * Cifra con la [claveGrupo] (32 bytes). [nonce] (12 bytes) es aleatorio salvo en los tests: **nunca** repetir un
     * nonce con la misma clave.
     */
    fun cifrar(
        claveGrupo: ByteArray,
        nonce: ByteArray = Azar.bytes(LARGO_NONCE),
    ): String {
        require(nonce.size == LARGO_NONCE) { "El nonce debe medir $LARGO_NONCE bytes" }
        val cifrado = cifrador(Cipher.ENCRYPT_MODE, claveGrupo, nonce).doFinal(textoPlano().toByteArray(Charsets.UTF_8))
        return Base64Url.codificar(nonce + cifrado)
    }

    /** Una pasada firmada de un miembro. */
    data class DePasada(
        val pasada: PasadaFirmada,
    ) : MensajeGrupo() {
        override val tipo: TipoMensaje get() = TipoMensaje.PASADA

        override fun contenidoJson(): String = pasada.json()
    }

    /** La presentación firmada de un miembro. */
    data class DeMiembro(
        val miembro: MiembroFirmado,
    ) : MensajeGrupo() {
        override val tipo: TipoMensaje get() = TipoMensaje.MIEMBRO

        override fun contenidoJson(): String = miembro.json()
    }

    companion object {
        const val LARGO_NONCE = 12
        const val LARGO_CLAVE_GRUPO = 32
        private const val LARGO_ETIQUETA_BITS = 128
        private const val LARGO_ETIQUETA = LARGO_ETIQUETA_BITS / Byte.SIZE_BITS
        private const val ALGORITMO = "AES/GCM/NoPadding"
        private val INFO = "rallycopilot-grupo-v1".toByteArray(Charsets.UTF_8)

        /** Clave AES-256 derivada de la clave del grupo (HKDF-SHA256, sin sal). */
        internal fun claveDerivada(claveGrupo: ByteArray): ByteArray {
            require(claveGrupo.size == LARGO_CLAVE_GRUPO) { "La clave del grupo debe medir $LARGO_CLAVE_GRUPO bytes" }
            return Hkdf.derivar(claveGrupo, null, INFO, LARGO_CLAVE_GRUPO)
        }

        private fun cifrador(
            modo: Int,
            claveGrupo: ByteArray,
            nonce: ByteArray,
        ): Cipher =
            Cipher.getInstance(ALGORITMO).apply {
                val clave = SecretKeySpec(claveDerivada(claveGrupo), "AES")
                init(modo, clave, GCMParameterSpec(LARGO_ETIQUETA_BITS, nonce))
            }

        /**
         * Descifra y **verifica** el contenido (firma incluida).
         * @throws MensajeInvalido si el texto no es base64url, es demasiado corto, la autenticación GCM falla (clave
         * de otro grupo o cualquier byte manipulado) o el contenido no es una pasada o un miembro válidos.
         */
        @Suppress("ThrowsCount") // un error claro para cada forma de mensaje inválido
        fun descifrar(
            texto: String,
            claveGrupo: ByteArray,
        ): MensajeGrupo {
            val bytes = Base64Url.decodificarONulo(texto) ?: throw MensajeInvalido("El mensaje no es base64url")
            if (bytes.size <= LARGO_NONCE + LARGO_ETIQUETA) throw MensajeInvalido("Mensaje demasiado corto")
            val plano =
                try {
                    cifrador(Cipher.DECRYPT_MODE, claveGrupo, bytes.copyOfRange(0, LARGO_NONCE))
                        .doFinal(bytes, LARGO_NONCE, bytes.size - LARGO_NONCE)
                } catch (e: GeneralSecurityException) {
                    throw MensajeInvalido("No se puede descifrar: clave de otro grupo o mensaje alterado", e)
                }
            return leerPlano(plano.toString(Charsets.UTF_8))
        }

        @Suppress("ThrowsCount") // un error claro para cada forma de contenido inválido
        private fun leerPlano(json: String): MensajeGrupo {
            val campos = CamposJson.leer(json) { MensajeInvalido(it) }
            campos.exigirClaves("tipo", "contenido")
            val contenido = campos.objeto("contenido").toString()
            return try {
                when (campos.cadena("tipo")) {
                    TipoMensaje.PASADA.codigo -> DePasada(PasadaFirmada.desdeJson(contenido))
                    TipoMensaje.MIEMBRO.codigo -> DeMiembro(MiembroFirmado.desdeJson(contenido))
                    else -> throw MensajeInvalido("Tipo de mensaje desconocido")
                }
            } catch (e: FirmadoRechazado) {
                throw MensajeInvalido("Contenido rechazado (${e.motivo}): ${e.message}", e)
            }
        }
    }
}
