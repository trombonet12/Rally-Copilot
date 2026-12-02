package app.trombito.rallycopilot.motor.rejilla

import app.trombito.rallycopilot.motor.tramos.Pasada

/** La curva distancia-tiempo de un rival ([autor], 16 hex) en una celda: la mejor pasada que se conoce de él. */
data class CurvaRival(
    val autor: String,
    val pasada: Pasada,
)

/**
 * Dónde estaría yo ahora si acabara la celda a este ritmo: [puesto] entre [participantes] (yo incluido), y lo que
 * pierdo ([diferenciaLiderMs] positivo) o saco (negativo) al mejor rival en este punto, que es [liderAutor].
 */
data class PuestoParcial(
    val puesto: Int,
    val participantes: Int,
    val liderAutor: String,
    val diferenciaLiderMs: Long,
)

/**
 * Puesto provisional en una celda en curso: a [distanciaM] de la salida llevo [parcialMs]; cada rival con curva que
 * cubra esa distancia pasó por ahí en `tiempoEn(distanciaM)`. Delante van los que lo hicieron más rápido (empate: no
 * cuenta delante). El «líder» es el rival más rápido en ese punto, aunque al final de la celda no sea el mejor. Sin
 * rivales con tiempo en ese punto, o a menos de [MIN_DISTANCIA_M] de la salida (donde todos van a cero), no hay puesto.
 */
object PuestoProvisionalCelda {
    /** Antes de esta distancia (m) los tiempos aún no distinguen a nadie. */
    const val MIN_DISTANCIA_M = 100.0

    fun calcular(
        distanciaM: Double,
        parcialMs: Long,
        rivales: List<CurvaRival>,
    ): PuestoParcial? {
        if (!distanciaM.isFinite() || distanciaM < MIN_DISTANCIA_M) return null
        val tiempos =
            rivales
                .distinctBy { it.autor }
                .mapNotNull { r -> tiempoEn(r, distanciaM)?.let { r.autor to it } }
                .sortedWith(compareBy({ it.second }, { it.first }))
        val delante = tiempos.count { it.second < parcialMs }
        return tiempos.firstOrNull()?.let {
            PuestoParcial(
                delante + 1,
                tiempos.size + 1,
                it.first,
                parcialMs - it.second,
            )
        }
    }

    /** Tiempo (ms) del rival en [distanciaM], acotado a lo que cubre su curva (las marcas redondean al metro). */
    private fun tiempoEn(
        rival: CurvaRival,
        distanciaM: Double,
    ): Long? {
        val marcas = rival.pasada.tiempos
        val primera = marcas.firstOrNull()
        val ultima = marcas.lastOrNull()
        if (primera == null || ultima == null) return null
        return rival.pasada.tiempoEn(distanciaM.coerceIn(primera.distanciaM, ultima.distanciaM))?.let { Math.round(it) }
    }
}
