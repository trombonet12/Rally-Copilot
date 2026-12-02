package app.trombito.rallycopilot.data.comunidad.wifi

import app.trombito.rallycopilot.domain.comunidad.ResultadoSync
import app.trombito.rallycopilot.motor.comunidad.Base64Url
import app.trombito.rallycopilot.motor.comunidad.PaqueteGrupo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Un grupo local con su clave, lo único que el protocolo necesita para reconocer a un compañero. */
class ClaveGrupoWifi(
    val id: String,
    clave: ByteArray,
) {
    private val claveBytes = clave.copyOf()

    /** HMAC-SHA256 de [datos] con la clave del grupo. */
    internal fun hmac(datos: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(claveBytes, "HmacSHA256"))
            doFinal(datos)
        }

    override fun toString(): String = "ClaveGrupoWifi($id)" // sin la clave
}

/** Lo que el protocolo necesita de la comunidad; en la app lo cubre [FuenteGruposRepositorio]. */
interface FuenteGruposWifi {
    /** Grupos a los que pertenezco (vacío si la comunidad no está activada). */
    suspend fun grupos(): List<ClaveGrupoWifi>

    /** Paquete `.rcgrupo` (JSON) con todo lo que conozco de [grupoId]. */
    suspend fun exportar(grupoId: String): String

    /** Importa un paquete `.rcgrupo` recibido: valida, verifica firmas y une sin duplicar. */
    suspend fun importar(paquete: String): ResultadoSync
}

/** Resultado de una sesión con un compañero: grupos en común y mensajes nuevos (o rechazados) que trajo. */
data class ResultadoSesionWifi(
    val idPar: String?,
    val grupos: Int,
    val nuevos: Int,
    val rechazados: Int,
)

/** El otro extremo no habla este protocolo o se ha pasado de los límites; el mensaje es para el registro. */
class ErrorProtocoloWifi(
    mensaje: String,
    causa: Throwable? = null,
) : IOException(mensaje, causa)

/** Límites del protocolo: una línea (un trozo de paquete) y el total que se acepta en una sesión. */
object LimitesWifi {
    const val MAX_LINEA_BYTES = 2 * 1024 * 1024
    const val MAX_TOTAL_BYTES = 16 * 1024 * 1024
    const val MAX_GRUPOS = 16
    const val LARGO_NONCE = 16
    const val LARGO_PRUEBA = 32
}

/**
 * Protocolo de sincronización por Wi-Fi local (H40), por líneas JSON sobre cualquier par de flujos (TCP en la app, en
 * los tests también). Nada en claro que identifique al grupo: ni el id ni el seudónimo viajan; los mensajes ya van
 * cifrados con la clave del grupo.
 *
 * 1. Servidor → `{"t":"hola","v":1,"nonce":ns}`.
 * 2. Cliente → `{"t":"hola","v":1,"nonce":nc,"id":<sesión>,"pruebas":[HMAC(clave, "C"‖ns‖nc) por grupo]}`.
 * 3. Servidor → `{"t":"hola","pruebas":[HMAC(clave, "S"‖ns‖nc) por grupo]}`. Cada lado reconoce los grupos en común
 *    comparando pruebas con las suyas; las dos llevan los dos nonces y una letra de rol, así que no se pueden
 *    reutilizar ni reflejar.
 * 4. Por cada grupo en común (orden de id) y de uno en uno (primero el cliente, luego el servidor): líneas
 *    `{"t":"paquete","n":<índice>,"mensajes":[…],"mas":<bool>}` troceadas a [maxLinea] bytes. El receptor reconstruye
 *    el [PaqueteGrupo] con el id de su propio grupo (el id nunca viaja) y lo importa.
 * 5. Se cierra. Líneas de más de [maxLinea] bytes o sesiones de más de [maxTotal] se rechazan.
 */
