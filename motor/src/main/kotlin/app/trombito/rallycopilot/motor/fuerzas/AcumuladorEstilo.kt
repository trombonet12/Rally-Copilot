package app.trombito.rallycopilot.motor.fuerzas

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/** Umbrales (en g) y márgenes con los que se cuentan las maniobras bruscas y el exceso de velocidad. */
object UmbralesEstilo {
    /** Frenada brusca: longitudinal ≤ este valor. */
    const val FRENADA_G = -0.30f

    /** Aceleración brusca: longitudinal ≥ este valor. */
    const val ACELERACION_G = 0.25f

    /** Curva brusca: |lateral| ≥ este valor. */
    const val CURVA_G = 0.35f

    /** Se va «sobre el límite» con velocidad > límite + este margen (km/h). */
    const val MARGEN_LIMITE_KMH = 5.0
}

/**
 * Resumen del estilo de conducción de un viaje (o de varios, con [combinar]). [maxFrenadaG] es la magnitud (positiva)
 * de la mayor frenada. Los tiempos con límite alimentan la fracción y el exceso medio y permiten sumar viajes. [rosa]
 * es el tiempo por dirección e intensidad de fuerza G y [picos] los mayores picos (del mayor al menor; con posición,
 * solo se rellenan si se pasa la posición de cada fijación).
 */
data class ResumenEstilo(
    val segundos: Double,
    val distanciaM: Double,
    val maxFrenadaG: Float,
    val maxAceleracionG: Float,
    val maxLateralG: Float,
    val frenadasBruscas: Int,
    val aceleracionesBruscas: Int,
    val curvasBruscas: Int,
    /** Segundos con límite de velocidad conocido. */
    val segundosConLimite: Double,
    /** Segundos, de los anteriores, yendo por encima del límite + margen. */
    val segundosSobreLimite: Double,
    /** Suma de (exceso sobre el límite en km/h × segundos) en los segundos sobre el límite. */
    val excesoKmhSegundos: Double,
    val suavidad: Int,
    val rosa: RosaG = RosaG.VACIA,
    val picos: List<PicoG> = emptyList(),
) {
    /** Fracción (0–1) del tiempo con límite conocido que se fue sobre el límite + margen. */
    val fraccionSobreLimite: Float
        get() = if (segundosConLimite > 0.0) (segundosSobreLimite / segundosConLimite).toFloat() else 0f

    /** Exceso medio (km/h) sobre el límite mientras se iba por encima; 0 si no se fue nunca. */
    val excesoMedioKmh: Float
        get() = if (segundosSobreLimite > 0.0) (excesoKmhSegundos / segundosSobreLimite).toFloat() else 0f

    companion object {
        /**
         * Suma varios viajes: tiempos, distancias, eventos y tiempos de exceso se suman; los máximos son el máximo de
         * todos; la suavidad es la media ponderada por distancia (el percentil no se puede fusionar). Null si no hay
         * ninguno. Las rosas se suman y de los picos de todos se quedan los [MAXIMO_PICOS_G] mayores.
         */
        fun combinar(resumenes: Collection<ResumenEstilo>): ResumenEstilo? {
            if (resumenes.isEmpty()) return null
            val pesoTotal = resumenes.sumOf { max(it.distanciaM, 1.0) }
            return ResumenEstilo(
                segundos = resumenes.sumOf { it.segundos },
                distanciaM = resumenes.sumOf { it.distanciaM },
                maxFrenadaG = resumenes.maxOf { it.maxFrenadaG },
                maxAceleracionG = resumenes.maxOf { it.maxAceleracionG },
                maxLateralG = resumenes.maxOf { it.maxLateralG },
                frenadasBruscas = resumenes.sumOf { it.frenadasBruscas },
                aceleracionesBruscas = resumenes.sumOf { it.aceleracionesBruscas },
                curvasBruscas = resumenes.sumOf { it.curvasBruscas },
                segundosConLimite = resumenes.sumOf { it.segundosConLimite },
                segundosSobreLimite = resumenes.sumOf { it.segundosSobreLimite },
                excesoKmhSegundos = resumenes.sumOf { it.excesoKmhSegundos },
                suavidad = (resumenes.sumOf { it.suavidad * max(it.distanciaM, 1.0) } / pesoTotal).roundToInt(),
                rosa = resumenes.map { it.rosa }.reduce(RosaG::plus),
                picos = resumenes.flatMap { it.picos }.sortedByDescending { it.g }.take(MAXIMO_PICOS_G),
            )
        }
    }
}

