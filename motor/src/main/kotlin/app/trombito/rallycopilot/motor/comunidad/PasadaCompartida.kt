package app.trombito.rallycopilot.motor.comunidad

import app.trombito.rallycopilot.motor.tramos.MarcaTiempo
import app.trombito.rallycopilot.motor.tramos.Pasada
import kotlinx.serialization.json.JsonArray
import java.time.LocalDate

/** Por qué se rechaza algo firmado que llega de otro móvil. */
enum class MotivoRechazo {
    /** JSON o campos mal formados, claves desconocidas, textos o números fuera de rango. */
    FORMATO,

    /** Las marcas no son monótonas (distancia y tiempo no decrecientes). */
    MARCAS,

    /** `autor` no coincide con el SHA-256 de la clave que firma. */
    AUTOR,

    /** La firma no valida sobre los bytes canónicos del cuerpo. */
    FIRMA,
}

/** Una pasada o un mensaje de miembro firmado que no se acepta; [motivo] dice por qué. */
class FirmadoRechazado(
    val motivo: MotivoRechazo,
    mensaje: String,
    causa: Throwable? = null,
) : ComunidadInvalida(mensaje, causa)

/** Marca de la curva compartida: metros desde la salida (enteros) y ms desde la salida. Nunca coordenadas. */
data class MarcaCompartida(
    val distanciaM: Int,
    val tMs: Long,
)

/**
 * El cuerpo de una pasada compartible (contrato v1): celda de la rejilla con su [huella], [dia] (`AAAA-MM-DD`),
 * [totalMs], [marcas] cada ~50 m, y quién la hizo ([autor], [seudonimo], [color]: ARGB sin signo en el JSON). Al
 * construirla se valida todo lo que no depende de la firma; si algo falla lanza [FirmadoRechazado] (FORMATO o
 * MARCAS).
 */
