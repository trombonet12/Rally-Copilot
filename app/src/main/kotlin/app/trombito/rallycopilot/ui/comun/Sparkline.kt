package app.trombito.rallycopilot.ui.comun

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val ANCHO_SPARKLINE = 56.dp
private val ALTO_SPARKLINE = 24.dp
private val GROSOR_SPARKLINE = 2.dp
private val RADIO_PUNTO = 2.6.dp
private val MARGEN_SPARKLINE = 3.dp
private const val OPACIDAD_AREA = 0.25f

/**
 * Línea mínima sin ejes de una serie corta de [valores] (el mínimo abajo y el máximo arriba), con un punto en el último
 * valor y, con [area], el relleno tenue bajo la línea. Necesita al menos dos valores; con menos no dibuja nada. Sin
 * [descripcion] es decorativa (el dato lo dice la fila que la lleva).
 */
@Suppress("LongParameterList") // API de componente: tamaño, color, área y descripción con valor por defecto
@Composable
fun Sparkline(
    valores: List<Double>,
    modifier: Modifier = Modifier,
    ancho: Dp = ANCHO_SPARKLINE,
    alto: Dp = ALTO_SPARKLINE,
    color: Color = MaterialTheme.colorScheme.primary,
    area: Boolean = false,
    descripcion: String? = null,
) {
    val semantica =
        if (descripcion != null) {
            Modifier.semantics { contentDescription = descripcion }
        } else {
            Modifier.clearAndSetSemantics {}
        }
    Canvas(modifier.size(ancho, alto).then(semantica)) {
        if (valores.size < 2) return@Canvas
        val margen = MARGEN_SPARKLINE.toPx()
        val minimo = valores.min()
        val rango = (valores.max() - minimo).takeIf { it > 0.0 } ?: 1.0
        val puntos =
            valores.mapIndexed { i, v ->
                val x = margen + i * (size.width - 2 * margen) / (valores.size - 1)
                val y = size.height - margen - ((v - minimo) / rango).toFloat() * (size.height - 2 * margen)
                Offset(x, y)
            }
        val linea =
            Path().apply {
                puntos.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
            }
        if (area) {
            val relleno =
                Path().apply {
                    addPath(linea)
                    lineTo(puntos.last().x, size.height)
                    lineTo(puntos.first().x, size.height)
                    close()
                }
            drawPath(relleno, color.copy(alpha = OPACIDAD_AREA))
        }
        drawPath(
            linea,
            color,
            style = Stroke(GROSOR_SPARKLINE.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawCircle(color, RADIO_PUNTO.toPx(), puntos.last())
    }
}
