package app.trombito.rallycopilot.motor.repeticion

import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val MUESTRAS_RUMBO = 3
private const val GRADOS_VUELTA = 360.0

/** Separación mínima (m) entre dos muestras: garantiza que `s` crece siempre, aunque la traza vuelva sobre sí misma. */
private const val SEPARACION_MIN_M = 1e-3

/**
 * Ruta limpia: traza recortada, sin zonas privadas, remuestreada a paso uniforme, suavizada y sin paradas.
 * Coordenadas planas en [proyeccion]; [s] es la distancia de arco acumulada (estrictamente creciente) y todas las
 * interpolaciones se hacen contra ella, no contra un paso supuesto. Necesita al menos dos muestras.
 */
internal class RutaLimpia(
    val proyeccion: ProyeccionPlana,
    val x: DoubleArray,
    val y: DoubleArray,
    val tiempoMs: DoubleArray,
    val velocidadMs: DoubleArray,
) {
    val n: Int = x.size

    /** Distancia de arco (m) de cada muestra. */
    val s: DoubleArray = DoubleArray(n)

    /** Rumbo continuo (grados, sin saltos de vuelta) de cada muestra, medido sobre ±3 muestras. */
    val rumboContinuo: DoubleArray = DoubleArray(n)

    /** Metros medios entre muestras vecinas. */
    val pasoM: Double

    /** Longitud total de la ruta (m). */
    val largoM: Double get() = s[n - 1]

    init {
        require(n >= 2) { "Una ruta limpia necesita al menos dos muestras" }
        for (i in 1 until n) s[i] = s[i - 1] + maxOf(hypot(x[i] - x[i - 1], y[i] - y[i - 1]), SEPARACION_MIN_M)
        pasoM = s[n - 1] / (n - 1)
        var previo = 0.0
        for (i in 0 until n) {
            val a = maxOf(0, i - MUESTRAS_RUMBO)
            val b = minOf(n - 1, i + MUESTRAS_RUMBO)
            var h = Math.toDegrees(atan2(x[b] - x[a], y[b] - y[a]))
            if (i > 0) h += GRADOS_VUELTA * ((previo - h) / GRADOS_VUELTA).roundToInt()
            rumboContinuo[i] = h
            previo = h
        }
    }

    /** Interpola [valores] (una por muestra) en la distancia de arco [sq] (acotada a la ruta), contra [s]. */
    fun interpolar(
        valores: DoubleArray,
        sq: Double,
    ): Double {
        val q = sq.coerceIn(0.0, s[n - 1])
        var lo = 0
        var hi = n - 1
        while (hi - lo > 1) {
            val medio = (lo + hi) ushr 1
            if (s[medio] <= q) lo = medio else hi = medio
        }
        val u = (q - s[lo]) / (s[hi] - s[lo])
        return valores[lo] + (valores[hi] - valores[lo]) * u
    }

    fun xEn(sq: Double): Double = interpolar(x, sq)

    fun yEn(sq: Double): Double = interpolar(y, sq)

    fun tiempoEn(sq: Double): Double = interpolar(tiempoMs, sq)

    fun velocidadEn(sq: Double): Double = interpolar(velocidadMs, sq)

    /** Rumbo (0–360) de la marcha en [sq]. */
    fun rumboEn(sq: Double): Double = ((interpolar(rumboContinuo, sq) % GRADOS_VUELTA) + GRADOS_VUELTA) % GRADOS_VUELTA

    /** Rumbo continuo (sin saltos de vuelta) en [sq]. */
    fun rumboContinuoEn(sq: Double): Double = interpolar(rumboContinuo, sq)

    /** Distancia de arco del instante [t] (ms), o null si cae fuera de la ruta. */
    fun distanciaEnTiempo(t: Double): Double? {
        if (t < tiempoMs[0] || t > tiempoMs[n - 1]) return null
        var lo = 0
        var hi = n - 1
        while (hi - lo > 1) {
            val medio = (lo + hi) ushr 1
            if (tiempoMs[medio] < t) lo = medio else hi = medio
        }
        val dt = tiempoMs[hi] - tiempoMs[lo]
        val u = if (dt > 0.0) ((t - tiempoMs[lo]) / dt).coerceIn(0.0, 1.0) else 0.0
        return s[lo] + u * (s[hi] - s[lo])
    }

    /** Índice de la muestra más cercana a ([px], [py]) y la distancia (m) a ella. */
    fun masCercana(
        px: Double,
        py: Double,
    ): Pair<Int, Double> {
        var mejor = 0
        var distancia = Double.MAX_VALUE
        for (i in 0 until n) {
            val d = hypot(x[i] - px, y[i] - py)
            if (d < distancia) {
                distancia = d
                mejor = i
            }
        }
        return mejor to distancia
    }
}
