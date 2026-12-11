package app.trombito.rallycopilot.motor.notas

import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Ventana del suavizado gaussiano: ±3 sigmas; el exponente de la campana es −z²/2. */
private const val SIGMAS_VENTANA = 3.0
private const val EXPONENTE_GAUSS = -0.5

/**
 * Traza plana en metros (x al este, y al norte, origen en el primer punto) con muestras equiespaciadas.
 * [s] es la distancia en metros desde el inicio de la polilínea original hasta cada muestra.
 */
class TrazaPlana(
    val x: DoubleArray,
    val y: DoubleArray,
    val s: DoubleArray,
) {
    val size: Int get() = x.size
}

/**
 * Primera etapa del motor de notas: proyecta la polilínea a un plano local (equirectangular centrado en la
 * latitud media), la remuestrea a paso fijo por longitud de arco y la suaviza con un núcleo gaussiano antes de
 * derivar. Antes de remuestrear descarta los valores atípicos aislados del GPS ([esPico]). Puro y determinista.
 */
object Remuestreo {
    const val PASO_M = 5.0
    const val SIGMA_M = 10.0

    /** Desvío mínimo (m) del eje para que un punto suelto sea un pico y no el ruido normal del GPS. */
    const val PICO_DESVIO_MIN_M = 10.0

    /**
     * Distancia máxima (m) entre los vecinos de un pico: se aparta y vuelve en poco recorrido. Con un GPS a 1 Hz por
     * encima de ~70 km/h los vecinos quedan a más y el filtro no actúa: solo cubre trazas densas (GPX, rutas).
     */
    const val PICO_CUERDA_MAX_M = 40.0

    /** Giro máximo (grados) de la traza en los vecinos del punto al quitarlo: sin él, la traza sigue recta. */
    const val PICO_GIRO_MAX_GRADOS = 25.0
    private const val LONGITUD_MIN_M = 1e-9
    private const val CUERDA_MIN_M = 1.0
    private const val SEMICIRCULO_GRADOS = 180.0
    private const val CIRCULO_GRADOS = 360.0

    private val VACIA = TrazaPlana(DoubleArray(0), DoubleArray(0), DoubleArray(0))

    /**
     * Devuelve la traza remuestreada cada [pasoM] metros y suavizada con sigma = [sigmaM] (ventana ±3 sigma,
     * renormalizada en los extremos, donde faltan vecinos). Con menos de dos puntos distintos devuelve una traza
     * vacía. La última muestra es la última múltiplo de [pasoM] que cabe en la polilínea; con [sigmaM] = 0 no se
     * suaviza.
     */
    fun remuestrear(
        puntos: List<PuntoGeo>,
        pasoM: Double = PASO_M,
        sigmaM: Double = SIGMA_M,
    ): TrazaPlana {
        require(pasoM.isFinite() && pasoM > 0.0) { "Paso inválido: $pasoM" }
        require(sigmaM.isFinite() && sigmaM >= 0.0) { "Sigma inválida: $sigmaM" }
        return if (puntos.size < 2) VACIA else muestrear(puntos, pasoM, sigmaM)
    }

    private fun muestrear(
        puntos: List<PuntoGeo>,
        pasoM: Double,
        sigmaM: Double,
    ): TrazaPlana {
        val plano = proyectar(puntos)
        val (xs, ys, acumulada) = plano
        val total = acumulada.last()
        if (total <= 0.0) return VACIA
        val n = (total / pasoM).toInt() + 1
        val rx = DoubleArray(n)
        val ry = DoubleArray(n)
        val rs = DoubleArray(n) { it * pasoM }
        val sSalida = if (plano.original === acumulada) rs else aOriginal(rs, acumulada, plano.original)
        var tramo = 0
        for (k in 0 until n) {
            while (tramo < acumulada.size - 2 && acumulada[tramo + 1] < rs[k]) tramo++
            val largo = acumulada[tramo + 1] - acumulada[tramo]
            val t = if (largo <= 0.0) 0.0 else ((rs[k] - acumulada[tramo]) / largo).coerceIn(0.0, 1.0)
            rx[k] = xs[tramo] + t * (xs[tramo + 1] - xs[tramo])
            ry[k] = ys[tramo] + t * (ys[tramo + 1] - ys[tramo])
        }
        return TrazaPlana(suavizar(rx, pasoM, sigmaM), suavizar(ry, pasoM, sigmaM), sSalida)
    }

    /** Puntos sin los picos; [acumulada] es la distancia sin ellos y [original], la de la polilínea dada. */
    @Suppress("ArrayInDataClass") // uso interno, nunca se compara
    private data class Proyeccion(
        val x: DoubleArray,
        val y: DoubleArray,
        val acumulada: DoubleArray,
        val original: DoubleArray,
    )

