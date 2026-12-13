package app.trombito.rallycopilot.motor.repeticion

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val DESPEGUE_FRACCION = 0.05
private const val DESPEGUE_MIN_S = 2.0
private const val DESPEGUE_MAX_S = 3.0
private const val LLEGADA_FRACCION = 0.12
private const val LLEGADA_MIN_S = 4.0
private const val LLEGADA_MAX_S = 10.0
private const val ORBITA_S = 6.0
private const val ORBITA_CORTA_S = 4.0
private const val LATERAL_S = 4.0
private const val CENITAL_S = 2.5
private const val GENERAL_S = 4.0
private const val VENTANA_MIN_S = 1.5
private const val HUECO_GENERAL_MIN_S = 3.5
private const val HOLGURA_GENERAL_S = 0.25

/** Lo más que se mueve un corte para caer en un golpe de la música (s). */
private const val ALINEAR_MAX_S = 0.4

private const val BARRIDO_ORBITA = 150.0
private const val BARRIDO_CUMBRE = 90.0
private const val BARRIDO_LLEGADA = 270.0
private const val BARRIDO_MIN = 45.0
private const val BARRIDO_MAX = 180.0

/** Barrido máximo (grados por segundo de ventana): con la curva suave, el pico es 1,5 veces la media. */
internal const val BARRIDO_MAX_POR_S = 24.0
private const val DISTANCIA_ORBITA_M = 250.0
private const val DISTANCIA_CUMBRE_M = 200.0
private const val DISTANCIA_LATERAL_M = 350.0
private const val ANGULO_LATERAL = 90.0
private const val MEDIA_VUELTA = 180.0
private const val TOLERANCIA_LADO_M = 1e-6

/** Planos cerrados: entre dos de ellos tiene que haber siempre un plano abierto. */
private val CERRADOS = setOf(TipoPlano.DESPEGUE, TipoPlano.ORBITA, TipoPlano.LATERAL, TipoPlano.LLEGADA)

/** Un tramo del guion con plano propio, en segundos de vídeo (el [intervalo]). */
internal class Ventana(
    val plano: TipoPlano,
    val intervalo: ClosedFloatingPointRange<Double>,
    val sCentro: Double,
    val signo: Int,
    val barrido: Double,
    val distanciaM: Double,
) {
    /** La misma ventana con otro intervalo; una órbita más corta recorta su barrido a la velocidad angular máxima. */
    fun conIntervalo(
        desde: Double,
        hasta: Double,
    ): Ventana =
        Ventana(
            plano,
            desde..hasta,
            sCentro,
            signo,
            if (plano == TipoPlano.ORBITA) min(barrido, BARRIDO_MAX_POR_S * (hasta - desde)) else barrido,
            distanciaM,
        )

    val desde: Double get() = intervalo.start
    val hasta: Double get() = intervalo.endInclusive

    /** Progreso 0..1 con curva suave dentro de la ventana. */
    fun progreso(tauS: Double): Double = Filtros.suave((tauS - desde) / (hasta - desde))
}

/**
 * Paso 4 de § 2.5 (la parte de «qué plano y cuándo»): reparte los destacados en planos sobre el tiempo del vídeo.
 * Reglas del guion: nunca dos órbitas seguidas, siempre un plano abierto (con hueco para ello) entre dos cerrados,
 * despegue al principio y llegada al final. Los tramos sin ventana son persecución.
 */
