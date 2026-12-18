package app.trombito.rallycopilot.ui.comun

import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val PASO_TAMANO_DP = 0.5f

/**
 * El tamaño (dp) más grande entre [minimo] y [maximo], en pasos de 0,5 dp, para el que [cabe] da `true`; [minimo] si
 * ninguno cabe. Sirve para elegir una letra fija para el peor texto posible (no cambia con el texto que se pinte).
 */
internal fun mayorTamanoQueCabe(
    maximo: Dp,
    minimo: Dp,
    cabe: (Dp) -> Boolean,
): Dp {
    var tamano = maximo.value
    while (tamano > minimo.value) {
        if (cabe(tamano.dp)) return tamano.dp
        tamano -= PASO_TAMANO_DP
    }
    return minimo
}

/** Cabe en [lineas] líneas y ninguna empieza a media palabra: el salto de línea solo vale tras un espacio. */
internal fun cabeSinPartir(
    medidor: TextMeasurer,
    texto: String,
    estilo: TextStyle,
    anchoPx: Int,
    lineas: Int,
): Boolean {
    if (anchoPx <= 0) return false
    val d = medidor.measure(texto, estilo, constraints = Constraints(maxWidth = anchoPx), maxLines = lineas + 1)
    return d.lineCount <= lineas && (1 until d.lineCount).all { texto[d.getLineStart(it) - 1] == ' ' }
}
