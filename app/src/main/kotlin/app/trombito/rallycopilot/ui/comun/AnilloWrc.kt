package app.trombito.rallycopilot.ui.comun

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val TAMANO_ANILLO = 92.dp
private val GROSOR_ANILLO = 10.dp
private const val ARRANQUE_GRADOS = -90f
private const val VUELTA_GRADOS = 360f

/**
 * Anillo de progreso 0..1 del sistema WRC: pista tenue y arco ámbar con extremo redondo que arranca arriba. El
 * [contenido] (la cifra o el porcentaje) va centrado dentro. Con [descripcion] se anuncia como barra de progreso; sin
 * ella es decorativo y lo describe quien lo usa.
 */
@Suppress("LongParameterList") // API de componente: tamaño, grosor, descripción y contenido con valor por defecto
@Composable
fun AnilloWrc(
    progreso: Float,
    modifier: Modifier = Modifier,
    tamano: Dp = TAMANO_ANILLO,
    grosor: Dp = GROSOR_ANILLO,
    descripcion: String? = null,
    contenido: @Composable BoxScope.() -> Unit = {},
) {
    val valor = progreso.coerceIn(0f, 1f)
    val pista = MaterialTheme.colorScheme.surfaceContainerHighest
    val relleno = MaterialTheme.colorScheme.primary
    val semantica =
        if (descripcion != null) {
            Modifier.semantics {
                contentDescription = descripcion
                progressBarRangeInfo = ProgressBarRangeInfo(valor, 0f..1f)
            }
        } else {
            Modifier
        }
    Box(modifier.size(tamano).then(semantica), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val trazo = grosor.toPx()
            val lado = size.minDimension - trazo
            val origen = Offset(trazo / 2, trazo / 2)
            val caja = Size(lado, lado)
            drawArc(pista, 0f, VUELTA_GRADOS, false, origen, caja, style = Stroke(trazo))
            if (valor > 0f) {
                drawArc(
                    color = relleno,
                    startAngle = ARRANQUE_GRADOS,
                    sweepAngle = VUELTA_GRADOS * valor,
                    useCenter = false,
                    topLeft = origen,
                    size = caja,
                    style = Stroke(trazo, cap = StrokeCap.Round),
                )
            }
        }
        contenido()
    }
}
