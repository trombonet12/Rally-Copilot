package app.trombito.rallycopilot.motor.repeticion

import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

private const val SIGMAS_NUCLEO = 3.0
private const val EXPONENTE_GAUSS = -0.5
private const val SUAVE_A = 3.0
private const val SUAVE_B = 2.0

/** Filtros 1D sobre series muestreadas de forma uniforme. Puros y deterministas. */
internal object Filtros {
    /**
     * Suavizado gaussiano simétrico (sin desfase) de [x] con [sigma] muestras. Con [extremosFijos] los bordes se
     * reflejan de forma impar (el primer y el último valor no se mueven en una recta); si no, se renormaliza el
     * núcleo recortado.
     */
    fun gaussiano(
        x: DoubleArray,
        sigma: Double,
        extremosFijos: Boolean = false,
    ): DoubleArray {
        if (x.size < 2 || sigma <= 0.0) return x.copyOf()
        val radio = ceil(SIGMAS_NUCLEO * sigma).toInt()
        val pesos = DoubleArray(radio + 1) { exp(EXPONENTE_GAUSS * (it / sigma) * (it / sigma)) }
        return DoubleArray(x.size) { i ->
            var suma = 0.0
            var total = 0.0
            for (k in -radio..radio) {
                val j = i + k
                val valor = valorEn(x, j, extremosFijos)
                if (valor != null) {
                    val p = pesos[if (k < 0) -k else k]
                    suma += p * valor
                    total += p
                }
            }
            suma / total
        }
    }

    private fun valorEn(
        x: DoubleArray,
        j: Int,
        reflejar: Boolean,
    ): Double? {
        val ultimo = x.lastIndex
        return when {
            j in 0..ultimo -> x[j]
            !reflejar -> null
            j < 0 -> 2.0 * x[0] - x[min(-j, ultimo)]
            else -> 2.0 * x[ultimo] - x[max(2 * ultimo - j, 0)]
        }
    }

    /** Máximo de [x] en una ventana de ±[radio] muestras (la envolvente que anticipa los obstáculos). */
    fun maximoDeslizante(
        x: DoubleArray,
        radio: Int,
    ): DoubleArray =
        DoubleArray(x.size) { i ->
            var m = x[i]
            for (j in max(0, i - radio)..min(x.lastIndex, i + radio)) m = max(m, x[j])
            m
        }

    /**
     * La menor serie que está por encima de [x] y cambia como mucho [maxPaso] entre muestras vecinas: solo sube,
     * nunca baja de [x], y empieza a subir antes de un pico (anticipa) y baja después.
     */
    fun cotaLipschitz(
        x: DoubleArray,
        maxPaso: Double,
    ): DoubleArray {
        val y = x.copyOf()
        for (i in 1 until y.size) y[i] = max(y[i], y[i - 1] - maxPaso)
        for (i in y.size - 2 downTo 0) y[i] = max(y[i], y[i + 1] - maxPaso)
        return y
    }

    /** Sigue a [x] sin cambiar más de [maxPaso] entre muestras (limita la velocidad, por ejemplo la angular). */
    fun limitarPaso(
        x: DoubleArray,
        maxPaso: Double,
    ): DoubleArray {
        val y = x.copyOf()
        for (i in 1 until y.size) y[i] = y[i].coerceIn(y[i - 1] - maxPaso, y[i - 1] + maxPaso)
        return y
    }

    /** Curva suave 0..1 con derivada nula en los extremos. */
    fun suave(t: Double): Double {
        val u = t.coerceIn(0.0, 1.0)
        return u * u * (SUAVE_A - SUAVE_B * u)
    }

    /** Interpolación lineal de [a] a [b]. */
    fun mezcla(
        a: Double,
        b: Double,
        t: Double,
    ): Double = a + (b - a) * t
}
