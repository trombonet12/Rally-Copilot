package app.trombito.rallycopilot.motor.ruta

import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.PuntoGeo

/** Elige los puntos de paso por los que forzar la ruta al camino habitual de [RutaHabitual]. */
internal object PuntosDePaso {
    private const val PUNTOS_POR_DESVIO = 3
    private const val PASO_EQUIESPACIADO = 4

    /**
     * De 3 a 6 puntos de [muestras] (sin los extremos): los tramos donde se aparta más de [rapida] (a más de
     * [RutaHabitual.TOLERANCIA_M]; hasta [PUNTOS_POR_DESVIO] por desvío, los desvíos más largos primero) o, si no se
     * da o no bastan, equiespaciados. Salen en el orden del camino.
     */
    fun de(
        muestras: List<PuntoGeo>,
        rapida: List<PuntoGeo>?,
        plano: ProyeccionPlana,
    ): List<PuntoGeo> {
        val ultimo = muestras.lastIndex
        if (ultimo < 2) return emptyList()
        val elegidos = sortedSetOf<Int>()
        if (rapida.isNullOrEmpty()) {
            elegidos += equiespaciados(ultimo, PASO_EQUIESPACIADO)
        } else {
            desvios(muestras, rapida, plano).sortedByDescending { it.size }.forEach { desvio ->
                val cupo = RutaHabitual.MAX_PASO - elegidos.size
                if (cupo > 0) elegidos += repartidos(desvio, minOf(PUNTOS_POR_DESVIO, desvio.size, cupo))
            }
            // Pocos desvíos (o ninguno): se completa hasta el mínimo con puntos equiespaciados y, si hace falta, con
            // cualquier muestra libre.
            val relleno = equiespaciados(ultimo, RutaHabitual.MIN_PASO) + equiespaciados(ultimo, RutaHabitual.MAX_PASO)
            (relleno + (1 until ultimo)).forEach {
                if (elegidos.size < RutaHabitual.MIN_PASO) elegidos += it
            }
        }
        return elegidos.filter { it in 1 until ultimo }.map { muestras[it] }
    }

    /** [n] índices equiespaciados entre 0 y [ultimo], sin los extremos. */
    private fun equiespaciados(
        ultimo: Int,
        n: Int,
    ): List<Int> = (1..n).map { ultimo * it / (n + 1) }

    /** Los grupos de índices consecutivos (sin los extremos) a más de [RutaHabitual.TOLERANCIA_M] de [rapida]. */
    private fun desvios(
        muestras: List<PuntoGeo>,
        rapida: List<PuntoGeo>,
        plano: ProyeccionPlana,
    ): List<List<Int>> {
        val desvios = ArrayList<List<Int>>()
        var actual = ArrayList<Int>()
        for (i in 1 until muestras.lastIndex) {
            if (plano.distanciaAPolilinea(muestras[i], rapida) > RutaHabitual.TOLERANCIA_M) {
                actual += i
            } else if (actual.isNotEmpty()) {
                desvios += actual
                actual = ArrayList()
            }
        }
        if (actual.isNotEmpty()) desvios += actual
        return desvios
    }

    /** [n] elementos de [indices] repartidos a partes iguales (ni el primero ni el último si caben). */
    private fun repartidos(
        indices: List<Int>,
        n: Int,
    ): List<Int> = (1..n).map { j -> indices[(indices.size * j / (n + 1)).coerceIn(0, indices.lastIndex)] }
}
