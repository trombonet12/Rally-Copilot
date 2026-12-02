package app.trombito.rallycopilot.motor.comunidad

import kotlinx.serialization.json.JsonPrimitive
import java.util.Objects

/** El archivo `.rcgrupo` no es un paquete utilizable, o es de otro grupo. */
class PaqueteInvalido(
    mensaje: String,
    causa: Throwable? = null,
) : ComunidadInvalida(mensaje, causa)

/**
 * Paquete de sincronización (`.rcgrupo`, también lo que viaja por Wi-Fi local): `{"v":1,"grupo":"<16
 * hex>","mensajes":[…]}` con mensajes cifrados de [MensajeGrupo]. Es un conjunto: sin repetidos y en orden
 * alfabético, así que fusionar es unir conjuntos (conmutativo, asociativo e idempotente) y dos móviles con los
 * mismos mensajes producen el mismo archivo. No descifra nada: eso lo hace [MensajeGrupo.descifrar] con la clave del
 * grupo.
 */
class PaqueteGrupo(
    val grupo: String,
    mensajes: Collection<String>,
) {
    /** Mensajes únicos, ordenados. */
    val mensajes: List<String> = mensajes.toSortedSet().toList()

    init {
        require(Invitacion.esIdGrupo(grupo)) { "Id de grupo no válido" }
        require(this.mensajes.all { MENSAJE.matches(it) }) { "Hay mensajes que no son base64url" }
    }

    /** Une los mensajes de [otro] (del mismo grupo) con los de este; los repetidos se ignoran. */
    fun fusionar(otro: PaqueteGrupo): PaqueteGrupo {
        require(otro.grupo == grupo) { "Los paquetes son de grupos distintos" }
        return PaqueteGrupo(grupo, mensajes + otro.mensajes)
    }

    /** Añade un [mensaje]; si ya estaba, devuelve un paquete igual. */
    fun con(mensaje: String): PaqueteGrupo = PaqueteGrupo(grupo, mensajes + mensaje)

    /** Mensajes de [otro] que este paquete aún no tiene. */
    fun nuevosDe(otro: PaqueteGrupo): List<String> = otro.mensajes.filter { it !in mensajes }

    fun json(): String =
        buildString {
            append("""{"v":1,"grupo":""").append(JsonCanonico.cadena(grupo))
            append(""","mensajes":[""")
            mensajes.joinTo(this, ",") { JsonCanonico.cadena(it) }
            append("]}")
        }

    override fun equals(other: Any?): Boolean =
        other is PaqueteGrupo && other.grupo == grupo && other.mensajes == mensajes

    override fun hashCode(): Int = Objects.hash(grupo, mensajes)

    override fun toString(): String = "PaqueteGrupo($grupo, ${mensajes.size} mensajes)"

    companion object {
        private val MENSAJE = Regex("^[A-Za-z0-9_-]+$")

        /**
         * Lee un `.rcgrupo`.
         * @throws PaqueteInvalido si el JSON, la versión, el grupo o algún mensaje no valen.
         */
        @Suppress("ThrowsCount") // un error claro para cada forma de paquete inválido
        fun leer(json: String): PaqueteGrupo {
            val campos = CamposJson.leer(json) { PaqueteInvalido(it) }
            campos.exigirClaves("v", "grupo", "mensajes")
            val version = campos.entero("v")
            if (version != 1L) throw PaqueteInvalido("Versión de paquete no soportada: $version")
            val mensajes =
                campos.lista("mensajes").map { elemento ->
                    val texto = elemento as? JsonPrimitive
                    if (texto == null || !texto.isString) throw PaqueteInvalido("Los mensajes deben ser textos")
                    texto.content
                }
            return try {
                PaqueteGrupo(campos.cadena("grupo"), mensajes)
            } catch (e: IllegalArgumentException) {
                throw PaqueteInvalido("Paquete no válido: ${e.message}", e)
            }
        }
    }
}
