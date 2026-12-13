package app.trombito.rallycopilot.motor.tramos

import kotlin.math.abs

/**
 * Cómo va un fantasma ahora mismo, para que comente la carretera: su [kmh] y si acaba de hacer una [frenada] fuerte,
 * está en [curva] o lleva un buen rato en [recta].
 */
data class MarchaFantasma(
    val kmh: Double,
    val frenada: Boolean = false,
    val curva: Boolean = false,
    val recta: Boolean = false,
)

/** Entre dos muestras tiene que haber al menos esto para medir una velocidad fiable. */
private const val PASO_MINIMO_MS = 500L

/** Las muestras más antiguas que esto se olvidan. */
private const val VENTANA_MS = 8_000L

/** Lo que se mira hacia atrás para saber si hay curva o frenada. */
private const val VENTANA_CORTA_MS = 4_000L

/** Para dar una recta por buena, las muestras tienen que abarcar al menos esto. */
private const val COBERTURA_RECTA_MS = 7_000L

private const val GIRO_CURVA_GRADOS = 35.0
private const val GIRO_RECTA_GRADOS = 6.0
private const val VELOCIDAD_MINIMA_CURVA_KMH = 15.0
private const val VELOCIDAD_MINIMA_RECTA_KMH = 40.0
private const val VELOCIDAD_MINIMA_FRENADA_KMH = 40.0
private const val CAIDA_FRENADA_KMH = 20.0
private const val FACTOR_KMH = 3_600.0
private const val MEDIA_VUELTA = 180.0
private const val VUELTA = 360.0

/**
 * Deduce la marcha de un fantasma a partir de sus posiciones sucesivas (distancia recorrida por el tramo y rumbo) y del
 * reloj del cronómetro: velocidad, curvas (el rumbo cambia mucho en poco tiempo), rectas (casi no cambia en bastante) y
 * frenadas (la velocidad cae de golpe). Es determinista y no usa el reloj del sistema. Una instancia por fantasma.
 */
class EstimadorMarcha {
    private class Muestra(
        val tiempoMs: Long,
        val distanciaM: Double,
        val rumbo: Double,
        val kmh: Double,
        val giro: Double,
    )

    private val muestras = ArrayDeque<Muestra>()

    /** Empieza de cero (nuevo tramo o fantasma distinto). */
    fun reiniciar() = muestras.clear()

    /**
     * Anota la posición del fantasma en el instante [tiempoMs] del cronómetro y devuelve su marcha; null mientras
     * haya menos de dos muestras. Si el tiempo retrocede (otro tramo) empieza de cero.
     */
    fun anotar(
        tiempoMs: Long,
        distanciaM: Double,
        rumboGrados: Double,
    ): MarchaFantasma? {
        if (muestras.isNotEmpty() && tiempoMs < muestras.last().tiempoMs) reiniciar()
        val previa = muestras.lastOrNull()
        if (previa == null) {
            muestras.addLast(Muestra(tiempoMs, distanciaM, rumboGrados, 0.0, 0.0))
            return null
        }
        val paso = tiempoMs - previa.tiempoMs
        if (paso >= PASO_MINIMO_MS) {
            val kmh = ((distanciaM - previa.distanciaM) * FACTOR_KMH / paso).coerceAtLeast(0.0)
            muestras.addLast(Muestra(tiempoMs, distanciaM, rumboGrados, kmh, giroEntre(previa.rumbo, rumboGrados)))
        }
        while (muestras.first().tiempoMs < tiempoMs - VENTANA_MS) muestras.removeFirst()
        return resumen(tiempoMs)
    }

    private fun resumen(ahoraMs: Long): MarchaFantasma? {
        if (muestras.size < 2) return null
        val kmh = muestras.last().kmh
        val recientes = muestras.filter { ahoraMs - it.tiempoMs <= VENTANA_CORTA_MS }
        val pico = recientes.maxOf { it.kmh }
        val giroCorto = recientes.sumOf { it.giro }
        val giroLargo = muestras.sumOf { it.giro }
        val cubre = ahoraMs - muestras.first().tiempoMs >= COBERTURA_RECTA_MS
        return MarchaFantasma(
            kmh = kmh,
            frenada = pico >= VELOCIDAD_MINIMA_FRENADA_KMH && pico - kmh >= CAIDA_FRENADA_KMH,
            curva = giroCorto >= GIRO_CURVA_GRADOS && kmh >= VELOCIDAD_MINIMA_CURVA_KMH,
            recta = cubre && giroLargo < GIRO_RECTA_GRADOS && kmh >= VELOCIDAD_MINIMA_RECTA_KMH,
        )
    }

    /** Cambio de rumbo entre dos muestras por el camino corto del círculo, en grados (0 a 180). */
    private fun giroEntre(
        desde: Double,
        hasta: Double,
    ): Double = abs(((hasta - desde + MEDIA_VUELTA + VUELTA) % VUELTA + VUELTA) % VUELTA - MEDIA_VUELTA)
}
