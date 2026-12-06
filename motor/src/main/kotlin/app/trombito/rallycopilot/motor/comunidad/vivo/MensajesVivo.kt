package app.trombito.rallycopilot.motor.comunidad.vivo

import app.trombito.rallycopilot.motor.comunidad.CamposJson
import app.trombito.rallycopilot.motor.comunidad.ComunidadInvalida
import app.trombito.rallycopilot.motor.comunidad.JsonCanonico
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.RANGO_LATITUD
import app.trombito.rallycopilot.motor.geo.RANGO_LONGITUD
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.util.Locale

/** Un mensaje de la sesión en vivo no es utilizable (JSON ilegible, claves o valores fuera de contrato). */
class MensajeVivoInvalido(
    mensaje: String,
    causa: Throwable? = null,
) : ComunidadInvalida(mensaje, causa)

/**
 * Lo que viaja dentro de un evento Nostr efímero de la sesión en vivo (ya descifrado). JSON compacto con la clave
 * `k` como tipo: `p` posición, `c` convocatoria, `u` unión, `o` orden, `f` fin, `l` cesión del liderazgo.
 */
sealed interface MensajeVivo {
    /** JSON compacto, sin espacios. */
    fun json(): String

    companion object {
        /** @throws MensajeVivoInvalido si el texto no es un mensaje válido. */
        fun desdeJson(texto: String): MensajeVivo = CodecVivo.leer(texto)
    }
}

/** Celda de la rejilla en la que va un coche y el tiempo (ms) que lleva en ella. */
data class CeldaParcial(
    val celda: String,
    val tiempoParcialMs: Long,
)

/**
 * Posición de un coche en la sesión. [lat] y [lon] se envían con 5 decimales (~1 m); [rumboGrados] va en 0..359 y
 * [kmh] es entero. [progresoM] son los metros recorridos sobre la ruta del líder (null en libre o sin ajustar) y
 * [celdaActual] la celda en la que va con su tiempo parcial (null si no hay). Con un autor de 64 hex y una celda de
 * ≤ 20 caracteres el JSON ocupa menos de 200 bytes.
 */
data class PosicionCompartida(
    val autor: String,
    val tMs: Long,
    val lat: Double,
    val lon: Double,
    val rumboGrados: Int,
    val kmh: Int,
    val progresoM: Int? = null,
    val celdaActual: CeldaParcial? = null,
) : MensajeVivo {
    init {
        require(autor.isNotBlank()) { "Autor vacío" }
        require(lat in RANGO_LATITUD) { "Latitud fuera de rango: $lat" }
        require(lon in RANGO_LONGITUD) { "Longitud fuera de rango: $lon" }
        require(rumboGrados in 0 until VUELTA) { "Rumbo fuera de 0..359: $rumboGrados" }
        require(kmh >= 0) { "Velocidad negativa: $kmh" }
        require(progresoM == null || progresoM >= 0) { "Progreso negativo: $progresoM" }
        require(celdaActual == null || celdaActual.tiempoParcialMs >= 0) { "Tiempo parcial negativo" }
    }

    val punto: PuntoGeo get() = PuntoGeo(lat, lon)

    override fun json(): String =
        buildString {
            append("""{"k":"p","a":""").append(JsonCanonico.cadena(autor))
            append(""","t":""").append(tMs)
            append(""","y":""").append(CodecVivo.decimal5(lat))
            append(""","x":""").append(CodecVivo.decimal5(lon))
            append(""","r":""").append(rumboGrados)
            append(""","v":""").append(kmh)
            if (progresoM != null) append(""","p":""").append(progresoM)
            if (celdaActual != null) {
                append(""","c":""").append(JsonCanonico.cadena(celdaActual.celda))
                append(""","m":""").append(celdaActual.tiempoParcialMs)
            }
            append('}')
        }

    companion object {
        const val VUELTA = 360

        /** Tamaño máximo del JSON de una posición con los campos habituales (autor de 64 hex, celda ≤ 20). */
        const val MAX_BYTES = 200
    }
}

/**
 * El grupo sale junto: [lider] (autor) y, si la hay, la ruta guiada como polyline (precisión 1e6). La repite el líder
 * *actual* cada 30 s, así que también dice quién lidera si cambió la cesión (las posiciones no lo llevan: no caben en
 * sus 200 bytes).
 */
