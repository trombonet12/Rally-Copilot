package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso

/**
 * Velocidad de cada fantasma derivada de su pasada: metros recorridos entre dos muestras dividido por el tiempo entre
 * ellas, suavizada. La primera muestra de un fantasma no da velocidad; un retroceso o un hueco largo (otro tramo, otra
 * pasada) reinicia. Dos llamadas con menos de [MIN_ENTRE_MUESTRAS_MS] entre sí devuelven la última velocidad (un
 * cambio de bocadillo no es una muestra nueva).
 */
internal class EstimadorVelocidadFantasma {
    private class Muestra(
        val distanciaM: Double,
        val tiempoMs: Long,
        val kmh: Double?,
    )

    private val muestras = mutableMapOf<String, Muestra>()

    /** Anota que el fantasma [clave] va por [distanciaM] en el instante [ahoraMs] y devuelve su velocidad en km/h. */
    fun registrar(
        clave: String,
        distanciaM: Double,
        ahoraMs: Long,
    ): Double? {
        val previa = muestras[clave]
        val nueva =
            when {
                previa == null -> {
                    Muestra(distanciaM, ahoraMs, null)
                }

                ahoraMs - previa.tiempoMs < MIN_ENTRE_MUESTRAS_MS -> {
                    null
                }

                ahoraMs - previa.tiempoMs > MAX_ENTRE_MUESTRAS_MS || distanciaM < previa.distanciaM -> {
                    Muestra(distanciaM, ahoraMs, null)
                }

                else -> {
                    Muestra(distanciaM, ahoraMs, suavizada(previa, distanciaM, ahoraMs))
                }
            }
        if (nueva != null) muestras[clave] = nueva
        return (nueva ?: previa)?.kmh
    }

    private fun suavizada(
        previa: Muestra,
        distanciaM: Double,
        ahoraMs: Long,
    ): Double {
        val segundos = (ahoraMs - previa.tiempoMs) / MS_POR_S
        val instantanea = (distanciaM - previa.distanciaM) / segundos * KMH_POR_MS
        return previa.kmh?.let { it + FACTOR_SUAVIZADO * (instantanea - it) } ?: instantanea
    }

    /** Se queda solo con los fantasmas de [vivas] (los que ya no están se olvidan). */
    fun conservar(vivas: Set<String>) {
        muestras.keys.retainAll(vivas)
    }

    fun reiniciar() = muestras.clear()

    companion object {
        const val MIN_ENTRE_MUESTRAS_MS = 400L
        const val MAX_ENTRE_MUESTRAS_MS = 5_000L
        const val FACTOR_SUAVIZADO = 0.5
        private const val MS_POR_S = 1_000.0
        private const val KMH_POR_MS = 3.6
    }
}

/**
 * La velocidad vigente de cada fantasma, por [claveFantasma]. Solo se toma una muestra nueva cuando cambia la lista de
 * fantasmas (avanzó su pasada): si cambia únicamente el jugador, o lo que dice un bocadillo, se devuelve la misma
 * velocidad. Otra muestra sin avance haría caer la velocidad a la mitad y volver a subir en la siguiente (parpadeo
 * en el rótulo). El [reloj] es el de milisegundos monótonos.
 */
internal class VelocidadesFantasmas(
    private val reloj: () -> Long,
) {
    private val estimador = EstimadorVelocidadFantasma()
    private var ultimos: List<FantasmaEnCurso>? = null
    private var vigentes: Map<String, Double?> = emptyMap()

    fun de(fantasmas: List<FantasmaEnCurso>): Map<String, Double?> {
        if (fantasmas != ultimos) {
            ultimos = fantasmas
            estimador.conservar(fantasmas.map(::claveFantasma).toSet())
            val ahora = reloj()
            vigentes =
                fantasmas.associate { fantasma ->
                    val clave = claveFantasma(fantasma)
                    clave to estimador.registrar(clave, fantasma.posicion.distanciaM, ahora)
                }
        }
        return vigentes
    }
}
