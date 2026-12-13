package app.trombito.rallycopilot.motor.repeticion

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * «Bajo y con horizonte»: en los planos bajos la cámara no sube para despejar el relieve; antes se aparta hacia el lado
 * del valle ([DESVIOS_GRADOS]) y se aleja ([FACTORES_ALEJAR], hasta 3 veces la distancia del plano). Se busca cada
 * [BUSQUEDA_S] segundos de vídeo y se interpola; la elevación solo sube si nada de eso basta.
 */
private const val ALEJAR_MAX_ABIERTO = 3.0
private const val ALEJAR_MAX_ORBITA = 1.5
private const val ALEJAR_MAX_GENERAL = 1.6
private val FACTORES_ALEJAR = doubleArrayOf(1.0, 1.4, 2.0, 3.0)
private val DESVIOS_GRADOS = doubleArrayOf(-75.0, -50.0, -25.0, 0.0, 25.0, 50.0, 75.0)
private const val DESVIO_MAX_PERSECUCION = 75.0
private const val DESVIO_MAX_GENERAL = 45.0
private const val BUSQUEDA_S = 0.2
private const val COSTE_GRADO_POR_DESVIO = 0.03
private const val COSTE_GRADO_POR_FACTOR = 1.5
private const val COSTE_CAMBIO_DESVIO = 1.5
private const val COSTE_CAMBIO_FACTOR = 1.5
private const val COTA_COSTE_GRADOS = 60.0
private const val ELEVACION_COMODA_GRADOS = 18.0
private const val COSTE_EXCESO = 0.04
private const val SIGMA_DESVIO_S = 0.9
private const val DESVIO_MAX_GRADOS_S = 25.0
private const val VENTANA_FACTOR_S = 1.0
private const val SIGMA_FACTOR_S = 0.6
private const val TOLERANCIA = 1e-9

/** Desvío de acimut (grados, + o −) y factor de distancia por fotograma. */
internal class AjusteBajo(
    val desvio: DoubleArray,
    val factor: DoubleArray,
)

/** Lo que ya se sabe de cada fotograma antes de decidir la elevación: objetivo, coche, acimut y distancia finales. */
internal class Encuadre(
    val objetivo: List<Vec3>,
    val coche: List<Vec3>,
    val acimut: DoubleArray,
    val distancia: List<Double>,
)

/**
 * Elige el desvío de acimut y el factor de distancia de los planos bajos como el camino de menor coste en el tiempo
 * (Viterbi sobre una rejilla de desvíos × factores, un estado cada [BUSQUEDA_S] s): cada estado cuesta la elevación
 * mínima que despeja el relieve (o la deseada, si es mayor) y cada cambio de desvío o de factor, un poco. Así la
 * cámara se queda del lado del valle y no baila entre lados que valen lo mismo. El factor pasa por la envolvente
 * anticipada y el desvío se suaviza y limita en velocidad; la elevación final se vuelve a comprobar con ellos.
 */
