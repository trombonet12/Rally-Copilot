package app.trombito.rallycopilot.data.repeticion.audio

import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Deja la música de la repetición con la duración exacta del vídeo: la recorta si sobra o la repite en bucle si falta,
 * con un fundido de entrada cortísimo (sin chasquido) y un fundido final lineal hasta el silencio. Trabaja sobre PCM
 * de 16 bits entrelazado (muestra de cada canal seguida), sin Android: se prueba en JVM.
 */
internal object AjustePcm {
    /** Fundido final por defecto (s): la música «baja» en los últimos segundos del vídeo. */
    const val FUNDIDO_FINAL_S = 2.0

    /** Fundido de entrada (s): solo evita el chasquido del primer instante. */
    const val FUNDIDO_ENTRADA_S = 0.03

    /**
     * Devuelve exactamente `round(duracionS × frecuenciaHz)` fotogramas de audio (cada uno con [canales] muestras)
     * hechos con [pcm] (recortado o repetido). Un [pcm] vacío da silencio. El fundido final dura [fundidoS] (acotado a
     * la duración) y termina en silencio.
     */
    fun ajustar(
        pcm: ShortArray,
        canales: Int,
        frecuenciaHz: Int,
        duracionS: Double,
        fundidoS: Double = FUNDIDO_FINAL_S,
    ): ShortArray {
        require(canales > 0) { "Canales: $canales" }
        require(frecuenciaHz > 0) { "Frecuencia: $frecuenciaHz" }
        require(duracionS > 0.0) { "Duración: $duracionS" }
        val total = (duracionS * frecuenciaHz).roundToInt()
        val salida = ShortArray(total * canales)
        val disponibles = pcm.size / canales
        if (disponibles == 0) return salida
        val fundidoFinal = (min(fundidoS, duracionS) * frecuenciaHz).roundToInt()
        val fundidoEntrada = (min(FUNDIDO_ENTRADA_S, duracionS) * frecuenciaHz).roundToInt()
        for (f in 0 until total) {
            val ganancia = ganancia(f, total, fundidoEntrada, fundidoFinal)
            val origen = (f % disponibles) * canales
            for (c in 0 until canales) {
                salida[f * canales + c] = (pcm[origen + c] * ganancia).roundToInt().toShort()
            }
        }
        return salida
    }

    private fun ganancia(
        fotograma: Int,
        total: Int,
        fundidoEntrada: Int,
        fundidoFinal: Int,
    ): Float {
        val entrada = if (fotograma < fundidoEntrada) fotograma.toFloat() / fundidoEntrada else 1f
        val restantes = total - 1 - fotograma
        val final = if (restantes < fundidoFinal) restantes.toFloat() / fundidoFinal else 1f
        return min(entrada, final)
    }
}
