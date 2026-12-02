package app.trombito.rallycopilot.motor.comunidad.vivo

import kotlin.math.roundToLong

/** Puestos (1 = primero) por progreso mostrado sobre la ruta, o null si ningún coche trae progreso. */
internal fun puestosPorProgreso(coches: List<CocheMostrado>): Map<String, Int>? =
    coches
        .filter { it.progresoM != null }
        .takeIf { it.isNotEmpty() }
        ?.sortedWith(compareByDescending<CocheMostrado> { it.progresoM }.thenBy { it.autor })
        ?.mapIndexed { i, c -> c.autor to i + 1 }
        ?.toMap()

/** Puestos por el [ordenManual] (los desconocidos, por autor al final), o null si no hay orden manual. */
internal fun puestosManuales(
    coches: List<CocheMostrado>,
    ordenManual: List<String>,
): Map<String, Int>? {
    val presentes = coches.map { it.autor }
    val resto = presentes.filter { it !in ordenManual }.sorted()
    val conocidos = ordenManual.filter { it in presentes }
    return (conocidos + resto)
        .takeIf { ordenManual.isNotEmpty() }
        ?.mapIndexed { i, a -> a to i + 1 }
        ?.toMap()
}

/**
 * Tiempo que un coche tarda en llegar a donde está otro. [ultimaPosicion] da el último dato de un autor y
 * [velocidadMediaMs] su velocidad media reciente (m/s).
 */
internal class TiempoEntreCoches(
    private val ultimaPosicion: (String) -> PosicionCompartida?,
    private val velocidadMediaMs: (String) -> Double,
) {
    /** Tiempo que [detras] tarda en llegar a donde está [delante]; null si no se puede saber. */
    fun hasta(
        detras: CocheMostrado,
        delante: CocheMostrado,
        respaldoVelocidadLider: Boolean,
    ): Long? {
        val progresoDetras = detras.progresoM
        val progresoDelante = delante.progresoM
        val medibles = !detras.congelada && !delante.congelada
        if (!medibles || progresoDetras == null || progresoDelante == null) return null
        val distancia = (progresoDelante - progresoDetras).coerceAtLeast(0.0)
        return porPasos(detras.autor, delante.autor)
            ?: porVelocidad(detras.autor, delante.autor, distancia, respaldoVelocidadLider)
    }

    /** Diferencia de horas de entrada en la misma celda (hora del emisor), si ambos la tienen y sale ≥ 0. */
    private fun porPasos(
        detras: String,
        delante: String,
    ): Long? {
        val a = ultimaPosicion(detras)
        val d = ultimaPosicion(delante)
        val entradaA = a?.horaDeEntrada()
        val entradaD = d?.horaDeEntrada()
        val diferencia = if (entradaA != null && entradaD != null) entradaA - entradaD else null
        // entradaA solo existe si a trae celda, así que comparar con la de d basta para exigir la misma
        return diferencia?.takeIf { it >= 0 && a?.celdaActual?.celda == d?.celdaActual?.celda }
    }

    private fun porVelocidad(
        detras: String,
        delante: String,
        distancia: Double,
        respaldoVelocidadLider: Boolean,
    ): Long? {
        val propia = velocidadMediaMs(detras)
        val velocidad =
            when {
                propia >= VELOCIDAD_MIN_MS -> propia
                respaldoVelocidadLider -> velocidadMediaMs(delante).takeIf { it >= VELOCIDAD_MIN_MS }
                else -> null
            }
        return velocidad?.let { (distancia / it * EstadoCoches.MS_POR_S).roundToLong() }
    }

    private fun PosicionCompartida.horaDeEntrada(): Long? = celdaActual?.let { tMs - it.tiempoParcialMs }

    private companion object {
        const val VELOCIDAD_MIN_MS = EstadoCoches.VELOCIDAD_MIN_MS
    }
}