    private fun proyectar(puntos: List<PuntoGeo>): Proyeccion {
        val plano = ProyeccionPlana.deTraza(puntos)
        val x0 = DoubleArray(puntos.size) { plano.x(puntos[it]) }
        val y0 = DoubleArray(puntos.size) { plano.y(puntos[it]) }
        val a0 = longitudAcumulada(x0, y0)
        val quedan = (x0.indices).filterNot { esPico(x0, y0, it) }
        if (quedan.size == x0.size) return Proyeccion(x0, y0, a0, a0)
        val xs = DoubleArray(quedan.size) { x0[quedan[it]] }
        val ys = DoubleArray(quedan.size) { y0[quedan[it]] }
        return Proyeccion(xs, ys, longitudAcumulada(xs, ys), DoubleArray(quedan.size) { a0[quedan[it]] })
    }

    private fun longitudAcumulada(
        xs: DoubleArray,
        ys: DoubleArray,
    ): DoubleArray {
        val acumulada = DoubleArray(xs.size)
        for (i in 1 until xs.size) {
            acumulada[i] = acumulada[i - 1] + hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
        }
        return acumulada
    }

    /** Distancias sobre la polilínea original que corresponden a las [rs] (crecientes) sobre la que no tiene picos. */
    private fun aOriginal(
        rs: DoubleArray,
        acumulada: DoubleArray,
        original: DoubleArray,
    ): DoubleArray {
        var i = 0
        return DoubleArray(rs.size) { k ->
            while (i < acumulada.size - 2 && acumulada[i + 1] < rs[k]) i++
            val largo = acumulada[i + 1] - acumulada[i]
            val t = if (largo <= 0.0) 0.0 else ((rs[k] - acumulada[i]) / largo).coerceIn(0.0, 1.0)
            original[i] + t * (original[i + 1] - original[i])
        }
    }

    /**
     * `true` si el punto [i] es un valor atípico aislado del GPS: se aparta del eje de sus vecinos [PICO_DESVIO_MIN_M]
     * o más, los vecinos están a [PICO_CUERDA_MAX_M] o menos entre sí (vuelve enseguida) y, sin él, la traza sigue
     * recta (los giros en los vecinos no pasan de [PICO_GIRO_MAX_GRADOS]). Una esquina o una horquilla real no
     * cumple lo último. No se mira el primer ni el último par de puntos.
     */
    @Suppress("ReturnCount") // tres «no es pico» tempranos
    private fun esPico(
        x: DoubleArray,
        y: DoubleArray,
        i: Int,
    ): Boolean {
        if (i < 2 || i + 2 >= x.size) return false
        val entrada = doubleArrayOf(x[i - 1] - x[i - 2], y[i - 1] - y[i - 2])
        val salida = doubleArrayOf(x[i + 2] - x[i + 1], y[i + 2] - y[i + 1])
        if (hypot(entrada[0], entrada[1]) < LONGITUD_MIN_M || hypot(salida[0], salida[1]) < LONGITUD_MIN_M) return false
        val cuerda = doubleArrayOf(x[i + 1] - x[i - 1], y[i + 1] - y[i - 1])
        val largo = hypot(cuerda[0], cuerda[1])
        val px = x[i] - x[i - 1]
        val py = y[i] - y[i - 1]
        val desvio = if (largo < CUERDA_MIN_M) hypot(px, py) else abs(cuerda[0] * py - cuerda[1] * px) / largo
        val sigueRecta =
            if (largo < CUERDA_MIN_M) {
                giroGrados(entrada, salida) <= PICO_GIRO_MAX_GRADOS
            } else {
                largo <= PICO_CUERDA_MAX_M &&
                    giroGrados(entrada, cuerda) <= PICO_GIRO_MAX_GRADOS &&
                    giroGrados(cuerda, salida) <= PICO_GIRO_MAX_GRADOS
            }
        return desvio >= PICO_DESVIO_MIN_M && sigueRecta
    }

    /** Ángulo (0–180°) entre dos vectores. */
    private fun giroGrados(
        a: DoubleArray,
        b: DoubleArray,
    ): Double {
        val d = Math.toDegrees(atan2(b[1], b[0]) - atan2(a[1], a[0]))
        return abs((d + SEMICIRCULO_GRADOS + CIRCULO_GRADOS) % CIRCULO_GRADOS - SEMICIRCULO_GRADOS)
    }

    private fun suavizar(
        valores: DoubleArray,
        pasoM: Double,
        sigmaM: Double,
    ): DoubleArray {
        if (sigmaM == 0.0) return valores
        val semiancho = (SIGMAS_VENTANA * sigmaM / pasoM).roundToInt().coerceAtLeast(1)
        val pesos =
            DoubleArray(2 * semiancho + 1) {
                val z = (it - semiancho) * pasoM / sigmaM
                exp(EXPONENTE_GAUSS * z * z)
            }
        return DoubleArray(valores.size) { i ->
            var suma = 0.0
            var peso = 0.0
            for (j in maxOf(0, i - semiancho)..minOf(valores.lastIndex, i + semiancho)) {
                val w = pesos[j - i + semiancho]
                suma += w * valores[j]
                peso += w
            }
            suma / peso
        }
    }
}
