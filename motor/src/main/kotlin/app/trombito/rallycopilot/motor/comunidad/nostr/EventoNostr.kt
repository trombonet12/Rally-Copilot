package app.trombito.rallycopilot.motor.comunidad.nostr

import app.trombito.rallycopilot.motor.comunidad.Azar
import app.trombito.rallycopilot.motor.comunidad.ComunidadInvalida
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.security.MessageDigest

/** Un mensaje, evento o filtro de Nostr que no es utilizable (JSON ilegible, campos malos, firma que no valida). */
class NostrInvalido(
    mensaje: String,
    causa: Throwable? = null,
) : ComunidadInvalida(mensaje, causa)

/** Hexadecimal en minúsculas, el de Nostr (ids, claves públicas y firmas). */
internal object Hex {
    private const val RADIX_HEX = 16
    private val MINUSCULAS = Regex("^[0-9a-f]*$")

    fun codificar(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    fun esHex(
        texto: String,
        largoBytes: Int,
    ): Boolean = texto.length == largoBytes * 2 && MINUSCULAS.matches(texto)

    fun decodificar(texto: String): ByteArray {
        require(texto.length % 2 == 0 && MINUSCULAS.matches(texto)) { "Hexadecimal no válido" }
        return ByteArray(texto.length / 2) { texto.substring(it * 2, it * 2 + 2).toInt(RADIX_HEX).toByte() }
    }
}

/**
 * JSON de NIP-01 al detalle. Los textos solo escapan `"`, `\`, salto de línea, retorno, tabulador, retroceso y salto
 * de página; **cualquier otro carácter va tal cual**. La serialización que se hashea para el id depende de esto
 * byte a byte.
 */
internal object JsonNostr {
    fun cadena(texto: String): String =
        buildString {
            append('"')
            for (c in texto) {
                when (c) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    '\b' -> append("\\b")
                    '\u000C' -> append("\\f")
                    else -> append(c)
                }
            }
            append('"')
        }

    fun lista(textos: List<String>): String = textos.joinToString(",", "[", "]") { cadena(it) }

    fun etiquetas(etiquetas: List<List<String>>): String = etiquetas.joinToString(",", "[", "]") { lista(it) }

    fun analizar(texto: String): JsonElement =
        try {
            Json.parseToJsonElement(texto)
        } catch (e: IllegalArgumentException) {
            throw NostrInvalido("JSON ilegible: ${e.message}", e)
        }

    fun cadena(
        objeto: JsonObject,
        clave: String,
    ): String {
        val p = objeto[clave] as? JsonPrimitive
        if (p == null || !p.isString) throw NostrInvalido("'$clave' debe ser un texto")
        return p.content
    }

    fun entero(
        objeto: JsonObject,
        clave: String,
    ): Long {
        val p = objeto[clave] as? JsonPrimitive
        if (p == null || p.isString) throw NostrInvalido("'$clave' debe ser un número entero")
        return p.longOrNull ?: throw NostrInvalido("'$clave' debe ser un número entero")
    }

    fun textos(
        elemento: JsonElement?,
        nombre: String,
    ): List<String> {
        val lista = elemento as? JsonArray ?: throw NostrInvalido("'$nombre' debe ser una lista")
        return lista.map { x ->
            val p = x as? JsonPrimitive
            if (p == null || !p.isString) throw NostrInvalido("'$nombre' solo admite textos")
            p.content
        }
    }
}

/**
 * Evento Nostr (NIP-01): `id` = SHA-256 de `[0,pubkey,created_at,kind,tags,content]` serializado sin espacios, y
 * `sig` = firma BIP-340 del id. Todo en hexadecimal minúsculo.
 */
