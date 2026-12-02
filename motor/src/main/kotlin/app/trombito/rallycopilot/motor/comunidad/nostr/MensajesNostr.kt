package app.trombito.rallycopilot.motor.comunidad.nostr

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/**
 * Filtro de una suscripción `REQ` (NIP-01). [etiquetas] va por letra (`"t"` → `#t`). Los ids y autores admiten prefijos
 * al comparar, como pide NIP-01.
 */
data class FiltroNostr(
    val ids: List<String>? = null,
    val authors: List<String>? = null,
    val kinds: List<Int>? = null,
    val etiquetas: Map<String, List<String>> = emptyMap(),
    val since: Long? = null,
    val until: Long? = null,
    val limit: Int? = null,
) {
    fun json(): String =
        buildList {
            ids?.let { add(""""ids":${JsonNostr.lista(it)}""") }
            authors?.let { add(""""authors":${JsonNostr.lista(it)}""") }
            kinds?.let { add(""""kinds":${it.joinToString(",", "[", "]")}""") }
            etiquetas.toSortedMap().forEach { (letra, valores) ->
                add("${JsonNostr.cadena("#$letra")}:${JsonNostr.lista(valores)}")
            }
            since?.let { add(""""since":$it""") }
            until?.let { add(""""until":$it""") }
            limit?.let { add(""""limit":$it""") }
        }.joinToString(",", "{", "}")

    /** True si el [evento] cumple todas las condiciones del filtro. */
    fun coincide(evento: EventoNostr): Boolean =
        (ids == null || ids.any { evento.id.startsWith(it) }) &&
            (authors == null || authors.any { evento.pubkey.startsWith(it) }) &&
            (kinds == null || evento.kind in kinds) &&
            (since == null || evento.createdAt >= since) &&
            (until == null || evento.createdAt <= until) &&
            etiquetas.all { (letra, valores) ->
                evento.tags.any { it.size >= 2 && it[0] == letra && it[1] in valores }
            }

    companion object {
        private const val PREFIJO_ETIQUETA = "#"

        internal fun desdeElemento(elemento: JsonElement): FiltroNostr {
            val o = elemento as? JsonObject ?: throw NostrInvalido("El filtro debe ser un objeto")
            val etiquetas =
                o.entries
                    .filter { it.key.startsWith(PREFIJO_ETIQUETA) && it.key.length == 2 }
                    .associate { it.key.substring(1) to JsonNostr.textos(it.value, it.key) }
            return FiltroNostr(
                ids = o["ids"]?.let { JsonNostr.textos(it, "ids") },
                authors = o["authors"]?.let { JsonNostr.textos(it, "authors") },
                kinds = o["kinds"]?.let { k -> enteros(k).map { it.toInt() } },
                etiquetas = etiquetas,
                since = if ("since" in o) JsonNostr.entero(o, "since") else null,
                until = if ("until" in o) JsonNostr.entero(o, "until") else null,
                limit = if ("limit" in o) JsonNostr.entero(o, "limit").toInt() else null,
            )
        }

        private fun enteros(elemento: JsonElement): List<Long> {
            val lista = elemento as? JsonArray ?: throw NostrInvalido("'kinds' debe ser una lista")
            return lista.map { enteroONulo(it) ?: throw NostrInvalido("'kinds' solo admite enteros") }
        }

        private fun enteroONulo(elemento: JsonElement): Long? {
            val p = elemento as? JsonPrimitive
            return if (p == null || p.isString) null else p.content.toLongOrNull()
        }
    }
}

/** Lo que el cliente envía al relay (NIP-01). */
sealed interface MensajeCliente {
    fun json(): String

    /** `["EVENT", evento]`: publicar. */
    data class Publicar(
        val evento: EventoNostr,
    ) : MensajeCliente {
        override fun json(): String = """["EVENT",${evento.json()}]"""
    }

    /** `["REQ", id, filtros…]`: suscribirse. */
    data class Suscribir(
        val suscripcion: String,
        val filtros: List<FiltroNostr>,
    ) : MensajeCliente {
        override fun json(): String =
            (listOf("\"REQ\"", JsonNostr.cadena(suscripcion)) + filtros.map { it.json() }).joinToString(",", "[", "]")
    }

    /** `["CLOSE", id]`: cerrar la suscripción. */
    data class Cerrar(
        val suscripcion: String,
    ) : MensajeCliente {
        override fun json(): String = """["CLOSE",${JsonNostr.cadena(suscripcion)}]"""
    }

    companion object {
        /** Lee un mensaje del cliente (lo usan los relays falsos de las pruebas). */
        fun leer(texto: String): MensajeCliente {
            val lista = JsonNostr.analizar(texto) as? JsonArray ?: throw NostrInvalido("Se esperaba una lista")
            val tipo = (lista.firstOrNull() as? JsonPrimitive)?.takeIf { it.isString }?.content
            return when (tipo) {
                "EVENT" -> {
                    Publicar(EventoNostr.desdeElemento(lista.elemento(1)))
                }

                "REQ" -> {
                    Suscribir(
                        lista.texto(1),
                        lista.drop(2).map { FiltroNostr.desdeElemento(it) },
                    )
                }

                "CLOSE" -> {
                    Cerrar(lista.texto(1))
                }

                else -> {
                    throw NostrInvalido("Mensaje de cliente desconocido")
                }
            }
        }
    }
}

/** Lo que el relay envía al cliente (NIP-01). */
sealed interface MensajeRelay {
    fun json(): String

    /** `["EVENT", suscripción, evento]`. */
    data class Evento(
        val suscripcion: String,
        val evento: EventoNostr,
    ) : MensajeRelay {
        override fun json(): String = """["EVENT",${JsonNostr.cadena(suscripcion)},${evento.json()}]"""
    }

    /** `["OK", id, aceptado, motivo]`: respuesta a una publicación; [motivo] lleva prefijos como `duplicate:`. */
    data class Respuesta(
        val id: String,
        val aceptado: Boolean,
        val motivo: String,
    ) : MensajeRelay {
        override fun json(): String = """["OK","$id",$aceptado,${JsonNostr.cadena(motivo)}]"""
    }

    /** `["EOSE", suscripción]`: fin de lo almacenado. */
    data class FinAlmacenados(
        val suscripcion: String,
    ) : MensajeRelay {
        override fun json(): String = """["EOSE",${JsonNostr.cadena(suscripcion)}]"""
    }

    /** `["NOTICE", texto]`: aviso legible. */
    data class Aviso(
        val texto: String,
    ) : MensajeRelay {
        override fun json(): String = """["NOTICE",${JsonNostr.cadena(texto)}]"""
    }

    /** `["CLOSED", suscripción, motivo]`: el relay cierra la suscripción (p. ej. `restricted:`). */
    data class Cerrada(
        val suscripcion: String,
        val motivo: String,
    ) : MensajeRelay {
        override fun json(): String = """["CLOSED",${JsonNostr.cadena(suscripcion)},${JsonNostr.cadena(motivo)}]"""
    }

    /** Un tipo que no usamos (`AUTH`, `COUNT`…): se ignora. */
    data class Desconocido(
        val tipo: String,
    ) : MensajeRelay {
        override fun json(): String = """["${tipo.filter { it.isLetterOrDigit() }}"]"""
    }

    companion object {
        private const val POSICION_MOTIVO_OK = 3

        /** @throws NostrInvalido si el texto no es un mensaje de relay bien formado. */
        fun leer(texto: String): MensajeRelay {
            val lista = JsonNostr.analizar(texto) as? JsonArray ?: throw NostrInvalido("Se esperaba una lista")
            val tipo = (lista.firstOrNull() as? JsonPrimitive)?.takeIf { it.isString }?.content
            return when (tipo) {
                null -> throw NostrInvalido("Mensaje sin tipo")
                "EVENT" -> Evento(lista.texto(1), EventoNostr.desdeElemento(lista.elemento(2)))
                "OK" -> Respuesta(lista.texto(1), lista.logico(2), lista.textoOpcional(POSICION_MOTIVO_OK))
                "EOSE" -> FinAlmacenados(lista.texto(1))
                "NOTICE" -> Aviso(lista.texto(1))
                "CLOSED" -> Cerrada(lista.texto(1), lista.textoOpcional(2))
                else -> Desconocido(tipo)
            }
        }
    }
}

private fun JsonArray.elemento(indice: Int): JsonElement =
    getOrNull(indice) ?: throw NostrInvalido("Falta el campo $indice del mensaje")

private fun JsonArray.texto(indice: Int): String {
    val p = elemento(indice) as? JsonPrimitive
    if (p == null || !p.isString) throw NostrInvalido("El campo $indice debe ser un texto")
    return p.content
}

private fun JsonArray.textoOpcional(indice: Int): String = if (getOrNull(indice) == null) "" else texto(indice)

private fun JsonArray.logico(indice: Int): Boolean {
    val p = elemento(indice) as? JsonPrimitive
    if (p == null || p.isString) throw NostrInvalido("El campo $indice debe ser verdadero o falso")
    return p.booleanOrNull ?: throw NostrInvalido("El campo $indice debe ser verdadero o falso")
}
