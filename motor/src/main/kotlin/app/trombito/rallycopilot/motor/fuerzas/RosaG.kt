package app.trombito.rallycopilot.motor.fuerzas

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Rosa de fuerzas G de un viaje: cuántos segundos se estuvo en cada una de 32 celdas (8 direcciones × 4 intensidades).
 *
 * Las direcciones siguen la fuerza G sentida, igual que el medidor (el eje lateral es el de `MuestraG`: positivo hacia
 * la derecha, así que una curva a la izquierda cae en «derecha»), en el sentido de las agujas del reloj empezando por
 * la frenada: [FRENADA], [FRENADA_DERECHA], [DERECHA], [ACELERACION_DERECHA], [ACELERACION], [ACELERACION_IZQUIERDA],
 * [IZQUIERDA], [FRENADA_IZQUIERDA]. Las intensidades (módulo de la fuerza total) son 0,1–0,2 / 0,2–0,3 / 0,3–0,45 /
 * > 0,45 g (niveles 0 a 3); por debajo de 0,1 g no se cuenta (es conducción tranquila).
 *
 * La celda `dir * 4 + nivel` está en [segundos]. Dos rosas con las mismas celdas son iguales.
 */
class RosaG(
    val segundos: List<Double>,
) {
    init {
        require(segundos.size == CELDAS) { "La rosa necesita $CELDAS celdas, no ${segundos.size}" }
    }

    /** Segundos de la celda de la dirección [dir] (0..7) y el nivel de intensidad [nivel] (0..3). */
    fun celda(
        dir: Int,
        nivel: Int,
    ): Double {
        require(dir in 0 until DIRECCIONES && nivel in 0 until NIVELES) { "Celda fuera de rango: $dir, $nivel" }
        return segundos[dir * NIVELES + nivel]
    }

    /** Segundos totales de la dirección [dir], sumados todos los niveles. */
    fun segundosDireccion(dir: Int): Double = (0 until NIVELES).sumOf { celda(dir, it) }

    /** Segundos totales de la rosa. */
    fun total(): Double = segundos.sum()

    /**
     * La dirección (0..7) donde más tiempo se estuvo, sumados todos los niveles; con empate, la primera. Null si la
     * rosa está vacía.
     */
    fun dominante(): Int? {
        var mejor: Int? = null
        var mejorSegundos = 0.0
        for (dir in 0 until DIRECCIONES) {
            val s = segundosDireccion(dir)
            if (s > mejorSegundos) {
                mejor = dir
                mejorSegundos = s
            }
        }
        return mejor
    }

    /** Suma celda a celda con [otra]. */
    operator fun plus(otra: RosaG): RosaG = RosaG(List(CELDAS) { segundos[it] + otra.segundos[it] })

    /**
     * Texto compacto para guardar: 32 enteros separados por comas, los segundos de cada celda en décimas de segundo
     * (redondeados). Lo inverso es [decodificar].
     */
    fun codificar(): String =
        segundos.joinToString(",") { (it * DECIMAS_POR_S).roundToInt().coerceAtLeast(0).toString() }

    override fun equals(other: Any?): Boolean = this === other || (other is RosaG && segundos == other.segundos)

    override fun hashCode(): Int = segundos.hashCode()

    override fun toString(): String = "RosaG(${codificar()})"

    companion object {
        const val DIRECCIONES = 8
        const val NIVELES = 4
        const val CELDAS = DIRECCIONES * NIVELES

        const val FRENADA = 0
        const val FRENADA_DERECHA = 1
        const val DERECHA = 2
        const val ACELERACION_DERECHA = 3
        const val ACELERACION = 4
        const val ACELERACION_IZQUIERDA = 5
        const val IZQUIERDA = 6
        const val FRENADA_IZQUIERDA = 7

        /** Por debajo de esta fuerza total (g) no se cuenta; es el límite inferior del nivel 0. */
        const val G_MIN = 0.10

        /** Límites (g) entre un nivel y el siguiente. */
        val LIMITES_NIVEL: List<Double> = listOf(0.20, 0.30, 0.45)

        private const val DECIMAS_POR_S = 10.0
        private const val GRADOS_SECTOR = 45.0

        /** Rosa sin tiempo en ninguna celda. */
        val VACIA: RosaG = RosaG(List(CELDAS) { 0.0 })

        /** Índice de celda (`dir * 4 + nivel`) de una fuerza, o null si es menor de [G_MIN] o no es finita. */
        fun indiceCelda(
            longitudinalG: Double,
            lateralG: Double,
        ): Int? {
            val modulo = hypot(longitudinalG, lateralG)
            if (!modulo.isFinite() || modulo < G_MIN) return null
            val nivel = LIMITES_NIVEL.count { modulo >= it }
            // Ángulo desde la frenada (0°) hacia la derecha (90°): x = frenada, y = lateral derecha.
            val grados = Math.toDegrees(atan2(lateralG, -longitudinalG))
            val dir = Math.floorMod((grados / GRADOS_SECTOR).roundToInt(), DIRECCIONES)
            return dir * NIVELES + nivel
        }

        /** Lo inverso de [codificar]; null si el texto no tiene 32 enteros no negativos. */
        fun decodificar(texto: String): RosaG? {
            val trozos = texto.trim().split(',')
            val valores = trozos.mapNotNull { it.trim().toIntOrNull()?.takeIf { v -> v >= 0 } }
            val completa = trozos.size == CELDAS && valores.size == CELDAS
            return if (completa) RosaG(valores.map { it / DECIMAS_POR_S }) else null
        }
    }
}

/** Suma el tiempo de cada muestra de fuerza en su celda de la [RosaG]. No es concurrente. */
class AcumuladorRosa {
    private val celdas = DoubleArray(RosaG.CELDAS)

    /** Cuenta [segundos] en la celda de la fuerza ([longitudinalG], [lateralG]); nada si < 0,1 g o [segundos] ≤ 0. */
    fun sumar(
        longitudinalG: Float,
        lateralG: Float,
        segundos: Double,
    ) {
        if (segundos <= 0.0 || !segundos.isFinite()) return
        val celda = RosaG.indiceCelda(longitudinalG.toDouble(), lateralG.toDouble()) ?: return
        celdas[celda] += segundos
    }

    /** Igual que el anterior con una [MuestraG]. */
    fun sumar(
        muestra: MuestraG,
        segundos: Double,
    ) = sumar(muestra.longitudinalG, muestra.lateralG, segundos)

    /** La rosa acumulada hasta ahora. */
    fun rosa(): RosaG = RosaG(celdas.toList())
}
