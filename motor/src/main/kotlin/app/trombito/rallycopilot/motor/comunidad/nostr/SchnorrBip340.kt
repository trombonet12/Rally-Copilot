package app.trombito.rallycopilot.motor.comunidad.nostr

import app.trombito.rallycopilot.motor.comunidad.Azar
import java.math.BigInteger
import java.security.MessageDigest

/**
 * Firma Schnorr BIP-340 sobre secp256k1 (la de Nostr, NIP-01), con claves públicas de solo `x` (32 bytes) y firmas de
 * 64 bytes. Se prueba con todos los vectores oficiales de `bip-0340/test-vectors.csv`. Acepta mensajes de cualquier
 * largo (Nostr firma siempre el id de 32 bytes).
 */
object SchnorrBip340 {
    const val LARGO_CLAVE = 32
    const val LARGO_FIRMA = 64
    private const val LARGO_AUX = 32

    private fun hashEtiquetado(
        etiqueta: String,
        vararg partes: ByteArray,
    ): ByteArray {
        val sha = MessageDigest.getInstance("SHA-256")
        val hashEtiqueta = sha.digest(etiqueta.toByteArray(Charsets.UTF_8))
        sha.update(hashEtiqueta)
        sha.update(hashEtiqueta)
        partes.forEach(sha::update)
        return sha.digest()
    }

    private fun entero(bytes: ByteArray) = BigInteger(1, bytes)

    private fun bytes32(n: BigInteger): ByteArray {
        val crudo = n.toByteArray()
        val conSigno = crudo.size > LARGO_CLAVE && crudo[0] == 0.toByte()
        val sinSigno = if (conSigno) crudo.copyOfRange(1, crudo.size) else crudo
        require(sinSigno.size <= LARGO_CLAVE) { "El número no cabe en 32 bytes" }
        return ByteArray(LARGO_CLAVE - sinSigno.size) + sinSigno
    }

    private fun xor(
        a: ByteArray,
        b: ByteArray,
    ) = ByteArray(a.size) { (a[it].toInt() xor b[it].toInt()).toByte() }

    private fun escalarSecreto(claveSecreta: ByteArray): BigInteger {
        require(claveSecreta.size == LARGO_CLAVE) { "La clave secreta debe medir $LARGO_CLAVE bytes" }
        val d = entero(claveSecreta)
        require(d.signum() > 0 && d < Secp256k1.N) { "Clave secreta fuera de rango" }
        return d
    }

    /** La clave pública (`x`, 32 bytes) de una [claveSecreta] válida (1 ≤ d < n). */
    fun clavePublica(claveSecreta: ByteArray): ByteArray {
        val punto = checkNotNull(Secp256k1.multiplicarG(escalarSecreto(claveSecreta))) { "Punto en el infinito" }
        return bytes32(punto.x)
    }

    /**
     * Firma [mensaje]. [aux] son 32 bytes de aleatoriedad auxiliar (los vectores oficiales los fijan; en producción, el
     * valor por defecto, aleatorio). Con la misma entrada la firma es idéntica.
     */
    fun firmar(
        mensaje: ByteArray,
        claveSecreta: ByteArray,
        aux: ByteArray = Azar.bytes(LARGO_AUX),
    ): ByteArray {
        require(aux.size == LARGO_AUX) { "aux debe medir $LARGO_AUX bytes" }
        val d0 = escalarSecreto(claveSecreta)
        val p = checkNotNull(Secp256k1.multiplicarG(d0)) { "Punto en el infinito" }
        val d = if (p.yPar) d0 else Secp256k1.N.subtract(d0)
        val px = bytes32(p.x)
        val t = xor(bytes32(d), hashEtiquetado("BIP0340/aux", aux))
        val k0 = entero(hashEtiquetado("BIP0340/nonce", t, px, mensaje)).mod(Secp256k1.N)
        check(k0.signum() != 0) { "Nonce nulo" }
        val r = checkNotNull(Secp256k1.multiplicarG(k0)) { "Punto en el infinito" }
        val k = if (r.yPar) k0 else Secp256k1.N.subtract(k0)
        val rx = bytes32(r.x)
        val e = entero(hashEtiquetado("BIP0340/challenge", rx, px, mensaje)).mod(Secp256k1.N)
        val firma = rx + bytes32(k.add(e.multiply(d)).mod(Secp256k1.N))
        check(verificar(mensaje, px, firma)) { "La firma recién hecha no valida" }
        return firma
    }

    /** True si [firma] (64 bytes) vale para [mensaje] con la [clavePublica] (32 bytes); no lanza por datos malos. */
    fun verificar(
        mensaje: ByteArray,
        clavePublica: ByteArray,
        firma: ByteArray,
    ): Boolean {
        val tamanosValidos = clavePublica.size == LARGO_CLAVE && firma.size == LARGO_FIRMA
        return tamanosValidos && comprobar(mensaje, clavePublica, firma)
    }

    /** La comprobación de BIP-340 con los tamaños ya validados. */
    private fun comprobar(
        mensaje: ByteArray,
        clavePublica: ByteArray,
        firma: ByteArray,
    ): Boolean {
        val p = Secp256k1.levantarX(entero(clavePublica))
        val r = entero(firma.copyOfRange(0, LARGO_CLAVE))
        val s = entero(firma.copyOfRange(LARGO_CLAVE, LARGO_FIRMA))
        if (p == null || r >= Secp256k1.P || s >= Secp256k1.N) return false
        val e = entero(hashEtiquetado("BIP0340/challenge", bytes32(r), clavePublica, mensaje)).mod(Secp256k1.N)
        val punto = Secp256k1.combinar(s, Secp256k1.N.subtract(e), p)
        return punto != null && punto.yPar && punto.x == r
    }
}