data class Convocatoria(
    val sesionId: String,
    val grupoId: String,
    val lider: String,
    val rutaPolyline: String? = null,
) : MensajeVivo {
    init {
        exigirSesionId(sesionId)
        require(grupoId.isNotBlank()) { "Grupo vacío" }
        require(lider.isNotBlank()) { "Líder vacío" }
        require(rutaPolyline == null || rutaPolyline.isNotEmpty()) { "Ruta vacía" }
    }

    override fun json(): String =
        buildString {
            append("""{"k":"c","s":""").append(JsonCanonico.cadena(sesionId))
            append(""","g":""").append(JsonCanonico.cadena(grupoId))
            append(""","l":""").append(JsonCanonico.cadena(lider))
            if (rutaPolyline != null) append(""","r":""").append(JsonCanonico.cadena(rutaPolyline))
            append('}')
        }
}

/** [autor] se une a la sesión [sesionId]. */
data class Union(
    val sesionId: String,
    val autor: String,
) : MensajeVivo {
    init {
        exigirSesionId(sesionId)
        require(autor.isNotBlank()) { "Autor vacío" }
    }

    override fun json(): String = """{"k":"u","s":${JsonCanonico.cadena(sesionId)},"a":${JsonCanonico.cadena(autor)}}"""
}

/** Nuevo orden de la fila: [autores] de primero a último, sin repetidos. */
data class Orden(
    val sesionId: String,
    val autores: List<String>,
) : MensajeVivo {
    init {
        exigirSesionId(sesionId)
        require(autores.isNotEmpty()) { "Orden sin autores" }
        require(autores.all { it.isNotBlank() }) { "Autor vacío" }
        require(autores.toSet().size == autores.size) { "Autores repetidos" }
    }

    override fun json(): String {
        val lista = autores.joinToString(",") { JsonCanonico.cadena(it) }
        return """{"k":"o","s":${JsonCanonico.cadena(sesionId)},"a":[$lista]}"""
    }
}

/** [autor] termina la sesión (al terminarla el líder, acaba para todos: lo decide quien consume). */
data class Fin(
    val sesionId: String,
    val autor: String,
) : MensajeVivo {
    init {
        exigirSesionId(sesionId)
        require(autor.isNotBlank()) { "Autor vacío" }
    }

    override fun json(): String = """{"k":"f","s":${JsonCanonico.cadena(sesionId)},"a":${JsonCanonico.cadena(autor)}}"""
}

/**
 * El liderazgo de la sesión [sesionId] pasa de [de] (el líder que lo cede, o el que se da por perdido en una toma
 * automática) a [a]. Lo publica quien cede, o quien va a tomarlo si el líder lleva más de 2 min sin señal; quien lo
 * consume decide si vale con [LiderazgoSesion].
 */
data class CederLiderazgo(
    val sesionId: String,
    val de: String,
    val a: String,
) : MensajeVivo {
    init {
        exigirSesionId(sesionId)
        require(de.isNotBlank()) { "Líder saliente vacío" }
        require(a.isNotBlank()) { "Líder entrante vacío" }
        require(de != a) { "El líder no puede cederse a sí mismo" }
    }

    override fun json(): String =
        """{"k":"l","s":${JsonCanonico.cadena(
            sesionId,
        )},"d":${JsonCanonico.cadena(de)},"a":${JsonCanonico.cadena(a)}}"""
}

private val SESION_ID = Regex("[0-9a-f]{16}")

private fun exigirSesionId(sesionId: String) {
    require(SESION_ID.matches(sesionId)) { "El id de sesión son 16 hex en minúsculas: $sesionId" }
}

/** Escritura y lectura estricta del JSON de [MensajeVivo]. */
internal object CodecVivo {
    private const val DECIMALES = 5

    private val CLAVES_POSICION = setOf("k", "a", "t", "y", "x", "r", "v", "p", "c", "m")
    private val OBLIGATORIAS_POSICION = setOf("k", "a", "t", "y", "x", "r", "v")
    private val OBLIGATORIAS_CONVOCATORIA = setOf("k", "s", "g", "l")
    private val CLAVES_CONVOCATORIA = OBLIGATORIAS_CONVOCATORIA + "r"

