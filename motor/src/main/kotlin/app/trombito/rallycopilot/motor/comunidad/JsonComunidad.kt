package app.trombito.rallycopilot.motor.comunidad

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.security.SecureRandom

/** Base de los errores de datos recibidos de otros móviles (invitación, pasada, mensaje o paquete no válidos). */
open class ComunidadInvalida(
    mensaje: String,
    causa: Throwable? = null,
) : Exception(mensaje, causa)

/** Bytes aleatorios criptográficos (claves, ids y nonces); en los tests se inyectan valores fijos. */
internal object Azar {
    private val generador = SecureRandom()

    fun bytes(cantidad: Int): ByteArray = ByteArray(cantidad).also(generador::nextBytes)
}

/** Escritura determinista de JSON a mano: sin espacios y con un único escapado posible. */
internal object JsonCanonico {
    private const val PRIMER_IMPRIMIBLE = 0x20
    private const val RADIX_HEX = 16
    private const val DIGITOS_UNICODE = 4

    private fun escapeUnicode(c: Char): String = "\\u" + c.code.toString(RADIX_HEX).padStart(DIGITOS_UNICODE, '0')

    /** [texto] como cadena JSON entre comillas: escapa `"`, `\` y los controles; el resto va literal en UTF-8. */
    fun cadena(texto: String): String =
        buildString {
            append('"')
            for (c in texto) {
                when {
                    c == '"' -> {
                        append("\\\"")
                    }

                    c == '\\' -> {
                        append("\\\\")
                    }

                    c.code < PRIMER_IMPRIMIBLE -> {
                        append(escapeUnicode(c))
                    }

                    else -> {
                        append(c)
                    }
                }
            }
            append('"')
        }
}

/** Lectura estricta de un objeto JSON: tipos exactos y errores del dominio mediante [fallo]. */
internal class CamposJson(
    private val objeto: JsonObject,
    private val fallo: (String) -> Exception,
) {
    /** El objeto tiene exactamente estas claves (ni más ni menos). */
    fun exigirClaves(vararg esperadas: String) {
        if (objeto.keys != esperadas.toSet()) throw fallo("Claves inesperadas: ${objeto.keys.sorted()}")
    }

    fun cadena(clave: String): String {
        val p = objeto[clave] as? JsonPrimitive
        if (p == null || !p.isString) throw fallo("'$clave' debe ser un texto")
        return p.content
    }

    fun entero(clave: String): Long = enteroDe(objeto[clave], clave, fallo)

    fun lista(clave: String): JsonArray = objeto[clave] as? JsonArray ?: throw fallo("'$clave' debe ser una lista")

    fun objeto(clave: String): JsonObject = objeto[clave] as? JsonObject ?: throw fallo("'$clave' debe ser un objeto")

    companion object {
        fun enteroDe(
            elemento: JsonElement?,
            nombre: String,
            fallo: (String) -> Exception,
        ): Long {
            val p = elemento as? JsonPrimitive
            if (p == null || p.isString) throw fallo("'$nombre' debe ser un número entero")
            return p.longOrNull ?: throw fallo("'$nombre' debe ser un número entero")
        }

        fun leerObjeto(
            texto: String,
            fallo: (String) -> Exception,
        ): JsonObject {
            val elemento =
                try {
                    Json.parseToJsonElement(texto)
                } catch (e: IllegalArgumentException) {
                    throw fallo("JSON ilegible: ${e.message}").also { it.addSuppressed(e) }
                }
            return elemento as? JsonObject ?: throw fallo("Se esperaba un objeto JSON")
        }

        fun leer(
            texto: String,
            fallo: (String) -> Exception,
        ): CamposJson = CamposJson(leerObjeto(texto, fallo), fallo)
    }
}