data class PasadaCompartida(
    val celda: String,
    val huella: String,
    val dia: String,
    val totalMs: Long,
    val marcas: List<MarcaCompartida>,
    val autor: String,
    val seudonimo: String,
    val color: Int,
) {
    init {
        exigir(IDENTIFICADOR.matches(celda)) { "Celda no válida" }
        exigir(IDENTIFICADOR.matches(huella)) { "Huella no válida" }
        exigir(diaValido(dia)) { "Día no válido: $dia" }
        exigir(totalMs > 0) { "totalMs debe ser positivo" }
        exigir(marcas.size in MIN_MARCAS..MAX_MARCAS) { "Número de marcas fuera de rango: ${marcas.size}" }
        exigir(marcas.all { it.distanciaM >= 0 && it.tMs >= 0 }) { "Marca negativa" }
        exigir(AUTOR.matches(autor)) { "Autor no válido" }
        exigir(Identidad.esSeudonimoValido(seudonimo)) { "Seudónimo no válido" }
        exigir(PaletaMiembros.contiene(color)) { "Color fuera de la paleta" }
        if (marcas.zipWithNext().any { (a, b) -> b.distanciaM < a.distanciaM || b.tMs < a.tMs }) {
            throw FirmadoRechazado(MotivoRechazo.MARCAS, "Las marcas no son monótonas")
        }
    }

    /**
     * Cuerpo canónico: las claves en orden fijo (`v`, `celda`, `huella`, `dia`, `totalMs`, `marcas`, `autor`,
     * `seudonimo`, `color`), sin espacios. Son los bytes que se firman (UTF-8).
     */
    fun cuerpoCanonico(): String =
        buildString {
            append("""{"v":1,"celda":""").append(JsonCanonico.cadena(celda))
            append(""","huella":""").append(JsonCanonico.cadena(huella))
            append(""","dia":""").append(JsonCanonico.cadena(dia))
            append(""","totalMs":""").append(totalMs)
            append(""","marcas":[""")
            marcas.joinTo(this, ",") { "[${it.distanciaM},${it.tMs}]" }
            append("""],"autor":""").append(JsonCanonico.cadena(autor))
            append(""","seudonimo":""").append(JsonCanonico.cadena(seudonimo))
            append(""","color":""").append(color.toLong() and MASCARA_ARGB)
            append('}')
        }

    /** [cuerpoCanonico] en UTF-8. */
    fun bytesCanonicos(): ByteArray = cuerpoCanonico().toByteArray(Charsets.UTF_8)

    /**
     * La curva como [Pasada] del motor (para el fantasma, los deltas y el análisis), con [tramoId] (por defecto la
     * celda).
     */
    fun haciaPasada(tramoId: String = celda): Pasada =
        Pasada(tramoId, marcas.map { MarcaTiempo(it.distanciaM.toDouble(), it.tMs) }, totalMs)

    companion object {
        /** Paso (m) entre las marcas compartidas. */
        const val PASO_M = 50
        const val MAX_MARCAS = 5000
        private const val MIN_MARCAS = 2
        private const val MASCARA_ARGB = 0xFFFFFFFFL
        private val IDENTIFICADOR = Regex("^[A-Za-z0-9._-]{1,64}$")
        private val AUTOR = Regex("^[0-9a-f]{${Identidad.LARGO_AUTOR}}$")
        private val DIA = Regex("^\\d{4}-\\d{2}-\\d{2}$")

        private inline fun exigir(
            condicion: Boolean,
            mensaje: () -> String,
        ) {
            if (!condicion) throw FirmadoRechazado(MotivoRechazo.FORMATO, mensaje())
        }

        private fun diaValido(dia: String): Boolean = DIA.matches(dia) && runCatching { LocalDate.parse(dia) }.isSuccess

        /**
         * Convierte una [pasada] del motor: remuestrea sus marcas cada [PASO_M] m (la primera y la última tal cual,
         * redondeadas a metro; en medio, la curva interpolada en los múltiplos de 50 que quedan entre las dos) y
         * descarta cualquier coordenada.
         */
        fun desde(
            pasada: Pasada,
            celda: String,
            huella: String,
            dia: String,
            identidad: Identidad,
        ): PasadaCompartida {
            val tiempos = pasada.tiempos
            require(tiempos.size >= 2) { "La pasada no tiene marcas" }
            val primera = tiempos.first()
            val ultima = tiempos.last()
            val inicioM = Math.round(primera.distanciaM)
            val finM = Math.round(ultima.distanciaM)
            val marcas = ArrayList<MarcaCompartida>()
            marcas += MarcaCompartida(inicioM.toInt(), primera.tMs)
            var d = (inicioM / PASO_M + 1) * PASO_M
            while (d < finM) {
                val t = pasada.tiempoEn(d.toDouble()) ?: error("Distancia fuera de la pasada")
                marcas += MarcaCompartida(d.toInt(), Math.round(t))
                d += PASO_M
            }
            marcas += MarcaCompartida(finM.toInt(), ultima.tMs)
            return PasadaCompartida(
                celda = celda,
                huella = huella,
                dia = dia,
                totalMs = pasada.totalMs,
                marcas = marcas,
                autor = identidad.autor,
                seudonimo = identidad.seudonimo,
                color = identidad.color,
            )
        }

        /**
         * Lee un cuerpo ya parseado. Las claves deben ser exactamente las del contrato (en cualquier orden: lo que
         * se firma es el [cuerpoCanonico] reconstruido).
         * @throws FirmadoRechazado si algo no cuadra.
         */
        internal fun deCampos(campos: CamposJson): PasadaCompartida {
            campos.exigirClaves("v", "celda", "huella", "dia", "totalMs", "marcas", "autor", "seudonimo", "color")
            exigir(campos.entero("v") == 1L) { "Versión de pasada no soportada" }
            val color = campos.entero("color")
            exigir(color in 0..MASCARA_ARGB) { "Color fuera de rango" }
            return PasadaCompartida(
                celda = campos.cadena("celda"),
                huella = campos.cadena("huella"),
                dia = campos.cadena("dia"),
                totalMs = campos.entero("totalMs"),
                marcas = marcasDe(campos.lista("marcas")),
                autor = campos.cadena("autor"),
                seudonimo = campos.cadena("seudonimo"),
                color = color.toInt(),
            )
        }

        private fun marcasDe(lista: JsonArray): List<MarcaCompartida> {
            exigir(lista.size <= MAX_MARCAS) { "Demasiadas marcas" }
            val fallo = { mensaje: String -> FirmadoRechazado(MotivoRechazo.FORMATO, mensaje) }
            return lista.map { elemento ->
                val par = elemento as? JsonArray
                exigir(par != null && par.size == 2) { "Cada marca debe ser [distanciaM, tMs]" }
                val distancia = CamposJson.enteroDe(par!![0], "distanciaM", fallo)
                exigir(distancia in 0..Int.MAX_VALUE) { "distanciaM fuera de rango" }
                MarcaCompartida(distancia.toInt(), CamposJson.enteroDe(par[1], "tMs", fallo))
            }
        }
    }
}