internal class Planificador(
    private val escena: Escena,
    private val reparto: RepartoTiempo,
    private val opciones: OpcionesRepeticion,
    private val azar: Random,
    private val golpesS: List<Double> = emptyList(),
) {
    private val d = reparto.duracionS
    private val tDespegue = (DESPEGUE_FRACCION * d).coerceIn(DESPEGUE_MIN_S, DESPEGUE_MAX_S)
    private val tLlegada = (LLEGADA_FRACCION * d).coerceIn(LLEGADA_MIN_S, LLEGADA_MAX_S)

    fun planificar(destacados: List<Candidato>): List<Ventana> {
        val ventanas = mutableListOf(Ventana(TipoPlano.DESPEGUE, 0.0..tDespegue, 0.0, 1, 0.0, 0.0))
        var previo: TipoPlano? = null
        for (c in destacados) {
            val plano = planoDe(c.tipo, previo)
            val nueva = plano?.let { ventanaPara(it, c, ventanas.last()) }
            if (nueva != null) {
                ventanas += nueva
                previo = plano
            }
        }
        val barrido = min(BARRIDO_LLEGADA, BARRIDO_MAX_POR_S * tLlegada)
        val largo = escena.ruta.largoM
        val signo = signoBajo(largo, barrido, DISTANCIA_ORBITA_M)
        ventanas += Ventana(TipoPlano.LLEGADA, (d - tLlegada)..d, largo, signo, barrido, 0.0)
        return alinearConGolpes(conGenerales(ventanas))
    }

    private fun planoDe(
        tipo: TipoDestacado,
        previo: TipoPlano?,
    ): TipoPlano? =
        when (tipo) {
            TipoDestacado.SALIDA_TRAMO, TipoDestacado.META_TRAMO -> null
            TipoDestacado.VELOCIDAD_MAXIMA -> TipoPlano.LATERAL
            TipoDestacado.CURVA_CERRADA -> TipoPlano.CENITAL
            TipoDestacado.PICO_G, TipoDestacado.CUMBRE -> orbitaOAlternativa(previo)
        }

    private fun orbitaOAlternativa(previo: TipoPlano?): TipoPlano =
        when {
            opciones.intensidadOrbitas <= 0.0 -> TipoPlano.LATERAL
            previo == TipoPlano.ORBITA -> TipoPlano.CENITAL
            else -> TipoPlano.ORBITA
        }

    private fun duracionDe(
        plano: TipoPlano,
        tipo: TipoDestacado,
    ): Double =
        when (plano) {
            TipoPlano.ORBITA -> if (tipo == TipoDestacado.CUMBRE) ORBITA_CORTA_S else ORBITA_S
            TipoPlano.LATERAL -> LATERAL_S
            TipoPlano.CENITAL -> CENITAL_S
            else -> GENERAL_S
        }

    /**
     * La ventana de [plano] para el destacado [c], o null si no cabe: deja siempre [HUECO_GENERAL_MIN_S] de hueco
     * con la
     * ventana [ultima] y con la llegada cuando los dos planos son cerrados.
     */
    private fun ventanaPara(
        plano: TipoPlano,
        c: Candidato,
        ultima: Ventana,
    ): Ventana? {
        val cerrado = plano in CERRADOS
        val hueco = if (cerrado) HUECO_GENERAL_MIN_S else 0.0
        val centro = reparto.tiempoEn(c.s)
        val mitad = duracionDe(plano, c.tipo) / 2.0
        val desde = max(centro - mitad, ultima.hasta + if (ultima.plano in CERRADOS) hueco else 0.0)
        val hasta = min(centro + mitad, d - tLlegada - hueco)
        return if (hasta - desde < VENTANA_MIN_S) null else ventana(plano, c, desde..hasta)
    }

    private fun ventana(
        plano: TipoPlano,
        c: Candidato,
        intervalo: ClosedFloatingPointRange<Double>,
    ): Ventana {
        val cumbre = c.tipo == TipoDestacado.CUMBRE
        val barrido =
            when (plano) {
                TipoPlano.ORBITA -> {
                    val pedido = (if (cumbre) BARRIDO_CUMBRE else BARRIDO_ORBITA) * opciones.intensidadOrbitas
                    val largo = intervalo.endInclusive - intervalo.start
                    min(pedido.coerceIn(BARRIDO_MIN, BARRIDO_MAX), BARRIDO_MAX_POR_S * largo)
                }

                TipoPlano.LATERAL -> {
                    ANGULO_LATERAL
                }

                else -> {
                    0.0
                }
            }
        val distancia =
            when (plano) {
                TipoPlano.ORBITA -> if (cumbre) DISTANCIA_CUMBRE_M else DISTANCIA_ORBITA_M
                TipoPlano.LATERAL -> DISTANCIA_LATERAL_M
                else -> 0.0
            }
        val signo = if (barrido > 0.0) signoBajo(c.s, barrido, max(distancia, 1.0)) else 1
        return Ventana(plano, intervalo, c.s, signo, barrido, distancia)
    }

    /** Signo del giro (+1 o −1) que lleva la cámara por el lado más bajo del relieve (el del valle). */
    fun signoBajo(
        s: Double,
        anguloFinal: Double,
        distanciaM: Double,
    ): Int {
        val ruta = escena.ruta
        val rumbo = ruta.rumboEn(s)
        val ox = ruta.xEn(s)
        val oy = ruta.yEn(s)

        fun media(signo: Int): Double =
            listOf(anguloFinal / 2.0, anguloFinal)
                .map { a ->
                    val az = Math.toRadians(rumbo + MEDIA_VUELTA + signo * a)
                    escena.terreno.altura(ox + distanciaM * sin(az), oy + distanciaM * cos(az))
                }.average()

        val positivo = media(1)
        val negativo = media(-1)
        return when {
            abs(positivo - negativo) < TOLERANCIA_LADO_M -> if (azar.nextBoolean()) 1 else -1
            positivo < negativo -> 1
            else -> -1
        }
    }

    /**
     * Cortes al compás: cada inicio y fin de ventana (menos el 0 y el final del vídeo) se mueve al golpe de la música
     * más cercano si cae a menos de [ALINEAR_MAX_S], sin romper el orden, la duración mínima ni el hueco que exigen dos
     * planos cerrados seguidos. Una órbita acortada recorta su barrido para no pasar de la velocidad angular máxima.
     */
    private fun alinearConGolpes(ventanas: List<Ventana>): List<Ventana> {
        if (golpesS.isEmpty()) return ventanas
        val resultado = ArrayList<Ventana>(ventanas.size)
        for ((i, w) in ventanas.withIndex()) {
            val previa = resultado.lastOrNull()
            val siguiente = ventanas.getOrNull(i + 1)
            val cerrada = w.plano in CERRADOS
            val huecoPrevio = if (previa != null && previa.plano in CERRADOS && cerrada) HUECO_GENERAL_MIN_S else 0.0
            val siguienteCerrada = siguiente != null && siguiente.plano in CERRADOS
            val huecoSiguiente = if (siguienteCerrada && cerrada) HUECO_GENERAL_MIN_S else 0.0
            var desde = w.desde
            var hasta = w.hasta
            if (previa != null) {
                val minimo = previa.hasta + huecoPrevio
                desde = golpeCercano(desde, max(minimo, 0.0), hasta - VENTANA_MIN_S)
            }
            if (siguiente != null) {
                hasta = golpeCercano(hasta, desde + VENTANA_MIN_S, siguiente.desde - huecoSiguiente)
            }
            resultado += if (desde == w.desde && hasta == w.hasta) w else w.conIntervalo(desde, hasta)
        }
        return resultado
    }

    /** El golpe más cercano a [t] dentro de ±[ALINEAR_MAX_S] y de [minimo]..[maximo]; [t] si no hay ninguno. */
    private fun golpeCercano(
        t: Double,
        minimo: Double,
        maximo: Double,
    ): Double =
        golpesS
            .filter { it in minimo..maximo && abs(it - t) <= ALINEAR_MAX_S }
            .minByOrNull { abs(it - t) } ?: t

    /** Mete un plano general entre dos planos cerrados (todos dejan hueco para ello). */
    private fun conGenerales(ventanas: List<Ventana>): List<Ventana> {
        val resultado = mutableListOf<Ventana>()
        for ((i, w) in ventanas.withIndex()) {
            resultado += w
            val siguiente = ventanas.getOrNull(i + 1)
            val hueco = (siguiente?.desde ?: w.hasta) - w.hasta
            val entreCerrados = siguiente != null && w.plano in CERRADOS && siguiente.plano in CERRADOS
            if (entreCerrados && hueco >= HUECO_GENERAL_MIN_S) {
                val duracion = min(GENERAL_S, hueco - 2 * HOLGURA_GENERAL_S)
                val desde = w.hasta + (hueco - duracion) / 2.0
                val s = reparto.distanciaEn(desde + duracion / 2.0)
                resultado += Ventana(TipoPlano.GENERAL, desde..(desde + duracion), s, 1, 0.0, 0.0)
            }
        }
        return resultado
    }
}