    /** [valor] con 5 decimales y sin ceros finales (`39.5`, `2.65012`, `0`). */
    fun decimal5(valor: Double): String {
        val texto = String.format(Locale.ROOT, "%.${DECIMALES}f", valor)
        val recortado = if ('.' in texto) texto.trimEnd('0').trimEnd('.') else texto
        return if (recortado == "-0") "0" else recortado
    }

    private fun fallo(motivo: String): MensajeVivoInvalido = MensajeVivoInvalido(motivo)

    fun leer(texto: String): MensajeVivo {
        val objeto = CamposJson.leerObjeto(texto, ::fallo)
        val campos = CamposJson(objeto, ::fallo)
        return try {
            when (val tipo = campos.cadena("k")) {
                "p" -> {
                    posicion(objeto, campos)
                }

                "c" -> {
                    convocatoria(objeto, campos)
                }

                "u" -> {
                    soloClaves(objeto, "k", "s", "a")
                    Union(campos.cadena("s"), campos.cadena("a"))
                }

                "o" -> {
                    soloClaves(objeto, "k", "s", "a")
                    Orden(campos.cadena("s"), autores(campos))
                }

                "f" -> {
                    soloClaves(objeto, "k", "s", "a")
                    Fin(campos.cadena("s"), campos.cadena("a"))
                }

                "l" -> {
                    soloClaves(objeto, "k", "s", "d", "a")
                    CederLiderazgo(campos.cadena("s"), campos.cadena("d"), campos.cadena("a"))
                }

                else -> {
                    throw fallo("Tipo de mensaje desconocido: $tipo")
                }
            }
        } catch (e: IllegalArgumentException) {
            throw MensajeVivoInvalido("Valores fuera de contrato: ${e.message}", e)
        }
    }

    private fun soloClaves(
        objeto: JsonObject,
        vararg esperadas: String,
    ) {
        if (objeto.keys != esperadas.toSet()) throw fallo("Claves inesperadas: ${objeto.keys.sorted()}")
    }

    private fun autores(campos: CamposJson): List<String> =
        campos.lista("a").map {
            val p = it as? JsonPrimitive
            if (p == null || !p.isString) throw fallo("'a' debe ser una lista de textos")
            p.content
        }

    private fun convocatoria(
        objeto: JsonObject,
        campos: CamposJson,
    ): Convocatoria {
        if (!objeto.keys.containsAll(OBLIGATORIAS_CONVOCATORIA) || !CLAVES_CONVOCATORIA.containsAll(objeto.keys)) {
            throw fallo("Claves inesperadas: ${objeto.keys.sorted()}")
        }
        val ruta = if ("r" in objeto) campos.cadena("r") else null
        return Convocatoria(campos.cadena("s"), campos.cadena("g"), campos.cadena("l"), ruta)
    }

    private fun posicion(
        objeto: JsonObject,
        campos: CamposJson,
    ): PosicionCompartida {
        if (!objeto.keys.containsAll(OBLIGATORIAS_POSICION) || !CLAVES_POSICION.containsAll(objeto.keys)) {
            throw fallo("Claves inesperadas: ${objeto.keys.sorted()}")
        }
        if (("c" in objeto) != ("m" in objeto)) throw fallo("La celda y su tiempo parcial van juntos")
        val celda =
            if ("c" in objeto) CeldaParcial(campos.cadena("c"), campos.entero("m")) else null
        return PosicionCompartida(
            autor = campos.cadena("a"),
            tMs = campos.entero("t"),
            lat = decimal(objeto["y"], "y"),
            lon = decimal(objeto["x"], "x"),
            rumboGrados = entero32(campos.entero("r"), "r"),
            kmh = entero32(campos.entero("v"), "v"),
            progresoM = if ("p" in objeto) entero32(campos.entero("p"), "p") else null,
            celdaActual = celda,
        )
    }

    private fun decimal(
        elemento: JsonElement?,
        nombre: String,
    ): Double {
        val p = elemento as? JsonPrimitive
        if (p == null || p.isString) throw fallo("'$nombre' debe ser un número")
        return p.doubleOrNull?.takeIf { it.isFinite() } ?: throw fallo("'$nombre' debe ser un número")
    }

    private fun entero32(
        valor: Long,
        nombre: String,
    ): Int {
        if (valor !in Int.MIN_VALUE..Int.MAX_VALUE) throw fallo("'$nombre' fuera de rango")
        return valor.toInt()
    }
}
