package app.trombito.rallycopilot.motor.comunidad

import kotlinx.serialization.json.JsonObject

/** Lo común a toda cosa firmada del contrato v1: `{"cuerpo":<cuerpo>,"clave":"<SPKI b64u>","firma":"<b64u DER>"}`. */
internal object Sobre {
    class Abierto(
        val cuerpo: JsonObject,
        val clave: String,
        val spki: ByteArray,
        val firma: ByteArray,
    )

    private fun formato(mensaje: String) = FirmadoRechazado(MotivoRechazo.FORMATO, mensaje)

    fun escribir(
        cuerpoCanonico: String,
        clave: String,
        firma: String,
    ): String = """{"cuerpo":$cuerpoCanonico,"clave":"$clave","firma":"$firma"}"""

    /** Firma los bytes del cuerpo canónico; devuelve la firma en b64u. */
    fun firmar(
        cuerpoCanonico: String,
        firmante: Firmante,
    ): String = Base64Url.codificar(firmante.firmar(cuerpoCanonico.toByteArray(Charsets.UTF_8)))

    /** Lee la envoltura y comprueba el formato de la clave y de la firma (no la firma en sí). */
    @Suppress("ThrowsCount") // cada comprobación del contrato rechaza con su motivo
    fun abrir(json: String): Abierto {
        val campos = CamposJson.leer(json, ::formato)
        campos.exigirClaves("cuerpo", "clave", "firma")
        val clave = campos.cadena("clave")
        val spki = Base64Url.decodificarONulo(clave)
        if (spki == null || !Verificador.esClaveValida(spki)) throw formato("Clave pública no válida")
        val firma = Base64Url.decodificarONulo(campos.cadena("firma")) ?: throw formato("Firma no es base64url")
        return Abierto(campos.objeto("cuerpo"), clave, spki, firma)
    }

    /** La firma valida sobre el cuerpo canónico reconstruido. */
    fun comprobar(
        abierto: Abierto,
        cuerpoCanonico: String,
    ) {
        val bytes = cuerpoCanonico.toByteArray(Charsets.UTF_8)
        if (!Verificador.verificar(abierto.spki, bytes, abierto.firma)) {
            throw FirmadoRechazado(MotivoRechazo.FIRMA, "La firma no valida")
        }
    }

    fun comprobarAutor(
        autor: String,
        spki: ByteArray,
    ) {
        if (autor != Identidad.autorDe(spki)) {
            throw FirmadoRechazado(MotivoRechazo.AUTOR, "El autor no coincide con la clave que firma")
        }
    }
}

/**
 * Una [pasada] con la clave pública de su autor y la firma ECDSA-SHA256 (DER, b64u) sobre los bytes de su cuerpo
 * canónico. Solo se crea con [firmar] o con [desdeJson], que aplican todas las validaciones del contrato v1:
 * formato, marcas monótonas, autor igual al SHA-256 de la clave y firma válida.
 */
class PasadaFirmada private constructor(
    val pasada: PasadaCompartida,
    /** Clave pública del autor (SPKI X.509, b64u). */
    val clave: String,
    /** Firma (DER, b64u). */
    val firma: String,
) {
    /** `{"cuerpo":<cuerpo canónico>,"clave":"…","firma":"…"}`. */
    fun json(): String = Sobre.escribir(pasada.cuerpoCanonico(), clave, firma)

    /** Quién la hizo. */
    fun identidad(): Identidad = Identidad(clave, pasada.seudonimo, pasada.color)

    override fun equals(other: Any?): Boolean = other is PasadaFirmada && other.json() == json()

    override fun hashCode(): Int = json().hashCode()

    override fun toString(): String = "PasadaFirmada(${pasada.celda}, ${pasada.autor}, ${pasada.totalMs} ms)"

    companion object {
        /**
         * Firma [pasada] con [firmante].
         * @throws IllegalArgumentException si el `autor` de la pasada no es el de la clave del [firmante].
         */
        fun firmar(
            pasada: PasadaCompartida,
            firmante: Firmante,
        ): PasadaFirmada {
            val spki = firmante.clavePublicaSpki()
            require(pasada.autor == Identidad.autorDe(spki)) { "El autor de la pasada no es el del firmante" }
            return PasadaFirmada(pasada, Base64Url.codificar(spki), Sobre.firmar(pasada.cuerpoCanonico(), firmante))
        }

        /**
         * Lee y **verifica** una pasada recibida.
         * @throws FirmadoRechazado con el [MotivoRechazo] si el formato, las marcas, el autor o la firma no valen.
         */
        fun desdeJson(json: String): PasadaFirmada {
            val abierto = Sobre.abrir(json)
            val pasada =
                PasadaCompartida.deCampos(CamposJson(abierto.cuerpo) { FirmadoRechazado(MotivoRechazo.FORMATO, it) })
            Sobre.comprobarAutor(pasada.autor, abierto.spki)
            Sobre.comprobar(abierto, pasada.cuerpoCanonico())
            return PasadaFirmada(pasada, abierto.clave, Base64Url.codificar(abierto.firma))
        }
    }
}
