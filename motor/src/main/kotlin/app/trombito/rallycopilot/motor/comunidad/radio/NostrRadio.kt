package app.trombito.rallycopilot.motor.comunidad.radio

import app.trombito.rallycopilot.motor.comunidad.Azar
import app.trombito.rallycopilot.motor.comunidad.Hkdf
import app.trombito.rallycopilot.motor.comunidad.MensajeGrupo
import app.trombito.rallycopilot.motor.comunidad.nostr.EventoNostr
import app.trombito.rallycopilot.motor.comunidad.nostr.FiltroNostr
import app.trombito.rallycopilot.motor.comunidad.nostr.SchnorrBip340
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Cómo viaja la radio de un grupo por Nostr (H47): igual que la sesión en vivo, con la identidad Nostr compartida del
 * grupo (la misma `pubkey` que `NostrDeGrupo`: `HKDF(clave del grupo, info "rallycopilot-nostr-v1")`), un `kind`
 * efímero propio ([KIND]: el relay lo reenvía a los suscritos y no lo guarda) y la etiqueta `t` =
 * 16 hex de `HMAC-SHA256(clave del grupo, "radio")`. `content` = la [NotaRadio] cifrada con [CifradoRadio]. Quien no
 * conoce la clave del grupo no puede ni leerla ni encontrarla por tema.
 */
class NostrRadio(
    claveGrupo: ByteArray,
) {
    private val clave = claveGrupo.copyOf()

    init {
        require(clave.size == MensajeGrupo.LARGO_CLAVE_GRUPO) {
            "La clave del grupo debe medir ${MensajeGrupo.LARGO_CLAVE_GRUPO} bytes"
        }
    }

    private val claveSecreta: ByteArray = Hkdf.derivar(clave, null, INFO_IDENTIDAD, SchnorrBip340.LARGO_CLAVE)

    /** Clave pública Nostr del grupo (64 hex): el `pubkey` de todos sus eventos. */
    val clavePublica: String = hex(SchnorrBip340.clavePublica(claveSecreta))

    /** Valor de la etiqueta `t` de la radio: 16 hex que identifican la radio del grupo solo para quien tiene su clave. */
    val tema: String = hex(hmac("radio".toByteArray(Charsets.UTF_8)).copyOf(TEMA_BYTES))

    /**
     * Evento efímero firmado con [contenido] (una nota cifrada). [creadoEnS] debería ser la hora de ahora: strfry
     * rechaza efímeros con más de 60 s de desfase. [aux] solo se fija en los tests.
     * @throws IllegalArgumentException si [contenido] pasa de [LimitesRadio.MAX_CONTENIDO_BYTES].
     */
    fun evento(
        contenido: String,
        creadoEnS: Long,
        aux: ByteArray = Azar.bytes(SchnorrBip340.LARGO_CLAVE),
    ): EventoNostr {
        require(contenido.length <= LimitesRadio.MAX_CONTENIDO_BYTES) { "Contenido demasiado grande" }
        return EventoNostr.crear(claveSecreta, creadoEnS, KIND, listOf(listOf("t", tema)), contenido, aux)
    }

    /** Filtro para recibir la radio del grupo desde [desdeS] (s). */
    fun filtro(desdeS: Long? = null): FiltroNostr =
        FiltroNostr(
            authors = listOf(clavePublica),
            kinds = listOf(KIND),
            etiquetas = mapOf("t" to listOf(tema)),
            since = desdeS,
        )

    /**
     * El contenido de un evento recibido si es de la radio de este grupo (`kind`, clave pública y etiqueta `t`), de
     * tamaño admitido y base64url; null si no. La firma solo se comprueba con [verificarFirma]: el GCM del contenido ya
     * prueba que lo escribió alguien con la clave del grupo.
     */
    fun contenido(
        evento: EventoNostr,
        verificarFirma: Boolean = false,
    ): String? {
        val contenido = evento.content
        val correcto =
            evento.kind == KIND &&
                evento.pubkey == clavePublica &&
                evento.etiqueta("t") == tema &&
                contenido.length in 1..LimitesRadio.MAX_CONTENIDO_BYTES &&
                CONTENIDO.matches(contenido) &&
                (!verificarFirma || evento.valido())
        return if (correcto) contenido else null
    }

    private fun hmac(datos: ByteArray): ByteArray =
        Mac
            .getInstance(HMAC)
            .apply { init(SecretKeySpec(clave, HMAC)) }
            .doFinal(datos)

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    companion object {
        /** Evento efímero de la radio (rango 20000–29999 de NIP-01: no se guarda); el siguiente al de la sesión en vivo. */
        const val KIND = 21_778

        private const val TEMA_BYTES = 8
        private const val HMAC = "HmacSHA256"
        private val INFO_IDENTIDAD = "rallycopilot-nostr-v1".toByteArray(Charsets.UTF_8)
        private val CONTENIDO = Regex("^[A-Za-z0-9_-]+$")
    }
}
