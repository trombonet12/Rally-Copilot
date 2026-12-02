package app.trombito.rallycopilot.motor.comunidad

import java.util.Objects

/** El texto no es una invitación de Rally Copilot utilizable; el mensaje dice por qué, en español y para el usuario. */
class InvitacionInvalida(
    mensaje: String,
    causa: Throwable? = null,
) : ComunidadInvalida(mensaje, causa)

/**
 * Invitación a un grupo (contrato v1): id de [grupo] (16 hex), [nombre] y la [clave] secreta de 32 bytes. Se
 * comparte como texto `rc1.<b64u del JSON>`, como enlace
 * `https://trombonet12.github.io/Rally-Copilot/unirse/#<texto>` (la invitación va en el fragmento, que no llega a
 * ningún servidor) o como `rallycopilot://unirse#<texto>`; el QR lleva el enlace. La clave es secreta: nunca a
 * registros.
 */
class Invitacion(
    val grupo: String,
    val nombre: String,
    clave: ByteArray,
) {
    private val claveBytes = clave.copyOf()

    init {
        require(esIdGrupo(grupo)) { "Id de grupo no válido" }
        require(nombre.isNotEmpty() && Texto.sanear(nombre, MAX_NOMBRE) == nombre) { "Nombre de grupo no válido" }
        require(claveBytes.size == LARGO_CLAVE) { "La clave debe medir $LARGO_CLAVE bytes" }
    }

    /** Copia de la clave del grupo (32 bytes). */
    val clave: ByteArray get() = claveBytes.copyOf()

    /** `rc1.<b64u del JSON>`. */
    fun texto(): String {
        val json =
            """{"v":1,"grupo":${JsonCanonico.cadena(grupo)},"nombre":${JsonCanonico.cadena(nombre)},""" +
                """"clave":${JsonCanonico.cadena(Base64Url.codificar(claveBytes))}}"""
        return PREFIJO + Base64Url.codificar(json.toByteArray(Charsets.UTF_8))
    }

    /** Enlace https (el que lleva el QR y se comparte por mensajería). */
    fun enlace(): String = ENLACE + texto()

    /** Esquema propio, el que abre la página de invitación. */
    fun esquema(): String = ESQUEMA + texto()

    override fun equals(other: Any?): Boolean =
        other is Invitacion &&
            other.grupo == grupo &&
            other.nombre == nombre &&
            other.claveBytes.contentEquals(claveBytes)

    override fun hashCode(): Int = Objects.hash(grupo, nombre, claveBytes.contentHashCode())

    override fun toString(): String = "Invitacion($grupo, $nombre)" // sin la clave

    companion object {
        const val ENLACE = "https://trombonet12.github.io/Rally-Copilot/unirse/#"
        const val ESQUEMA = "rallycopilot://unirse#"
        const val PREFIJO = "rc1."
        const val MAX_NOMBRE = 40
        const val LARGO_CLAVE = 32
        private const val LARGO_ID_BYTES = 8
        private val ID_GRUPO = Regex("^[0-9a-f]{16}$")
        private val CON_VERSION = Regex("^rc(\\d+)\\.")

        fun esIdGrupo(id: String): Boolean = ID_GRUPO.matches(id)

        /** Invitación nueva con id y clave aleatorios (inyectables en los tests mediante [aleatorio]). */
        fun nueva(
            nombre: String,
            aleatorio: (Int) -> ByteArray = Azar::bytes,
        ): Invitacion {
            val limpio = Texto.sanear(nombre, MAX_NOMBRE).ifEmpty { "Grupo" }
            val id = aleatorio(LARGO_ID_BYTES).joinToString("") { "%02x".format(it) }
            return Invitacion(id, limpio, aleatorio(LARGO_CLAVE))
        }

        /**
         * Lee lo que el usuario pega o escanea: el texto `rc1.…`, el enlace https o el esquema `rallycopilot://`.
         * @throws InvitacionInvalida con un mensaje claro si es texto ajeno, de una versión desconocida o está dañado.
         */
        @Suppress("ThrowsCount") // un error claro para cada forma de invitación inválida
        fun decodificar(entrada: String): Invitacion {
            val texto = extraerTexto(entrada.trim())
            val version = CON_VERSION.find(texto)?.groupValues?.get(1)
            if (version == null) throw InvitacionInvalida("Esto no es una invitación de Rally Copilot.")
            if (version != "1") {
                throw InvitacionInvalida("Invitación de una versión más nueva (rc$version): actualiza la app.")
            }
            val cuerpo = texto.removePrefix(PREFIJO)
            val bytes =
                Base64Url.decodificarONulo(cuerpo)
                    ?: throw InvitacionInvalida("La invitación está dañada o incompleta.")
            return leerJson(bytes.toString(Charsets.UTF_8))
        }

        private fun extraerTexto(entrada: String): String =
            when {
                entrada.startsWith(ENLACE) -> entrada.removePrefix(ENLACE)
                entrada.startsWith(ESQUEMA) -> entrada.removePrefix(ESQUEMA)
                else -> entrada
            }

        @Suppress("ThrowsCount") // un error claro para cada campo inválido
        private fun leerJson(json: String): Invitacion {
            val fallo = { mensaje: String -> InvitacionInvalida(mensaje) }
            val campos = CamposJson.leer(json) { fallo("La invitación está dañada: $it") }
            campos.exigirClaves("v", "grupo", "nombre", "clave")
            if (campos.entero("v") != 1L) throw fallo("Invitación de una versión desconocida.")
            val grupo = campos.cadena("grupo")
            val nombre = Texto.sanear(campos.cadena("nombre"), MAX_NOMBRE)
            val clave = Base64Url.decodificarONulo(campos.cadena("clave"))
            if (!esIdGrupo(grupo)) throw fallo("La invitación está dañada: id de grupo no válido.")
            if (nombre.isEmpty()) throw fallo("La invitación está dañada: grupo sin nombre.")
            if (clave == null || clave.size != LARGO_CLAVE) throw fallo("La invitación está dañada: clave no válida.")
            return Invitacion(grupo, nombre, clave)
        }
    }
}
