package app.trombito.rallycopilot.motor.comunidad

/**
 * La presentación de un miembro en el grupo: su [identidad] (autor, clave, seudónimo y color) firmada con su propia
 * clave, con la misma envoltura que una pasada. Cuerpo canónico:
 * `{"v":1,"autor":…,"clave":…,"seudonimo":…,"color":…}` (el color, ARGB sin signo). Solo se crea con [firmar] o
 * [desdeJson].
 */
class MiembroFirmado private constructor(
    val identidad: Identidad,
    /** Firma (DER, b64u) sobre los bytes del [cuerpoCanonico]. */
    val firma: String,
) {
    fun cuerpoCanonico(): String = cuerpoDe(identidad)

    /** `{"cuerpo":<cuerpo canónico>,"clave":"…","firma":"…"}`. */
    fun json(): String = Sobre.escribir(cuerpoCanonico(), identidad.clave, firma)

    override fun equals(other: Any?): Boolean = other is MiembroFirmado && other.json() == json()

    override fun hashCode(): Int = json().hashCode()

    override fun toString(): String = "MiembroFirmado(${identidad.autor}, ${identidad.seudonimo})"

    companion object {
        private const val MASCARA_ARGB = 0xFFFFFFFFL

        private fun cuerpoDe(identidad: Identidad): String =
            buildString {
                append("""{"v":1,"autor":""").append(JsonCanonico.cadena(identidad.autor))
                append(""","clave":""").append(JsonCanonico.cadena(identidad.clave))
                append(""","seudonimo":""").append(JsonCanonico.cadena(identidad.seudonimo))
                append(""","color":""").append(identidad.color.toLong() and MASCARA_ARGB)
                append('}')
            }

        /**
         * Firma la presentación de [identidad] con [firmante].
         * @throws IllegalArgumentException si la clave de la identidad no es la del [firmante].
         */
        fun firmar(
            identidad: Identidad,
            firmante: Firmante,
        ): MiembroFirmado {
            require(identidad.clavePublicaSpki().contentEquals(firmante.clavePublicaSpki())) {
                "La identidad no es la del firmante"
            }
            return MiembroFirmado(identidad, Sobre.firmar(cuerpoDe(identidad), firmante))
        }

        /**
         * Lee y **verifica** una presentación recibida.
         * @throws FirmadoRechazado con el [MotivoRechazo] si el formato, el autor o la firma no valen.
         */
        @Suppress("ThrowsCount") // cada comprobación del contrato rechaza con su motivo
        fun desdeJson(json: String): MiembroFirmado {
            val abierto = Sobre.abrir(json)
            val campos = CamposJson(abierto.cuerpo) { FirmadoRechazado(MotivoRechazo.FORMATO, it) }
            campos.exigirClaves("v", "autor", "clave", "seudonimo", "color")
            if (campos.entero("v") != 1L) {
                throw FirmadoRechazado(MotivoRechazo.FORMATO, "Versión de miembro no soportada")
            }
            if (campos.cadena("clave") != abierto.clave) {
                throw FirmadoRechazado(MotivoRechazo.FORMATO, "La clave del cuerpo no es la que firma")
            }
            val color = campos.entero("color")
            if (color !in 0..MASCARA_ARGB) throw FirmadoRechazado(MotivoRechazo.FORMATO, "Color fuera de rango")
            val identidad =
                try {
                    Identidad(abierto.clave, campos.cadena("seudonimo"), color.toInt())
                } catch (e: IllegalArgumentException) {
                    throw FirmadoRechazado(MotivoRechazo.FORMATO, "Identidad no válida: ${e.message}", e)
                }
            Sobre.comprobarAutor(campos.cadena("autor"), abierto.spki)
            Sobre.comprobar(abierto, cuerpoDe(identidad))
            return MiembroFirmado(identidad, Base64Url.codificar(abierto.firma))
        }
    }
}
