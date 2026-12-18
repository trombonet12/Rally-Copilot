package app.trombito.rallycopilot.motor.fuerzas

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToLong

/**
 * Tipo de un pico de fuerza G. «Curva a la izquierda» es que el coche gira a la izquierda (la fuerza lateral de
 * `MuestraG` es positiva); la frenada en curva es la combinada: frenar y girar a la vez.
 */
enum class TipoPicoG(
    internal val codigo: String,
) {
    FRENADA("F"),
    ACELERACION("A"),
    CURVA_IZQUIERDA("CI"),
    CURVA_DERECHA("CD"),
    FRENADA_EN_CURVA_IZQUIERDA("FI"),
    FRENADA_EN_CURVA_DERECHA("FD"),
}

/**
 * Un pico de fuerza: su [tipo], la fuerza [g] (positiva; el módulo de las dos componentes si es combinado), el
 * [segundo] del viaje en que ocurrió y dónde ([lat], [lon]).
 */
data class PicoG(
    val tipo: TipoPicoG,
    val g: Double,
    val segundo: Double,
    val lat: Double,
    val lon: Double,
)

/** Cuántos picos se guardan por viaje. */
const val MAXIMO_PICOS_G = 5

/** Separación mínima (s) entre dos picos guardados: de un mismo evento solo cuenta el máximo. */
const val SEPARACION_PICOS_S = 10.0

/** Fuerza mínima (g) para que un instante sea candidato a pico. */
const val PICO_MIN_G = 0.10

/** Cada componente (g) que se exige para llamar «frenada en curva» a un instante. */
const val PICO_COMBINADO_MIN_G = 0.15

private const val SEP_CAMPOS = ','
private const val SEP_PICOS = ';'
private const val CAMPOS_PICO = 5
private const val INDICE_LON = 3
private const val DECIMALES_G = 1_000.0
private const val DECIMALES_SEGUNDO = 10.0
private const val DECIMALES_POSICION = 1_000_000.0

private fun redondear(
    valor: Double,
    factor: Double,
): Double = (valor * factor).roundToLong() / factor

/**
 * Texto compacto para guardar los picos: `tipo,g,segundo,lat,lon` separados por `;` (tipo: F, A, CI, CD, FI, FD; g con
 * 3 decimales, segundo con 1 y la posición con 6). Lo inverso es [decodificarPicos].
 */
fun List<PicoG>.codificarPicos(): String =
    joinToString(SEP_PICOS.toString()) { pico ->
        listOf(
            pico.tipo.codigo,
            redondear(pico.g, DECIMALES_G),
            redondear(pico.segundo, DECIMALES_SEGUNDO),
            redondear(pico.lat, DECIMALES_POSICION),
            redondear(pico.lon, DECIMALES_POSICION),
        ).joinToString(SEP_CAMPOS.toString())
    }

/** Lo inverso de [codificarPicos]. Un texto vacío da una lista vacía y los picos mal formados se saltan. */
fun decodificarPicos(texto: String): List<PicoG> =
    texto
        .split(SEP_PICOS)
        .mapNotNull { trozo -> trozo.takeIf { it.isNotBlank() }?.let(::decodificarPico) }

private fun decodificarPico(trozo: String): PicoG? {
    val campos = trozo.trim().split(SEP_CAMPOS)
    val tipo = TipoPicoG.entries.firstOrNull { it.codigo == campos.first() }
    val numeros = campos.drop(1).mapNotNull { it.toDoubleOrNull()?.takeIf(Double::isFinite) }
    return if (campos.size == CAMPOS_PICO && tipo != null && numeros.size == CAMPOS_PICO - 1) {
        PicoG(tipo, numeros[0], numeros[1], numeros[2], numeros[INDICE_LON])
    } else {
        null
    }
}

/**
 * Qué pico es un instante de fuerza y con cuánta [PicoG.g]; null si no llega a [PICO_MIN_G].
 * - Frenando y girando a la vez (cada componente ≥ [PICO_COMBINADO_MIN_G]): frenada en curva, con el módulo de ambas.
 * - Si no, manda la componente mayor: frenada o aceleración (longitudinal) o curva (lateral).
 */
internal fun clasificarPicoG(
    longitudinalG: Double,
    lateralG: Double,
): Pair<TipoPicoG, Double>? {
    val l = abs(longitudinalG)
    val t = abs(lateralG)
    val izquierda = lateralG > 0.0
    return when {
        !l.isFinite() || !t.isFinite() -> {
            null
        }

        longitudinalG < 0.0 && l >= PICO_COMBINADO_MIN_G && t >= PICO_COMBINADO_MIN_G -> {
            val tipo =
                if (izquierda) TipoPicoG.FRENADA_EN_CURVA_IZQUIERDA else TipoPicoG.FRENADA_EN_CURVA_DERECHA
            tipo to hypot(l, t)
        }

        l >= t && l >= PICO_MIN_G -> {
            (if (longitudinalG < 0.0) TipoPicoG.FRENADA else TipoPicoG.ACELERACION) to l
        }

        t > l && t >= PICO_MIN_G -> {
            (if (izquierda) TipoPicoG.CURVA_IZQUIERDA else TipoPicoG.CURVA_DERECHA) to t
        }

        else -> {
            null
        }
    }
}

/**
 * Guarda los [maximo] picos de mayor fuerza de un viaje, separados al menos [separacionS] segundos: si un pico nuevo
 * cae a menos de esa distancia de otros ya guardados solo sigue el mayor (el nuevo entra si supera a todos ellos).
 * No es concurrente.
 */
class AcumuladorPicos(
    private val maximo: Int = MAXIMO_PICOS_G,
    private val separacionS: Double = SEPARACION_PICOS_S,
) {
    private val guardados = mutableListOf<PicoG>()

    /** Registra el instante [muestra] ocurrido en el [segundo] del viaje y en [posicion]. */
    fun registrar(
        muestra: MuestraG,
        segundo: Double,
        posicion: PuntoGeo,
    ) {
        val (tipo, g) = clasificarPicoG(muestra.longitudinalG.toDouble(), muestra.lateralG.toDouble()) ?: return
        val pico = PicoG(tipo, g, segundo, posicion.lat, posicion.lon)
        val cercanos = guardados.filter { abs(it.segundo - segundo) < separacionS }
        if (cercanos.any { it.g >= g }) return
        guardados.removeAll(cercanos)
        guardados += pico
        if (guardados.size > maximo) guardados.remove(guardados.minBy { it.g })
    }

    /** Los picos guardados, del mayor al menor. */
    fun picos(): List<PicoG> = guardados.sortedByDescending { it.g }
}