/**
 * Nota de suavidad de 0 (muy brusco) a 100 (muy suave):
 *
 * `suavidad = 100 − penaEventos − penaFuerza`, redondeada y acotada a 0..100, con
 * - `penaEventos = 50 · min(1, eventosPor100km / 30)`, donde `eventosPor100km` = (frenadas + aceleraciones +
 *   curvas bruscas) / (km / 100) y los km se toman como mínimo 1;
 * - `penaFuerza = 50 · clamp((p95 − 0,10) / (0,45 − 0,10), 0, 1)`, donde `p95` es el percentil 95 de la fuerza total
 *   |g| = √(longitudinal² + lateral²): hasta 0,10 g no penaliza y desde 0,45 g penaliza el máximo.
 *
 * Sin muestras de fuerza vale 100.
 */
object Suavidad {
    const val EVENTOS_100KM_MAX = 30.0
    const val P95_SIN_PENA_G = 0.10
    const val P95_MAX_G = 0.45
    private const val PENA_MAX = 50.0
    private const val KM_MINIMOS = 1.0
    private const val POR_CIEN_KM = 100.0
    const val NOTA_MAX = 100
    private const val METROS_POR_KM = 1_000.0

    fun calcular(
        eventos: Int,
        distanciaM: Double,
        p95G: Double,
    ): Int {
        val km = max(distanciaM / METROS_POR_KM, KM_MINIMOS)
        val eventosPor100Km = eventos / (km / POR_CIEN_KM)
        val penaEventos = PENA_MAX * (eventosPor100Km / EVENTOS_100KM_MAX).coerceIn(0.0, 1.0)
        val penaFuerza = PENA_MAX * ((p95G - P95_SIN_PENA_G) / (P95_MAX_G - P95_SIN_PENA_G)).coerceIn(0.0, 1.0)
        return (NOTA_MAX - penaEventos - penaFuerza).roundToInt().coerceIn(0, NOTA_MAX)
    }
}

/**
 * Acumula el estilo de conducción de un viaje fijación a fijación. Cada evento (frenada, aceleración, curva) cuenta
 * una vez hasta que la fuerza deja de pasar el umbral ([UmbralesEstilo]). Sobre el límite solo cuenta el tiempo con
 * límite conocido y la velocidad > límite + [UmbralesEstilo.MARGEN_LIMITE_KMH]. Los intervalos entre fijaciones
 * ≤ 0 o > [DT_MAX_MS] no suman tiempo ni distancia. No es concurrente.
 */
class AcumuladorEstilo {
    private var ultimoMs: Long? = null
    private var segundos = 0.0
    private var distanciaM = 0.0
    private var maxFrenada = 0f
    private var maxAceleracion = 0f
    private var maxLateral = 0f
    private var frenadas = 0
    private var aceleraciones = 0
    private var curvas = 0
    private var enFrenada = false
    private var enAceleracion = false
    private var enCurva = false
    private var segundosConLimite = 0.0
    private var segundosSobreLimite = 0.0
    private var excesoKmhSegundos = 0.0
    private val histograma = IntArray(BINS)
    private var muestras = 0
    private var primeroMs: Long? = null
    private var ultimaMuestraMs: Long? = null
    private val rosa = AcumuladorRosa()
    private val picos = AcumuladorPicos()

    /**
     * Una fijación en [tiempoMs] (reloj monótono) con la [velocidadMs] (m/s) del coche, la [muestra] de fuerza si ya
     * se pudo calcular y el [limiteKmh] de la vía (null si no se conoce). La [posicion] de la fijación sitúa los
     * picos de fuerza; sin ella la rosa se acumula igual pero no se guardan picos.
     */
    fun anadir(
        tiempoMs: Long,
        velocidadMs: Double?,
        muestra: MuestraG?,
        limiteKmh: Int?,
        posicion: PuntoGeo? = null,
    ) {
        val anterior = ultimoMs
        ultimoMs = tiempoMs
        val primero = primeroMs ?: tiempoMs.also { primeroMs = it }
        if (anterior != null) sumarIntervalo((tiempoMs - anterior) / MS_POR_S, velocidadMs, limiteKmh)
        if (muestra != null) {
            sumarFuerza(muestra)
            sumarRosaYPicos(muestra, (tiempoMs - primero) / MS_POR_S, posicion, anterior)
        } else if (ultimaMuestraMs?.let { tiempoMs - it >= CalculadorFuerzas.DT_MIN_MS } == true) {
            // Sin muestra y no por ser un intervalo demasiado corto: el calculador se reinició o volvió a anclarse
            // (hueco, salto, velocidad ausente), así que la rosa no cuenta desde la muestra de antes.
            ultimaMuestraMs = null
        }
    }

