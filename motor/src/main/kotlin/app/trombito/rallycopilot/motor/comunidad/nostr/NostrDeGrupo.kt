package app.trombito.rallycopilot.motor.comunidad.nostr

import app.trombito.rallycopilot.motor.comunidad.Azar
import app.trombito.rallycopilot.motor.comunidad.Base64Url
import app.trombito.rallycopilot.motor.comunidad.Hkdf
import app.trombito.rallycopilot.motor.comunidad.MensajeGrupo
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Cómo viaja un grupo por Nostr, derivado solo de la clave del grupo (H39):
 * - **Identidad Nostr del grupo**: la clave secreta es `HKDF-SHA256(clave del grupo, sin sal, info
 *   "rallycopilot-nostr-v1")`. Todos los miembros comparten esa clave, así que nadie expone su identidad en el relay ni
 *   se puede perfilar a un piloto por su clave pública.
 * - **Evento**: `kind` 30078 (direccionable, un evento por `d`); `content` = el [MensajeGrupo] cifrado; etiqueta `d` =
 *   `b64u(HMAC-SHA256(clave del grupo, content))` (publicar dos veces el mismo mensaje lo reemplaza, no lo duplica);
 *   etiqueta `t` = 16 hex de `HMAC-SHA256(clave del grupo, "tema")` (para suscribirse sin revelar el grupo); y
 *   `expiration` (NIP-40) a [VIDA_S] segundos de `created_at`.
 * Quien no conoce la clave del grupo no puede ni leer el contenido ni encontrar los eventos por tema.
 */
class NostrDeGrupo(
    claveGrupo: ByteArray,
) {
    private val clave = claveGrupo.copyOf()

    init {
        require(clave.size == MensajeGrupo.LARGO_CLAVE_GRUPO) {
            "La clave del grupo debe medir ${MensajeGrupo.LARGO_CLAVE_GRUPO} bytes"
        }
    }

    private val claveSecreta: ByteArray = Hkdf.derivar(clave, null, INFO, SchnorrBip340.LARGO_CLAVE)

    /** Clave pública Nostr del grupo (64 hex): el `pubkey` de todos sus eventos. */
    val clavePublica: String = Hex.codificar(SchnorrBip340.clavePublica(claveSecreta))

    /** Valor de la etiqueta `t`: 16 hex que identifican al grupo solo para quien tiene su clave. */
    val tema: String = Hex.codificar(hmac("tema".toByteArray(Charsets.UTF_8)).copyOf(TEMA_BYTES))

    private fun hmac(datos: ByteArray): ByteArray =
        Mac
            .getInstance(HMAC)
            .apply { init(SecretKeySpec(clave, HMAC)) }
            .doFinal(datos)

    /** Valor de la etiqueta `d` de un [contenido]. */
    fun etiquetaD(contenido: String): String = Base64Url.codificar(hmac(contenido.toByteArray(Charsets.UTF_8)))

    /**
     * Evento firmado que lleva [contenido] (un mensaje de grupo cifrado) con `created_at` = [creadoEnS] (segundos del
     * reloj del sistema: la sincronía no necesita precisión). [aux] solo se fija en los tests.
     */
    fun evento(
        contenido: String,
        creadoEnS: Long,
        aux: ByteArray = Azar.bytes(SchnorrBip340.LARGO_CLAVE),
    ): EventoNostr =
        EventoNostr.crear(
            claveSecreta = claveSecreta,
            createdAt = creadoEnS,
            kind = KIND,
            tags =
                listOf(
                    listOf("d", etiquetaD(contenido)),
                    listOf("t", tema),
                    listOf("expiration", (creadoEnS + VIDA_S).toString()),
                ),
            content = contenido,
            aux = aux,
        )

    /** Filtro para pedir los eventos del grupo; con [desde] solo los de `created_at` ≥ [desde]. */
    fun filtro(
        desde: Long? = null,
        limite: Int = LIMITE_POR_DEFECTO,
    ): FiltroNostr =
        FiltroNostr(
            authors = listOf(clavePublica),
            kinds = listOf(KIND),
            etiquetas = mapOf("t" to listOf(tema)),
            since = desde,
            limit = limite,
        )

    /**
     * El contenido de un [evento] recibido si es de este grupo y está íntegro; null si no. Exige: `kind` 30078, la
     * clave pública del grupo, la etiqueta `t` del grupo, `d` = HMAC del contenido, contenido base64url de tamaño
     * razonable, que no haya caducado a las [ahoraS] y, con [verificarFirma], el id y la firma BIP-340 correctos (es
     * lo más caro: dos multiplicaciones de curva; quien ya conoce el `d` puede saltársela).
     */
    fun contenido(
        evento: EventoNostr,
        ahoraS: Long,
        verificarFirma: Boolean = true,
    ): String? {
        val contenido = evento.content
        val caducidad = evento.etiqueta("expiration")?.let { it.toLongOrNull() ?: return null }
        val correcto =
            evento.kind == KIND &&
                evento.pubkey == clavePublica &&
                evento.etiqueta("t") == tema &&
                contenido.length in 1..MAX_CONTENIDO &&
                CONTENIDO.matches(contenido) &&
                evento.etiqueta("d") == etiquetaD(contenido) &&
                (caducidad == null || caducidad > ahoraS) &&
                (!verificarFirma || evento.valido())
        return if (correcto) contenido else null
    }

    companion object {
        /** Evento direccionable de aplicación (NIP-78, rango 30000–39999 de NIP-01). */
        const val KIND = 30_078

        /** 30 días en segundos: lo que dura un evento en el relay (NIP-40). */
        const val VIDA_S = 30L * 24 * 3600

        const val LIMITE_POR_DEFECTO = 500
        const val MAX_CONTENIDO = 65_536
        private const val TEMA_BYTES = 8
        private const val HMAC = "HmacSHA256"
        private val INFO = "rallycopilot-nostr-v1".toByteArray(Charsets.UTF_8)
        private val CONTENIDO = Regex("^[A-Za-z0-9_-]+$")
    }
}