data class EventoNostr(
    val id: String,
    val pubkey: String,
    val createdAt: Long,
    val kind: Int,
    val tags: List<List<String>>,
    val content: String,
    val sig: String,
) {
    /** El JSON del evento tal como viaja en `["EVENT",…]`. */
    fun json(): String =
        """{"id":"$id","pubkey":"$pubkey","created_at":$createdAt,"kind":$kind,"tags":${JsonNostr.etiquetas(tags)},""" +
            """"content":${JsonNostr.cadena(content)},"sig":"$sig"}"""

    /** El primer valor de la etiqueta [nombre] (`["d","x"]` → `"x"`), o null si no está. */
    fun etiqueta(nombre: String): String? = tags.firstOrNull { it.size >= 2 && it[0] == nombre }?.get(1)

    /** True si el `id` es el hash de los demás campos (no mira la firma). */
    fun idCorrecto(): Boolean = id == calcularId(pubkey, createdAt, kind, tags, content)

    /** True si el id es correcto **y** la firma vale para esa clave pública. */
    fun valido(): Boolean =
        Hex.esHex(id, ID_BYTES) &&
            Hex.esHex(pubkey, SchnorrBip340.LARGO_CLAVE) &&
            Hex.esHex(sig, SchnorrBip340.LARGO_FIRMA) &&
            idCorrecto() &&
            SchnorrBip340.verificar(Hex.decodificar(id), Hex.decodificar(pubkey), Hex.decodificar(sig))

    companion object {
        const val ID_BYTES = 32

        /** La serialización NIP-01 que se hashea. */
        fun serializar(
            pubkey: String,
            createdAt: Long,
            kind: Int,
            tags: List<List<String>>,
            content: String,
        ): String =
            "[0,${JsonNostr.cadena(pubkey)},$createdAt,$kind,${JsonNostr.etiquetas(tags)},${JsonNostr.cadena(content)}]"

        fun calcularId(
            pubkey: String,
            createdAt: Long,
            kind: Int,
            tags: List<List<String>>,
            content: String,
        ): String {
            val texto = serializar(pubkey, createdAt, kind, tags, content)
            return Hex.codificar(MessageDigest.getInstance("SHA-256").digest(texto.toByteArray(Charsets.UTF_8)))
        }

        /** Crea y firma un evento con la [claveSecreta] (32 bytes). [aux] solo se fija en los tests. */
        @Suppress("LongParameterList") // los campos de NIP-01 más la clave y el aleatorio de la firma
        fun crear(
            claveSecreta: ByteArray,
            createdAt: Long,
            kind: Int,
            tags: List<List<String>>,
            content: String,
            aux: ByteArray = Azar.bytes(SchnorrBip340.LARGO_CLAVE),
        ): EventoNostr {
            val pubkey = Hex.codificar(SchnorrBip340.clavePublica(claveSecreta))
            val id = calcularId(pubkey, createdAt, kind, tags, content)
            val firma = SchnorrBip340.firmar(Hex.decodificar(id), claveSecreta, aux)
            return EventoNostr(id, pubkey, createdAt, kind, tags, content, Hex.codificar(firma))
        }

        /** Lee un evento de su JSON; ignora los campos de más. No verifica id ni firma: usa [valido]. */
        fun desdeJson(texto: String): EventoNostr = desdeElemento(JsonNostr.analizar(texto))

        internal fun desdeElemento(elemento: JsonElement): EventoNostr {
            val o = elemento as? JsonObject ?: throw NostrInvalido("El evento debe ser un objeto")
            val id = JsonNostr.cadena(o, "id")
            val pubkey = JsonNostr.cadena(o, "pubkey")
            val sig = JsonNostr.cadena(o, "sig")
            exigir(Hex.esHex(id, ID_BYTES), "Id de evento no válido")
            exigir(Hex.esHex(pubkey, SchnorrBip340.LARGO_CLAVE), "pubkey no válida")
            exigir(Hex.esHex(sig, SchnorrBip340.LARGO_FIRMA), "Firma con formato no válido")
            val kind = JsonNostr.entero(o, "kind")
            exigir(kind in 0..MAX_KIND, "kind fuera de rango")
            val etiquetas =
                (o["tags"] as? JsonArray ?: throw NostrInvalido("'tags' debe ser una lista")).map {
                    JsonNostr.textos(it, "tags")
                }
            return EventoNostr(
                id = id,
                pubkey = pubkey,
                createdAt = JsonNostr.entero(o, "created_at"),
                kind = kind.toInt(),
                tags = etiquetas,
                content = JsonNostr.cadena(o, "content"),
                sig = sig,
            )
        }

        private fun exigir(
            condicion: Boolean,
            mensaje: String,
        ) {
            if (!condicion) throw NostrInvalido(mensaje)
        }

        private const val MAX_KIND = 65_535L
    }
}
