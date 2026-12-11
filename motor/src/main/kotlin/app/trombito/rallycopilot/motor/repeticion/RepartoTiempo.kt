package app.trombito.rallycopilot.motor.repeticion

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min

private const val A_SINUOSIDAD = 1.5
private const val B_TRAMO = 4.0
private const val AMPLITUD_DESTACADO = 19.0
private const val SIGMA_DESTACADO_M = 120.0
private const val SIGMA_TRAMO_MUESTRAS = 10.0
private const val SIGMA_SINUOSIDAD_MUESTRAS = 20.0
private const val VENTANA_SINUOSIDAD_MUESTRAS = 10
private const val GRADOS_POR_M_SINUOSO = 1.5
private const val EXPONENTE_CAMPANA = -0.5

/**
 * Paso 3 de § 2.5: qué metro de ruta se ve en cada instante τ del vídeo, `s(τ)`. Sale de integrar una densidad
 * `dτ/ds ∝ peso(s)` estrictamente positiva y normalizarla para que τ(largo) = [duracionS]: por eso `s(τ)` es
 * monótona y estrictamente creciente y la duración es exacta.
 */
class RepartoTiempo private constructor(
    private val s: DoubleArray,
    private val tau: DoubleArray,
    val duracionS: Double,
) {
    /** Longitud de ruta que reparte (m). */
    val largoM: Double get() = s.last()

    /** Distancia de arco (m) que se ve en el instante [tauS] del vídeo (acotado a 0..[duracionS]). */
    fun distanciaEn(tauS: Double): Double = interpolar(tau, s, tauS.coerceIn(0.0, duracionS))

    /** Instante del vídeo (s) en que se ve la distancia [distanciaM] (acotada a la ruta). Inversa de [distanciaEn]. */
    fun tiempoEn(distanciaM: Double): Double = interpolar(s, tau, distanciaM.coerceIn(0.0, largoM))

    private fun interpolar(
        xs: DoubleArray,
        ys: DoubleArray,
        x: Double,
    ): Double {
        var lo = 0
        var hi = xs.size - 1
        while (hi - lo > 1) {
            val medio = (lo + hi) ushr 1
            if (xs[medio] <= x) lo = medio else hi = medio
        }
        val ancho = xs[hi] - xs[lo]
        val u = if (ancho > 0.0) ((x - xs[lo]) / ancho).coerceIn(0.0, 1.0) else 0.0
        return ys[lo] + u * (ys[hi] - ys[lo])
    }

    companion object {
        /**
         * Reparto de [duracionS] segundos sobre las [distancias] (m, estrictamente crecientes) con una densidad de
         * tiempo [pesos] (> 0) en cada una; integra con trapecios.
         */
        fun crear(
            distancias: DoubleArray,
            pesos: DoubleArray,
            duracionS: Double,
        ): RepartoTiempo {
            require(distancias.size >= 2 && distancias.size == pesos.size) { "Distancias y pesos no casan" }
            require(duracionS > 0.0) { "La duración debe ser positiva" }
            require(pesos.all { it > 0.0 && it.isFinite() }) { "Los pesos deben ser positivos" }
            val acumulado = DoubleArray(distancias.size)
            for (i in 1 until distancias.size) {
                val ds = distancias[i] - distancias[i - 1]
                require(ds > 0.0) { "Las distancias deben crecer" }
                acumulado[i] = acumulado[i - 1] + ds * (pesos[i] + pesos[i - 1]) / 2.0
            }
            val total = acumulado.last()
            val tau = DoubleArray(acumulado.size) { duracionS * acumulado[it] / total }
            tau[tau.lastIndex] = duracionS
            return RepartoTiempo(distancias.copyOf(), tau, duracionS)
        }
    }
}

/** Densidad de tiempo por muestra de la ruta y máscara (0..1, suave) de los tramos cronometrados. */
internal class Pesos(
    val peso: DoubleArray,
    val mascaraTramo: DoubleArray,
)

/** Calcula la densidad `1 + a·sinuosidad + b·dentroDeTramo + Σ campana(destacado)` de la ruta. */
internal object PesosTiempo {
    fun calcular(
        ruta: RutaLimpia,
        tramos: List<TramoEnRuta>,
        destacados: List<Candidato>,
        intensidad: Double,
    ): Pesos {
        val sinuosidad = sinuosidad(ruta)
        val mascara = mascaraTramo(ruta, tramos)
        val peso =
            DoubleArray(ruta.n) { i ->
                val campanas =
                    destacados.sumOf {
                        val z = (ruta.s[i] - it.s) / SIGMA_DESTACADO_M
                        AMPLITUD_DESTACADO * intensidad * exp(EXPONENTE_CAMPANA * z * z)
                    }
                1.0 + A_SINUOSIDAD * sinuosidad[i] + B_TRAMO * mascara[i] + campanas
            }
        return Pesos(peso, mascara)
    }

    private fun sinuosidad(ruta: RutaLimpia): DoubleArray {
        val k = VENTANA_SINUOSIDAD_MUESTRAS
        val cruda =
            DoubleArray(ruta.n) { i ->
                val a = maxOf(0, i - k)
                val b = min(ruta.n - 1, i + k)
                val metros = ruta.s[b] - ruta.s[a]
                min(1.0, abs(ruta.rumboContinuo[b] - ruta.rumboContinuo[a]) / metros / GRADOS_POR_M_SINUOSO)
            }
        return Filtros.gaussiano(cruda, SIGMA_SINUOSIDAD_MUESTRAS)
    }

    private fun mascaraTramo(
        ruta: RutaLimpia,
        tramos: List<TramoEnRuta>,
    ): DoubleArray {
        val dentro =
            DoubleArray(ruta.n) { i ->
                if (tramos.any { ruta.s[i] >= it.sDesde && ruta.s[i] <= it.sHasta }) 1.0 else 0.0
            }
        return Filtros.gaussiano(dentro, SIGMA_TRAMO_MUESTRAS)
    }
}
