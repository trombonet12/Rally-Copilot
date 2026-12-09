package app.trombito.rallycopilot.motor.fuerzas

import kotlin.math.abs
import kotlin.math.min

/**
 * Fuerza G (en g) en los ejes del coche en [tiempoMs] (reloj monótono de la fijación). [longitudinalG] es positiva al
 * acelerar y negativa al frenar; [lateralG] es positiva hacia la derecha (una curva a la izquierda empuja a la
 * derecha) y negativa hacia la izquierda.
 */
data class MuestraG(
    val longitudinalG: Float,
    val lateralG: Float,
    val tiempoMs: Long,
)

/**
 * Calcula las fuerzas G a partir del GPS (tiempo, velocidad y rumbo), sin acelerómetro: así no dependen de cómo vaya
 * montado el móvil.
 *
 * - Longitudinal = Δvelocidad / Δt / 9,81.
 * - Lateral = -v · Δrumbo / Δt / 9,81, con v la velocidad media del intervalo y Δrumbo el giro con signo (en radianes)
 *   por el camino corto; el signo menos da el contrato de [MuestraG]. Con velocidad < [VELOCIDAD_MIN_LATERAL_MS] en
 *   cualquiera de los dos extremos o sin rumbo, la lateral vale 0 (el rumbo del GPS parado es ruido).
 * - Ambas se suavizan con una media móvil exponencial ([suavizado], 1 = sin suavizar).
 * - Intervalos < [DT_MIN_MS] se acumulan con el siguiente; > [DT_MAX_MS] reinician (hueco de señal); un valor mayor
 *   que [G_MAX_PLAUSIBLE] es un salto del GPS: se descarta y se vuelve a anclar en la lectura actual.
 *
 * El rumbo que se le pasa ya debe ser el bueno: el del receptor si es fiable o, si no, el del movimiento entre
 * posiciones. No es concurrente.
 */
class CalculadorFuerzas(
    private val suavizado: Double = SUAVIZADO_POR_DEFECTO,
) {
    private class Lectura(
        val tiempoMs: Long,
        val velocidadMs: Double,
        val rumboGrados: Double?,
    )

    private var anterior: Lectura? = null
    private var longitudinal: Double? = null
    private var lateral: Double? = null

    /** Olvida lo anterior (empieza de cero, p. ej. una conducción nueva). */
    fun reiniciar() {
        anterior = null
        longitudinal = null
        lateral = null
    }

    /**
     * Incorpora una fijación. Devuelve la fuerza suavizada o null si aún no hay referencia, si el intervalo no sirve
     * o si la lectura es un salto. Una velocidad ausente o inválida reinicia el cálculo.
     */
    fun actualizar(
        tiempoMs: Long,
        velocidadMs: Double?,
        rumboGrados: Double?,
    ): MuestraG? {
        if (velocidadMs == null || !velocidadMs.isFinite() || velocidadMs < 0.0) {
            reiniciar()
            return null
        }
        val actual = Lectura(tiempoMs, velocidadMs, rumboGrados?.takeIf { it.isFinite() })
        val previa = anterior
        val dtMs = if (previa == null) 0L else tiempoMs - previa.tiempoMs
        return when {
            previa == null -> {
                anterior = actual
                null
            }

            dtMs < DT_MIN_MS -> {
                null
            }

            dtMs > DT_MAX_MS -> {
                reiniciar()
                anterior = actual
                null
            }

            else -> {
                calcular(previa, actual, dtMs / MS_POR_S)
            }
        }
    }

    private fun calcular(
        previa: Lectura,
        actual: Lectura,
        dtS: Double,
    ): MuestraG? {
        val longitudinalCruda = (actual.velocidadMs - previa.velocidadMs) / dtS / GRAVEDAD
        val lateralCruda = lateralCruda(previa, actual, dtS)
        anterior = actual
        if (abs(longitudinalCruda) > G_MAX_PLAUSIBLE || abs(lateralCruda) > G_MAX_PLAUSIBLE) {
            longitudinal = null
            lateral = null
            return null
        }
        val l = suavizar(longitudinal, longitudinalCruda).also { longitudinal = it }
        val t = suavizar(lateral, lateralCruda).also { lateral = it }
        return MuestraG(l.toFloat(), t.toFloat(), actual.tiempoMs)
    }

    private fun lateralCruda(
        previa: Lectura,
        actual: Lectura,
        dtS: Double,
    ): Double {
        val rumboPrevio = previa.rumboGrados
        val rumboActual = actual.rumboGrados
        val lento = min(previa.velocidadMs, actual.velocidadMs) < VELOCIDAD_MIN_LATERAL_MS
        if (rumboPrevio == null || rumboActual == null || lento) return 0.0
        val giro = ((rumboActual - rumboPrevio) % VUELTA + MEDIA_VUELTA * TRES) % VUELTA - MEDIA_VUELTA
        val velocidadMedia = (previa.velocidadMs + actual.velocidadMs) / 2.0
        return -velocidadMedia * Math.toRadians(giro) / dtS / GRAVEDAD
    }

    private fun suavizar(
        previo: Double?,
        nuevo: Double,
    ): Double = if (previo == null) nuevo else previo + suavizado * (nuevo - previo)

    companion object {
        const val GRAVEDAD = 9.81
        const val SUAVIZADO_POR_DEFECTO = 0.5

        /** Por debajo de esta velocidad (m/s) la fuerza lateral no se calcula. */
        const val VELOCIDAD_MIN_LATERAL_MS = 2.0

        /** Intervalos más cortos se acumulan con el siguiente (el GPS da ~1 Hz). */
        const val DT_MIN_MS = 400L

        /** Intervalos más largos son un hueco de señal: se reinicia. */
        const val DT_MAX_MS = 3_000L

        /** Un coche de calle no pasa de aquí: más es un salto del GPS. */
        const val G_MAX_PLAUSIBLE = 1.5

        private const val MS_POR_S = 1_000.0
        private const val VUELTA = 360.0
        private const val MEDIA_VUELTA = 180.0
        private const val TRES = 3
    }
}
