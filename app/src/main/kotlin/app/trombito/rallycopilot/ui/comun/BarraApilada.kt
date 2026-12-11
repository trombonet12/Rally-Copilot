package app.trombito.rallycopilot.ui.comun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.Radios

private val ALTO_APILADA = 12.dp
private val LADO_LEYENDA = 8.dp
private val HUECO_PARTES = 1.dp
private const val PESO_MINIMO = 0.0001f

/** Una parte de una [BarraApilada]: su [fraccion] del total (el peso relativo), el [color] y su [etiqueta] corta. */
data class ParteBarra(
    val fraccion: Float,
    val color: Color,
    val etiqueta: String = "",
)

/**
 * Barra apilada al 100 %: las [partes] de un todo (dentro y sobre el límite, los cinco tipos de vía) una tras otra,
 * con un hilo entre ellas y los extremos redondos. Las partes a cero no se pintan. Con [conLeyenda] pone debajo cada
 * [ParteBarra.etiqueta] con su cuadro de color. Es decorativa: quien la usa describe el conjunto.
 */
@Composable
fun BarraApilada(
    partes: List<ParteBarra>,
    modifier: Modifier = Modifier,
    alto: Dp = ALTO_APILADA,
    conLeyenda: Boolean = false,
) {
    val visibles = partes.filter { it.fraccion > 0f }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Espacio.xs)) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(alto)
                .clip(Radios.formaPildora)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            horizontalArrangement = Arrangement.spacedBy(HUECO_PARTES),
        ) {
            visibles.forEach { parte ->
                Box(
                    Modifier
                        .weight(parte.fraccion.coerceAtLeast(PESO_MINIMO))
                        .height(alto)
                        .background(parte.color),
                )
            }
        }
        if (conLeyenda) LeyendaPartes(visibles)
    }
}

/** La leyenda de una [BarraApilada]: un cuadro de color y la etiqueta de cada parte, en filas que se parten. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LeyendaPartes(
    partes: List<ParteBarra>,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(Espacio.m),
        verticalArrangement = Arrangement.spacedBy(Espacio.xs),
    ) {
        partes.filter { it.etiqueta.isNotEmpty() }.forEach { parte ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(Espacio.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(LADO_LEYENDA).background(parte.color, RoundedCornerShape(2.dp)))
                Text(
                    text = parte.etiqueta,
                    style = EtiquetaIcono,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
