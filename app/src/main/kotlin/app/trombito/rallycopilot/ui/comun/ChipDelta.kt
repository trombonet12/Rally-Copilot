package app.trombito.rallycopilot.ui.comun

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.LocalColoresRally

private val LADO_TRIANGULO = 9.dp

/**
 * Delta en un chip pequeño: triángulo del [sentido] y [texto] sin signo («18 %», «9,8 s»). El color dice si es bueno:
 * [favorable] verde (`deltaMejor`), falso rojo (`deltaPeor`) y null neutro; el sentido y el color son independientes
 * (bajar un tiempo es favorable). Es un solo nodo accesible: se lee la [descripcion] o, sin ella, el sentido y el texto
 * («Sube 18 %», «Baja 9,8 s»).
 */
@Composable
fun ChipDelta(
    texto: String,
    sentido: SentidoDelta,
    favorable: Boolean?,
    modifier: Modifier = Modifier,
    descripcion: String? = null,
) {
    val colores = LocalColoresRally.current
    val lectura =
        descripcion
            ?: when (sentido) {
                SentidoDelta.SUBE -> stringResource(R.string.chip_delta_sube, texto)
                SentidoDelta.BAJA -> stringResource(R.string.chip_delta_baja, texto)
                SentidoDelta.IGUAL -> texto
            }
    val color =
        when (favorable) {
            true -> colores.deltaMejor
            false -> colores.deltaPeor
            null -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier.clearAndSetSemantics { contentDescription = lectura },
    ) {
        Row(
            Modifier.padding(horizontal = Espacio.s, vertical = Espacio.xs),
            horizontalArrangement = Arrangement.spacedBy(Espacio.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (sentido != SentidoDelta.IGUAL) Triangulo(sentido, color)
            Text(
                text = texto,
                style = EtiquetaIcono.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = color,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun Triangulo(
    sentido: SentidoDelta,
    color: Color,
) {
    Canvas(Modifier.size(LADO_TRIANGULO).semantics {}) {
        val lado = size.width
        val trazado =
            Path().apply {
                if (sentido == SentidoDelta.SUBE) {
                    moveTo(lado / 2, 0f)
                    lineTo(lado, lado)
                    lineTo(0f, lado)
                } else {
                    moveTo(0f, 0f)
                    lineTo(lado, 0f)
                    lineTo(lado / 2, lado)
                }
                close()
            }
        drawPath(trazado, color)
    }
}
