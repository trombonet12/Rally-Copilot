package app.trombito.rallycopilot.motor.notas

import kotlin.math.abs
import kotlin.math.ceil

/**
 * Limpia el perfil de alturas del MDT antes de buscar rasantes: lo que no es la carretera se **interpola** entre las
 * muestras buenas de los lados, en vez de descartar rasantes alrededor (así una cresta o una compresión reales junto a
 * un puente o una horquilla siguen saliendo).
 *
 * - **Escalones:** una muestra con más de [MAX_DESNIVEL_MUESTRA_M] m de desnivel respecto a la anterior (más del 25 %
 *   de pendiente, imposible en una carretera) es un hueco, el borde de un desmonte o el tablero de un puente que el
 *   MDT05 lee en vez del suelo (la Ma-15 bajo un paso superior). Los escalones a menos de [HUECO_ESCALONES_M] entre
 *   sí forman un racimo, que se interpola entre las muestras de sus lados con un margen de [MARGEN_MIN_M]; si, quitada
 *   la pendiente de la carretera a ambos lados, queda un desnivel que pasaría del [RESIDUO_MAX_RAMPA] de la distancia
 *   (un escalón que se queda), el margen crece hasta repartirlo.
 * - **Estructuras cortas:** un puente, túnel o vía con `layer` de menos de [ESTRUCTURA_CORTA_M] m (el tablero sobre un
 *   torrente): su altura no es la del terreno, se interpola entre las dos orillas.
 *
 * Puro y determinista.
 */
internal object LimpiezaAlturas {
    const val MAX_DESNIVEL_MUESTRA_M = 1.25
    const val HUECO_ESCALONES_M = 40.0
    const val MARGEN_MIN_M = 10.0
    const val MARGEN_MAX_M = 60.0
    const val RESIDUO_MAX_RAMPA = 0.06
    private const val MUESTRAS_PENDIENTE = 3
    const val ESTRUCTURA_CORTA_M = 80.0

    /**
     * [alturasM] cada [AlturasRuta.PASO_M] m con los escalones y las estructuras cortas ([estructura] marca las
     * muestras que van por puente, túnel o `layer`) interpolados.
     */
    fun limpiar(
        alturasM: List<Double>,
        estructura: BooleanArray,
    ): List<Double> {
        val malas = BooleanArray(alturasM.size)
        if (alturasM.size >= MIN_MUESTRAS) {
            marcarEscalones(alturasM, malas)
            marcarEstructurasCortas(estructura, malas)
        }
        return if (malas.any { it }) interpolar(alturasM, malas) else alturasM
    }

    private fun muestras(metros: Double): Int = ceil(metros / AlturasRuta.PASO_M).toInt()

    private fun marcarEscalones(
        h: List<Double>,
        malas: BooleanArray,
    ) {
        val escalones = (1 until h.size).filter { abs(h[it] - h[it - 1]) > MAX_DESNIVEL_MUESTRA_M }
        val hueco = muestras(HUECO_ESCALONES_M)
        var i = 0
        while (i < escalones.size) {
            var j = i
            while (j + 1 < escalones.size && escalones[j + 1] - escalones[j] <= hueco) j++
            marcarRacimo(h, malas, escalones[i] - 1, escalones[j])
            i = j + 1
        }
    }

    /** Marca como malas las muestras entre dos orillas buenas que rodean al racimo `[desde, hasta]`. */
    private fun marcarRacimo(
        h: List<Double>,
        malas: BooleanArray,
        desde: Int,
        hasta: Int,
    ) {
        var margen = muestras(MARGEN_MIN_M)
        val maximo = muestras(MARGEN_MAX_M)
        while (true) {
            val izquierda = maxOf(0, desde - margen)
            val derecha = minOf(h.lastIndex, hasta + margen)
            val largoM = (derecha - izquierda) * AlturasRuta.PASO_M
            val residuo = abs(h[derecha] - h[izquierda] - pendienteDeLosLados(h, izquierda, derecha) * largoM)
            if (residuo / largoM <= RESIDUO_MAX_RAMPA || margen >= maximo) {
                for (k in izquierda + 1 until derecha) malas[k] = true
                if (izquierda == 0) malas[0] = true
                if (derecha == h.lastIndex) malas[h.lastIndex] = true
                return
            }
            margen++
        }
    }

    /** Pendiente (m/m) de la carretera junto a las orillas [izquierda] y [derecha]; 0 si no hay muestras. */
    private fun pendienteDeLosLados(
        h: List<Double>,
        izquierda: Int,
        derecha: Int,
    ): Double {
        if (izquierda < MUESTRAS_PENDIENTE || derecha + MUESTRAS_PENDIENTE > h.lastIndex) return 0.0
        val subida = (h[izquierda] - h[izquierda - MUESTRAS_PENDIENTE]) + (h[derecha + MUESTRAS_PENDIENTE] - h[derecha])
        return subida / (2 * MUESTRAS_PENDIENTE * AlturasRuta.PASO_M)
    }

    private fun marcarEstructurasCortas(
        estructura: BooleanArray,
        malas: BooleanArray,
    ) {
        val maxMuestras = muestras(ESTRUCTURA_CORTA_M)
        var k = 0
        while (k < estructura.size) {
            if (!estructura[k]) {
                k++
                continue
            }
            var fin = k
            while (fin + 1 < estructura.size && estructura[fin + 1]) fin++
            val esInterior = k > 0 && fin < estructura.lastIndex
            if (esInterior && fin - k + 1 <= maxMuestras) for (m in k..fin) malas[m] = true
            k = fin + 1
        }
    }

    /** Las muestras malas, interpoladas entre las buenas vecinas (en los extremos, la buena más cercana). */
    private fun interpolar(
        h: List<Double>,
        malas: BooleanArray,
    ): List<Double> {
        val buenas = h.indices.filter { !malas[it] }
        if (buenas.isEmpty()) return h
        return List(h.size) { k ->
            if (!malas[k]) {
                h[k]
            } else {
                val antes = buenas.lastOrNull { it < k }
                val despues = buenas.firstOrNull { it > k }
                when {
                    antes != null && despues != null -> {
                        h[antes] + (h[despues] - h[antes]) * (k - antes) / (despues - antes)
                    }

                    antes != null -> {
                        h[antes]
                    }

                    despues != null -> {
                        h[despues]
                    }

                    else -> {
                        h[k]
                    }
                }
            }
        }
    }

    private const val MIN_MUESTRAS = 3
}