internal class EncuadreBajo(
    private val terreno: Terreno,
    private val fps: Int,
    private val fotogramas: Int,
) {
    private val nf = FACTORES_ALEJAR.size
    private val estados = DESVIOS_GRADOS.size * nf

    fun buscar(
        planos: List<TipoPlano>,
        deseada: DoubleArray,
        e: Encuadre,
    ): AjusteBajo {
        val clave = clavesDeBusqueda()
        val costes = clave.map { costesDelFotograma(planos[it], deseada[it], e, it) }
        val camino = caminoMinimo(costes)
        val desvio = interpolar(clave, DoubleArray(clave.size) { DESVIOS_GRADOS[camino[it] / nf] })
        val factor = interpolar(clave, DoubleArray(clave.size) { FACTORES_ALEJAR[camino[it] % nf] })
        val radio = (VENTANA_FACTOR_S * fps).roundToInt()
        val envolvente = Filtros.gaussiano(Filtros.maximoDeslizante(factor, radio), SIGMA_FACTOR_S * fps)
        val desvioSuave =
            Filtros.limitarPaso(Filtros.gaussiano(desvio, SIGMA_DESVIO_S * fps), DESVIO_MAX_GRADOS_S / fps)
        return AjusteBajo(desvioSuave, DoubleArray(fotogramas) { max(1.0, envolvente[it]) })
    }

    /** Fotogramas en que se busca (cada [BUSQUEDA_S] s y siempre el último). */
    private fun clavesDeBusqueda(): List<Int> {
        val paso = max(1, (BUSQUEDA_S * fps).roundToInt())
        val clave = (0 until fotogramas step paso).toMutableList()
        if (clave.last() != fotogramas - 1) clave += fotogramas - 1
        return clave
    }

    /** Coste de cada estado (desvío, factor) en el fotograma [n]; [Double.MAX_VALUE] si el plano no lo permite. */
    private fun costesDelFotograma(
        plano: TipoPlano,
        deseada: Double,
        e: Encuadre,
        n: Int,
    ): DoubleArray {
        val maxFactor = factorMaximo(plano)
        val maxDesvio = desvioMaximo(plano)
        val flexible = maxFactor > 1.0 || maxDesvio > 0.0
        return DoubleArray(estados) { st ->
            val desvio = DESVIOS_GRADOS[st / nf]
            val factor = FACTORES_ALEJAR[st % nf]
            val dentro = abs(desvio) <= maxDesvio + TOLERANCIA && factor <= maxFactor + TOLERANCIA
            val permitido = if (flexible) dentro else st == ESTADO_BASE
            when {
                !permitido -> Double.MAX_VALUE
                !flexible -> 0.0
                else -> costePropio(e, deseada, n, desvio, factor)
            }
        }
    }

    private fun costePropio(
        e: Encuadre,
        deseada: Double,
        n: Int,
        desvio: Double,
        factor: Double,
    ): Double {
        val minima = terreno.elevacionMinima(e.objetivo[n], e.coche[n], e.acimut[n] + desvio, e.distancia[n] * factor)
        val elevacion = min(max(minima, deseada), COTA_COSTE_GRADOS)
        // Convexo: un pico de elevación sube a la cámara también antes y después (límite de inclinación).
        val exceso = max(0.0, elevacion - ELEVACION_COMODA_GRADOS)
        return elevacion + COSTE_EXCESO * exceso * exceso +
            COSTE_GRADO_POR_DESVIO * abs(desvio) + COSTE_GRADO_POR_FACTOR * (factor - 1.0)
    }

    /** El estado de cada fotograma clave que da el coste total mínimo (Viterbi con el coste de cambiar de estado). */
    private fun caminoMinimo(costes: List<DoubleArray>): IntArray {
        val origen = Array(costes.size) { IntArray(estados) }
        var acumulado = costes[0]
        for (i in 1 until costes.size) {
            val previo = acumulado
            acumulado =
                DoubleArray(estados) { st ->
                    val propio = costes[i][st]
                    if (propio == Double.MAX_VALUE) {
                        Double.MAX_VALUE
                    } else {
                        val (coste, desde) = mejorPrevio(previo, st)
                        origen[i][st] = desde
                        coste + propio
                    }
                }
        }
        val camino = IntArray(costes.size)
        var actual = acumulado.indices.minByOrNull { acumulado[it] } ?: 0
        for (i in costes.indices.reversed()) {
            camino[i] = actual
            actual = origen[i][actual]
        }
        return camino
    }

    /** El mejor estado anterior para llegar a [st] y lo que cuesta llegar hasta él (con el cambio incluido). */
    private fun mejorPrevio(
        previo: DoubleArray,
        st: Int,
    ): Pair<Double, Int> =
        previo.indices
            .filter { previo[it] != Double.MAX_VALUE }
            .map { prev -> previo[prev] + costeDeCambiar(st, prev) to prev }
            .minByOrNull { it.first } ?: (Double.MAX_VALUE to 0)

    private fun costeDeCambiar(
        st: Int,
        prev: Int,
    ): Double {
        val deDesvio = abs(st / nf - prev / nf)
        val deFactor = abs(st % nf - prev % nf)
        return COSTE_CAMBIO_DESVIO * deDesvio + COSTE_CAMBIO_FACTOR * deFactor
    }

    private fun interpolar(
        clave: List<Int>,
        valores: DoubleArray,
    ): DoubleArray {
        val salida = DoubleArray(fotogramas)
        for (i in 0 until clave.size - 1) {
            val a = clave[i]
            val b = clave[i + 1]
            for (n in a..b) salida[n] = Filtros.mezcla(valores[i], valores[i + 1], (n - a).toDouble() / (b - a))
        }
        if (clave.size == 1) salida.fill(valores[0])
        return salida
    }

    private fun desvioMaximo(plano: TipoPlano): Double =
        when (plano) {
            TipoPlano.PERSECUCION -> DESVIO_MAX_PERSECUCION
            TipoPlano.GENERAL -> DESVIO_MAX_GENERAL
            else -> 0.0
        }

    private fun factorMaximo(plano: TipoPlano): Double =
        when (plano) {
            TipoPlano.PERSECUCION, TipoPlano.LATERAL -> ALEJAR_MAX_ABIERTO
            TipoPlano.GENERAL -> ALEJAR_MAX_GENERAL
            TipoPlano.ORBITA -> ALEJAR_MAX_ORBITA
            else -> 1.0
        }

    private companion object {
        /** El estado de desvío 0 y factor 1: el único de los planos que no se mueven. */
        val ESTADO_BASE = DESVIOS_GRADOS.indexOfFirst { it == 0.0 } * FACTORES_ALEJAR.size
    }
}
