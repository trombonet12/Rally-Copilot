package app.trombito.rallycopilot.motor.tramos

import kotlin.math.abs
import kotlin.math.floor

/**
 * Pasada sintética «media» de un tramo: en cada distancia de una rejilla, el tiempo es la media del que tardaron todas
 * las pasadas. Devuelve una [Pasada] normal, así que `Fantasma(tramo, media)` y su delta funcionan igual que con el
 * récord.
 */
object PasadaMedia {
    /** Paso de la rejilla (m): el mismo que el de las marcas de una pasada grabada. */
    const val PASO_M = 50.0

    private const val EPSILON_M = 1e-6

    /**
     * Media de las [pasadas] de [tramo] (las de otro `tramoId` se ignoran). Solo cuentan las pasadas que cubren de la
     * salida a la meta (`tiempoEn(0)` y `tiempoEn(metaM)` existen): una pasada parcial sesgaría la media a la baja
     * en la parte que no cubre. La rejilla es una distancia cada [pasoM] m, los cortes de sectores y microsectores del
     * tramo (para que la media pase exacta por ellos) y la meta; el tiempo de cada punto es la media de
     * `tiempoEn(d)` de las pasadas, redondeada a ms. La media de funciones crecientes es creciente, y el redondeo
     * conserva el orden: la curva es monótona por construcción.
     *
     * Con una sola pasada válida devuelve esa misma pasada (sin remuestrear); null si ninguna es válida.
     */
    fun de(
        tramo: Tramo,
        pasadas: List<Pasada>,
        pasoM: Double = PASO_M,
    ): Pasada? {
        require(pasoM > 0.0 && pasoM.isFinite()) { "Paso inválido: $pasoM" }
        val meta = tramo.metaM
        val validas =
            pasadas.filter {
                it.tramoId == tramo.id && it.tiempoEn(0.0) != null && it.tiempoEn(meta) != null
            }
        return when (validas.size) {
            0 -> null
            1 -> validas.first()
            else -> promediar(tramo, validas, pasoM)
        }
    }

    private fun promediar(
        tramo: Tramo,
        validas: List<Pasada>,
        pasoM: Double,
    ): Pasada {
        val marcas =
            rejilla(tramo, pasoM).map { d ->
                val suma = validas.sumOf { requireNotNull(it.tiempoEn(d)) }
                MarcaTiempo(d, Math.round(suma / validas.size))
            }
        return Pasada(tramo.id, marcas, marcas.last().tMs)
    }

    /** Distancias crecientes sin duplicados: múltiplos de [pasoM] bajo la meta, cortes del tramo y la meta. */
    private fun rejilla(
        tramo: Tramo,
        pasoM: Double,
    ): List<Double> {
        val meta = tramo.metaM
        val regulares = (0..floor(meta / pasoM).toInt()).map { it * pasoM }
        val candidatas = (regulares + tramo.sectores + tramo.microsectores + meta).filter { it in 0.0..meta }.sorted()
        val rejilla = ArrayList<Double>(candidatas.size)
        for (d in candidatas) {
            if (rejilla.isEmpty() || abs(d - rejilla.last()) > EPSILON_M) rejilla.add(d)
        }
        // Una distancia casi igual a la meta no debe desplazarla: la última marca es exactamente la meta.
        rejilla[rejilla.lastIndex] = meta
        return rejilla
    }
}