    /**
     * La rosa cuenta el tiempo desde la muestra anterior (o, la primera, desde la fijación anterior) si no hubo hueco;
     * los picos, con su segundo del viaje.
     */
    private fun sumarRosaYPicos(
        muestra: MuestraG,
        segundoViaje: Double,
        posicion: PuntoGeo?,
        fijacionAnteriorMs: Long?,
    ) {
        val desdeMs = ultimaMuestraMs ?: fijacionAnteriorMs
        ultimaMuestraMs = muestra.tiempoMs
        val dtMs = if (desdeMs == null) 0L else muestra.tiempoMs - desdeMs
        if (dtMs in 1..CalculadorFuerzas.DT_MAX_MS) rosa.sumar(muestra, dtMs / MS_POR_S)
        if (posicion != null) picos.registrar(muestra, segundoViaje, posicion)
    }

    private fun sumarIntervalo(
        dtS: Double,
        velocidadMs: Double?,
        limiteKmh: Int?,
    ) {
        if (dtS <= 0.0 || dtS * MS_POR_S > DT_MAX_MS) return
        val v = velocidadMs?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        segundos += dtS
        distanciaM += v * dtS
        if (limiteKmh != null) {
            segundosConLimite += dtS
            val exceso = v * MS_A_KMH - limiteKmh
            if (exceso > UmbralesEstilo.MARGEN_LIMITE_KMH) {
                segundosSobreLimite += dtS
                excesoKmhSegundos += exceso * dtS
            }
        }
    }

    private fun sumarFuerza(muestra: MuestraG) {
        val l = muestra.longitudinalG
        val t = muestra.lateralG
        muestras++
        histograma[(hypot(l.toDouble(), t.toDouble()) * BINS_POR_G).toInt().coerceAtMost(BINS - 1)]++
        if (l < 0f) maxFrenada = max(maxFrenada, -l)
        if (l > 0f) maxAceleracion = max(maxAceleracion, l)
        maxLateral = max(maxLateral, abs(t))
        if (l <= UmbralesEstilo.FRENADA_G) {
            if (!enFrenada) frenadas++
            enFrenada = true
        } else {
            enFrenada = false
        }
        if (l >= UmbralesEstilo.ACELERACION_G) {
            if (!enAceleracion) aceleraciones++
            enAceleracion = true
        } else {
            enAceleracion = false
        }
        if (abs(t) >= UmbralesEstilo.CURVA_G) {
            if (!enCurva) curvas++
            enCurva = true
        } else {
            enCurva = false
        }
    }

    /** Percentil 95 de la fuerza total |g| (resolución de 0,01 g; 0 sin muestras). */
    fun percentil95G(): Double {
        if (muestras == 0) return 0.0
        val objetivo = ceil(muestras * PERCENTIL).toInt().coerceAtLeast(1)
        var acumulado = 0
        var bin = 0
        while (bin < BINS - 1) {
            acumulado += histograma[bin]
            if (acumulado >= objetivo) break
            bin++
        }
        return bin / BINS_POR_G
    }

    /** El estilo acumulado hasta ahora. */
    fun resumen(): ResumenEstilo =
        ResumenEstilo(
            segundos = segundos,
            distanciaM = distanciaM,
            maxFrenadaG = maxFrenada,
            maxAceleracionG = maxAceleracion,
            maxLateralG = maxLateral,
            frenadasBruscas = frenadas,
            aceleracionesBruscas = aceleraciones,
            curvasBruscas = curvas,
            segundosConLimite = segundosConLimite,
            segundosSobreLimite = segundosSobreLimite,
            excesoKmhSegundos = excesoKmhSegundos,
            suavidad =
                if (muestras == 0) {
                    Suavidad.NOTA_MAX
                } else {
                    Suavidad.calcular(frenadas + aceleraciones + curvas, distanciaM, percentil95G())
                },
            rosa = rosa.rosa(),
            picos = picos.picos(),
        )

    companion object {
        /** Intervalo máximo entre fijaciones que cuenta como tiempo conducido. */
        const val DT_MAX_MS = 5_000L

        private const val MS_POR_S = 1_000.0
        private const val MS_A_KMH = 3.6
        private const val BINS_POR_G = 100.0
        private const val BINS = 101
        private const val PERCENTIL = 0.95
    }
}
