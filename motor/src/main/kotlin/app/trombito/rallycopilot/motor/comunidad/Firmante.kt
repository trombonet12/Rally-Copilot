package app.trombito.rallycopilot.motor.comunidad

import java.security.AlgorithmParameters
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECFieldFp
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec

/**
 * Quien firma las pasadas y los mensajes de miembro de este móvil: ECDSA P-256 con SHA-256. En la app la clave vive
 * en el Keystore; el motor solo conoce esta interfaz.
 */
interface Firmante {
    /** Clave pública en SPKI X.509 (DER). */
    fun clavePublicaSpki(): ByteArray

    /** Firma ECDSA-SHA256 de [bytes], en DER (la que acepta [Verificador]). */
    fun firmar(bytes: ByteArray): ByteArray
}

private const val ALGORITMO_FIRMA = "SHA256withECDSA"
private const val CURVA = "secp256r1"

/** Grado de `x` en la ecuación de la curva (`y² = x³ + ax + b`). */
private const val GRADO_CURVA = 3

/**
 * [Firmante] en software con el proveedor del JDK, para los tests y para exportar el par dentro de la copia de
 * seguridad (la app lo guarda cifrado con la clave de la copia). [clavePrivadaPkcs8] es secreto: nunca a registros
 * ni a texto plano.
 */
class FirmanteSoftware private constructor(
    private val privada: PrivateKey,
    private val spki: ByteArray,
) : Firmante {
    override fun clavePublicaSpki(): ByteArray = spki.copyOf()

    override fun firmar(bytes: ByteArray): ByteArray =
        Signature
            .getInstance(ALGORITMO_FIRMA)
            .apply {
                initSign(privada)
                update(bytes)
            }.sign()

    /** Clave privada en PKCS#8 (DER), para la copia de seguridad cifrada. */
    fun clavePrivadaPkcs8(): ByteArray = privada.encoded

    companion object {
        /** Par nuevo en secp256r1. */
        fun generar(): FirmanteSoftware {
            val par =
                KeyPairGenerator
                    .getInstance("EC")
                    .apply { initialize(ECGenParameterSpec(CURVA)) }
                    .generateKeyPair()
            return FirmanteSoftware(par.private, par.public.encoded)
        }

        /**
         * Restaura un par exportado ([clavePublicaSpki] y [clavePrivadaPkcs8]).
         * @throws IllegalArgumentException si las claves no son de la curva, o no forman pareja.
         */
        fun deClaves(
            spki: ByteArray,
            pkcs8: ByteArray,
        ): FirmanteSoftware {
            require(Verificador.esClaveValida(spki)) { "Clave pública no válida (SPKI P-256)" }
            val privada =
                try {
                    KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(pkcs8))
                } catch (e: GeneralSecurityException) {
                    throw IllegalArgumentException("Clave privada no válida: ${e.message}", e)
                }
            val firmante = FirmanteSoftware(privada, spki.copyOf())
            val prueba = "comprobacion".toByteArray(Charsets.UTF_8)
            require(Verificador.verificar(spki, prueba, firmante.firmar(prueba))) { "Las claves no forman pareja" }
            return firmante
        }
    }
}

/** Comprobación de firmas ECDSA P-256 con SHA-256 (DER) y de claves públicas SPKI. */
object Verificador {
    private val p256: ECParameterSpec by lazy {
        AlgorithmParameters
            .getInstance("EC")
            .apply { init(ECGenParameterSpec(CURVA)) }
            .getParameterSpec(ECParameterSpec::class.java)
    }

    private fun clavePublica(spki: ByteArray): ECPublicKey? {
        val clave =
            runCatching { KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(spki)) as? ECPublicKey }
                .getOrNull()
        return clave?.takeIf { it.encoded.contentEquals(spki) && esDeLaCurva(it) }
    }

    private fun esDeLaCurva(clave: ECPublicKey): Boolean {
        val p = clave.params
        val referencia = p256
        val curvaIgual =
            p.order == referencia.order &&
                p.cofactor == referencia.cofactor &&
                p.curve.a == referencia.curve.a &&
                p.curve.b == referencia.curve.b &&
                p.curve.field == referencia.curve.field
        val primo = (referencia.curve.field as ECFieldFp).p
        val x = clave.w.affineX
        val y = clave.w.affineY
        val dentro = x.signum() >= 0 && y.signum() >= 0 && x < primo && y < primo
        val ladoDerecho = (x.pow(GRADO_CURVA) + referencia.curve.a * x + referencia.curve.b).mod(primo)
        val enLaCurva = y.pow(2).mod(primo) == ladoDerecho
        return curvaIgual && dentro && enLaCurva
    }

    /** [spki] es una clave pública P-256 en SPKI canónico (con el punto sobre la curva). */
    fun esClaveValida(spki: ByteArray): Boolean = clavePublica(spki) != null

    /**
     * [firmaDer] es una firma válida de [bytes] hecha con la clave privada de [spki]. Nunca lanza: lo dudoso es
     * `false`.
     */
    fun verificar(
        spki: ByteArray,
        bytes: ByteArray,
        firmaDer: ByteArray,
    ): Boolean {
        val clave = clavePublica(spki) ?: return false
        return runCatching {
            Signature
                .getInstance(ALGORITMO_FIRMA)
                .apply {
                    initVerify(clave)
                    update(bytes)
                }.verify(firmaDer)
        }.getOrDefault(false)
    }
}
