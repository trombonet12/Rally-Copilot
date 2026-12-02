package app.trombito.rallycopilot.motor.comunidad.radio

import app.trombito.rallycopilot.motor.comunidad.Azar
import app.trombito.rallycopilot.motor.comunidad.Base64Url
import app.trombito.rallycopilot.motor.comunidad.CamposJson
import app.trombito.rallycopilot.motor.comunidad.FirmadoRechazado
import app.trombito.rallycopilot.motor.comunidad.Hkdf
import app.trombito.rallycopilot.motor.comunidad.JsonCanonico
import app.trombito.rallycopilot.motor.comunidad.MensajeGrupo
import app.trombito.rallycopilot.motor.comunidad.MiembroFirmado
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cifrado de las notas de voz de la radio con la clave del grupo: `b64u(nonce 12 B ‖ AES-256-GCM(clave, plano))`, con
 * `clave = HKDF-SHA256(clave del grupo, sin sal, info "rallycopilot-radio-v1")` (mismo esquema que `CifradoVivo` y
 * `MensajeGrupo` con otra clave derivada: separación de dominios, una nota nunca descifra como otra cosa). El plano es
 * `longitud de la cabecera (2 B, big endian) ‖ cabecera JSON ‖ audio`, con la cabecera
 * `{"v":1,"s":<sesión>,"d":<ms>,"m":<MiembroFirmado>}`: el miembro lleva su seudónimo y color firmados con su clave
 * (como en un mensaje de grupo), así que el aviso «habla Fulano» se muestra con datos verificados. La firma no cubre el
 * audio: dentro del grupo, quien tiene la clave puede hablar; el GCM prueba que lo escribió alguien del grupo.
 */
class CifradoRadio(
    claveGrupo: ByteArray,
) {
    private val clave: SecretKeySpec

    init {
        require(claveGrupo.size == MensajeGrupo.LARGO_CLAVE_GRUPO) {
            "La clave del grupo debe medir ${MensajeGrupo.LARGO_CLAVE_GRUPO} bytes"
        }
        clave = SecretKeySpec(Hkdf.derivar(claveGrupo, null, INFO, MensajeGrupo.LARGO_CLAVE_GRUPO), "AES")
    }

    /**
     * Cifra [nota]. [nonce] (12 bytes) es aleatorio salvo en los tests: nunca repetirlo con la misma clave.
     * @throws IllegalArgumentException si el texto resultante pasaría de [LimitesRadio.MAX_CONTENIDO_BYTES].
     */
    fun cifrar(
        nota: NotaRadio,
        nonce: ByteArray = Azar.bytes(MensajeGrupo.LARGO_NONCE),
    ): String {
        require(nonce.size == MensajeGrupo.LARGO_NONCE) { "El nonce debe medir ${MensajeGrupo.LARGO_NONCE} bytes" }
        val cabecera = cabecera(nota).toByteArray(Charsets.UTF_8)
        require(cabecera.size <= LimitesRadio.MAX_CABECERA_BYTES) { "Cabecera demasiado grande" }
        val prefijo = byteArrayOf((cabecera.size shr Byte.SIZE_BITS).toByte(), cabecera.size.toByte())
        val plano = prefijo + cabecera + nota.audio
        val texto = Base64Url.codificar(nonce + cifrador(Cipher.ENCRYPT_MODE, nonce).doFinal(plano))
        require(texto.length <= LimitesRadio.MAX_CONTENIDO_BYTES) { "La nota ocupa ${texto.length} bytes: demasiado" }
        return texto
    }

    /** @throws NotaRadioInvalida si es muy grande, no es base64url, no autentica (otra clave o alterado) o está mal. */
    fun descifrar(texto: String): NotaRadio {
        exigir(texto.length <= LimitesRadio.MAX_CONTENIDO_BYTES, "Mensaje demasiado grande")
        val bytes = Base64Url.decodificarONulo(texto) ?: throw NotaRadioInvalida("El mensaje no es base64url")
        exigir(bytes.size > MensajeGrupo.LARGO_NONCE + LARGO_ETIQUETA, "Mensaje demasiado corto")
        return leerPlano(descifrarBytes(bytes))
    }

    private fun exigir(
        condicion: Boolean,
        mensaje: String,
    ) {
        if (!condicion) throw NotaRadioInvalida(mensaje)
    }

    private fun descifrarBytes(bytes: ByteArray): ByteArray =
        try {
            cifrador(Cipher.DECRYPT_MODE, bytes.copyOfRange(0, MensajeGrupo.LARGO_NONCE))
                .doFinal(bytes, MensajeGrupo.LARGO_NONCE, bytes.size - MensajeGrupo.LARGO_NONCE)
        } catch (e: GeneralSecurityException) {
            throw NotaRadioInvalida("No se puede descifrar: ${e.javaClass.simpleName}", e)
        }

    private fun cabecera(nota: NotaRadio): String =
        """{"v":1,"s":${JsonCanonico.cadena(nota.sesionId)},"d":${nota.duracionMs},"m":${nota.miembro.json()}}"""

    @Suppress("ThrowsCount") // un error claro para cada forma de nota inválida
    private fun leerPlano(plano: ByteArray): NotaRadio {
        if (plano.size < LARGO_PREFIJO) throw NotaRadioInvalida("Nota sin cabecera")
        val largo = ((plano[0].toInt() and BYTE) shl Byte.SIZE_BITS) or (plano[1].toInt() and BYTE)
        if (largo > LimitesRadio.MAX_CABECERA_BYTES || LARGO_PREFIJO + largo >= plano.size) {
            throw NotaRadioInvalida("Cabecera con una longitud imposible")
        }
        val json = plano.copyOfRange(LARGO_PREFIJO, LARGO_PREFIJO + largo).toString(Charsets.UTF_8)
        val audio = plano.copyOfRange(LARGO_PREFIJO + largo, plano.size)
        val campos = CamposJson.leer(json) { NotaRadioInvalida(it) }
        campos.exigirClaves("v", "s", "d", "m")
        if (campos.entero("v") != 1L) throw NotaRadioInvalida("Versión de nota no soportada")
        val duracion = campos.entero("d")
        return try {
            NotaRadio(
                sesionId = campos.cadena("s"),
                miembro = MiembroFirmado.desdeJson(campos.objeto("m").toString()),
                duracionMs = duracion.coerceIn(0, Int.MAX_VALUE.toLong()).toInt(),
                audio = audio,
            )
        } catch (e: FirmadoRechazado) {
            throw NotaRadioInvalida("Miembro rechazado (${e.motivo}): ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            throw NotaRadioInvalida("Valores fuera de contrato: ${e.message}", e)
        }
    }

    private fun cifrador(
        modo: Int,
        nonce: ByteArray,
    ): Cipher = Cipher.getInstance(ALGORITMO).apply { init(modo, clave, GCMParameterSpec(LARGO_ETIQUETA_BITS, nonce)) }

    private companion object {
        const val ALGORITMO = "AES/GCM/NoPadding"
        const val LARGO_ETIQUETA_BITS = 128
        const val LARGO_ETIQUETA = LARGO_ETIQUETA_BITS / Byte.SIZE_BITS
        const val LARGO_PREFIJO = 2
        const val BYTE = 0xFF
        val INFO = "rallycopilot-radio-v1".toByteArray(Charsets.UTF_8)
    }
}