@Suppress("TooManyFunctions") // un paso del protocolo por función: mensajes, pruebas, paquetes y troceado
class ProtocoloWifi(
    private val fuente: FuenteGruposWifi,
    private val miId: String = "",
    private val azar: (Int) -> ByteArray = { n -> ByteArray(n).also(SecureRandom()::nextBytes) },
    private val maxLinea: Int = LimitesWifi.MAX_LINEA_BYTES,
    private val maxTotal: Int = LimitesWifi.MAX_TOTAL_BYTES,
) {
    /** Lado que acepta la conexión. */
    suspend fun comoServidor(
        entrada: InputStream,
        salida: OutputStream,
    ): ResultadoSesionWifi {
        val lector = LectorLineas(entrada, maxLinea, maxTotal)
        val nonceServidor = azar(LimitesWifi.LARGO_NONCE)
        escribir(
            salida,
            mensaje("hola") {
                put("v", 1)
                put("nonce", Base64Url.codificar(nonceServidor))
            },
        )

        val hola = lector.leerMensaje("hola")
        val nonceCliente = nonce(hola)
        val pruebasCliente = pruebas(hola)
        val propios = fuente.grupos().take(LimitesWifi.MAX_GRUPOS)
        val comunes = comunes(propios, "C", nonceServidor, nonceCliente, pruebasCliente)
        escribir(
            salida,
            mensaje("hola") { put("pruebas", pruebasDe(propios, "S", nonceServidor, nonceCliente)) },
        )
        val resultado = intercambiar(comunes, lector, salida, empiezoYo = false)
        return resultado.copy(idPar = hola.texto("id")?.takeIf { ID_SESION.matches(it) })
    }

    /** Lado que se conecta. */
    suspend fun comoCliente(
        entrada: InputStream,
        salida: OutputStream,
    ): ResultadoSesionWifi {
        val lector = LectorLineas(entrada, maxLinea, maxTotal)
        val nonceServidor = nonce(lector.leerMensaje("hola"))
        val nonceCliente = azar(LimitesWifi.LARGO_NONCE)
        val propios = fuente.grupos().take(LimitesWifi.MAX_GRUPOS)
        escribir(
            salida,
            mensaje("hola") {
                put("v", 1)
                put("nonce", Base64Url.codificar(nonceCliente))
                put("id", miId)
                put("pruebas", pruebasDe(propios, "C", nonceServidor, nonceCliente))
            },
        )
        val pruebasServidor = pruebas(lector.leerMensaje("hola"))
        val comunes = comunes(propios, "S", nonceServidor, nonceCliente, pruebasServidor)
        return intercambiar(comunes, lector, salida, empiezoYo = true)
    }

    private suspend fun intercambiar(
        comunes: List<ClaveGrupoWifi>,
        lector: LectorLineas,
        salida: OutputStream,
        empiezoYo: Boolean,
    ): ResultadoSesionWifi {
        var nuevos = 0
        var rechazados = 0
        comunes.forEachIndexed { indice, grupo ->
            val recibir = suspend { recibirPaquete(lector, grupo, indice) }
            val enviar = suspend { enviarPaquete(salida, grupo, indice) }
            val resultado =
                if (empiezoYo) {
                    enviar()
                    recibir()
                } else {
                    recibir().also { enviar() }
                }
            nuevos += resultado.nuevos
            rechazados += resultado.rechazados
        }
        return ResultadoSesionWifi(null, comunes.size, nuevos, rechazados)
    }

    private suspend fun enviarPaquete(
        salida: OutputStream,
        grupo: ClaveGrupoWifi,
        indice: Int,
    ) {
        val mensajes = PaqueteGrupo.leer(fuente.exportar(grupo.id)).mensajes
        val trozos = trocear(mensajes)
        trozos.forEachIndexed { i, trozo ->
            escribir(
                salida,
                mensaje("paquete") {
                    put("n", indice)
                    put("mensajes", JsonArray(trozo.map(::JsonPrimitive)))
                    put("mas", i < trozos.lastIndex)
                },
            )
        }
    }

    @Suppress("ThrowsCount") // un error claro para cada forma de línea inválida
    private suspend fun recibirPaquete(
        lector: LectorLineas,
        grupo: ClaveGrupoWifi,
        indice: Int,
    ): ResultadoSync {
        val acumulados = mutableListOf<String>()
        do {
            val linea = lector.leerMensaje("paquete")
            if (linea.entero("n") != indice.toLong()) throw ErrorProtocoloWifi("Paquete fuera de orden")
            val lista = linea.campo("mensajes") as? JsonArray ?: throw ErrorProtocoloWifi("Faltan los mensajes")
            lista.mapTo(acumulados) { (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content.orFalla() }
            val mas = (linea.campo("mas") as? JsonPrimitive)?.booleanOrNull ?: throw ErrorProtocoloWifi("Falta «mas»")
        } while (mas)
        val paquete =
            try {
                PaqueteGrupo(grupo.id, acumulados)
            } catch (e: IllegalArgumentException) {
                throw ErrorProtocoloWifi("Paquete no válido", e)
            }
        return fuente.importar(paquete.json())
    }

    /** Reparte [mensajes] en trozos que quepan en una línea (la mitad del límite, con margen para el sobre). */
    private fun trocear(mensajes: List<String>): List<List<String>> {
        val presupuesto = maxLinea / 2
        val trozos = mutableListOf<MutableList<String>>(mutableListOf())
        var usado = 0
        for (m in mensajes) {
            val coste = m.length + 3 // comillas y coma
            if (coste > presupuesto) throw ErrorProtocoloWifi("Un mensaje propio supera el límite")
            if (usado + coste > presupuesto) {
                trozos += mutableListOf<String>()
                usado = 0
            }
            trozos.last() += m
            usado += coste
        }
        return trozos
    }

    private fun comunes(
        propios: List<ClaveGrupoWifi>,
        rol: String,
        nonceServidor: ByteArray,
        nonceCliente: ByteArray,
        pruebasDelOtro: List<ByteArray>,
    ): List<ClaveGrupoWifi> =
        propios
            .filter { grupo ->
                val mia = prueba(grupo, rol, nonceServidor, nonceCliente)
                pruebasDelOtro.any { MessageDigest.isEqual(it, mia) }
            }.sortedBy { it.id }

    private fun pruebasDe(
        propios: List<ClaveGrupoWifi>,
        rol: String,
        nonceServidor: ByteArray,
        nonceCliente: ByteArray,
    ): JsonArray =
        JsonArray(
            propios
                .map { Base64Url.codificar(prueba(it, rol, nonceServidor, nonceCliente)) }
                .sorted() // el orden no debe revelar cuál es cuál
                .map(::JsonPrimitive),
        )

    private fun prueba(
        grupo: ClaveGrupoWifi,
        rol: String,
        nonceServidor: ByteArray,
        nonceCliente: ByteArray,
    ): ByteArray = grupo.hmac("rcwifi1".toByteArray() + rol.toByteArray() + nonceServidor + nonceCliente)

    private fun nonce(hola: JsonObject): ByteArray {
        if (hola.entero("v") != 1L) throw ErrorProtocoloWifi("Versión del protocolo no soportada")
        val bytes = Base64Url.decodificarONulo(hola.texto("nonce").orEmpty())
        if (bytes == null || bytes.size != LimitesWifi.LARGO_NONCE) throw ErrorProtocoloWifi("Nonce no válido")
        return bytes
    }

    @Suppress("ThrowsCount") // un error claro para cada forma de línea inválida
    private fun pruebas(hola: JsonObject): List<ByteArray> {
        val lista = hola.campo("pruebas") as? JsonArray ?: throw ErrorProtocoloWifi("Faltan las pruebas")
        if (lista.size > LimitesWifi.MAX_GRUPOS) throw ErrorProtocoloWifi("Demasiados grupos")
        return lista.map { elemento ->
            val bytes = Base64Url.decodificarONulo((elemento as? JsonPrimitive)?.contentOrNull.orEmpty())
            if (bytes == null || bytes.size != LimitesWifi.LARGO_PRUEBA) throw ErrorProtocoloWifi("Prueba no válida")
            bytes
        }
    }

    private fun mensaje(
        tipo: String,
        resto: JsonObjectBuilder.() -> Unit,
    ): JsonObject =
        buildJsonObject {
            put("t", tipo)
            resto()
        }

    private fun escribir(
        salida: OutputStream,
        objeto: JsonObject,
    ) {
        val bytes = (objeto.toString() + "\n").toByteArray(Charsets.UTF_8)
        if (bytes.size > maxLinea) throw ErrorProtocoloWifi("Línea propia por encima del límite")
        salida.write(bytes)
        salida.flush()
    }

    private companion object {
        val ID_SESION = Regex("^[0-9a-f]{16}$")
    }

    private fun String?.orFalla(): String = this ?: throw ErrorProtocoloWifi("Los mensajes deben ser textos")
}

private fun JsonObject.campo(nombre: String): JsonElement? = this[nombre]

private fun JsonObject.texto(nombre: String): String? =
    (this[nombre] as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content

private fun JsonObject.entero(nombre: String): Long? = (this[nombre] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()

/** Lee líneas de a lo sumo [maxLinea] bytes y [maxTotal] bytes en total; nunca guarda más de eso en memoria. */
internal class LectorLineas(
    private val entrada: InputStream,
    private val maxLinea: Int,
    private val maxTotal: Int,
) {
    private var total = 0L

    /** Lee una línea JSON con el campo `t` igual a [tipo]. */
    fun leerMensaje(tipo: String): JsonObject {
        val texto = leerLinea()
        val objeto =
            try {
                Json.parseToJsonElement(texto).jsonObject
            } catch (e: IllegalArgumentException) {
                throw ErrorProtocoloWifi("Línea que no es JSON", e)
            }
        if (objeto.texto("t") != tipo) throw ErrorProtocoloWifi("Se esperaba «$tipo»")
        return objeto
    }

    private fun leerLinea(): String {
        val buffer = ByteArrayOutputStream()
        var b = leerByte()
        while (b != '\n'.code) {
            if (buffer.size() >= maxLinea) throw ErrorProtocoloWifi("Línea por encima del límite de tamaño")
            buffer.write(b)
            b = leerByte()
        }
        return String(buffer.toByteArray(), Charsets.UTF_8)
    }

    private fun leerByte(): Int {
        val b = entrada.read()
        if (b < 0) throw ErrorProtocoloWifi("La conexión se cerró antes de tiempo")
        if (++total > maxTotal) throw ErrorProtocoloWifi("Sesión por encima del límite de tamaño")
        return b
    }
}
