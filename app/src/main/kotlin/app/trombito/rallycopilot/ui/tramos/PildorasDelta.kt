package app.trombito.rallycopilot.ui.tramos

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.maniobras.ParalelogramoShape
import app.trombito.rallycopilot.ui.navegacion.guiado.ColoresGuiado
import app.trombito.rallycopilot.ui.theme.LocalTemaOscuro

internal const val OPACIDAD_BORDE = 0.7f
internal const val OPACIDAD_ETIQUETA = 0.85f

/** Gris azulado de la media (el del fantasma de la media en el mapa); en el tema claro, más oscuro para leerse. */
private val COLOR_MEDIA_OSCURO = Color(0xFF8FA6C4)
private val COLOR_MEDIA_CLARO = Color(0xFF3E5A7D)

/**
 * El delta contra la pasada media, pequeño: «Ø» en el gris azulado de la media y el valor con su flecha en verde o rojo
 * (▼ más rápido que la media, ▲ más lento).
 */
@Composable
internal fun PildoraDeltaMedia(
    deltaMs: Long,
    tamano: TextUnit,
    sesgo: Dp,
) {
    val color = colorDeltaTema(deltaMs)
    val colorMedia = if (LocalTemaOscuro.current) COLOR_MEDIA_OSCURO else COLOR_MEDIA_CLARO
    val forma = ParalelogramoShape(sesgo)
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .border(1.dp, colorMedia.copy(OPACIDAD_BORDE), forma)
                .padding(horizontal = 8.dp, vertical = 1.dp)
                .testTag(ETIQUETA_CRONO_DELTA_MEDIA),
    ) {
        Text(
            text = stringResource(R.string.crono_media_simbolo),
            style = estiloCifras(tamano),
            color = colorMedia,
            maxLines = 1,
            softWrap = false,
        )
        Text(
            text = "${flechaDelta(deltaMs)} ${formatearDelta(deltaMs)}".trim(),
            style = estiloCifras(tamano),
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * El delta como texto con signo y flecha (▼ a favor, ▲ en contra), en verde o rojo sin relleno; solo un borde fino del
 * mismo color. Sin delta, un guion neutro.
 */
@Composable
internal fun PildoraDelta(
    deltaMs: Long?,
    tamano: TextUnit,
    anchoMinimo: Dp,
    sesgo: Dp,
    etiqueta: String = ETIQUETA_CRONO_DELTA,
) {
    val color = if (deltaMs == null) ColoresGuiado.Texto.copy(alpha = OPACIDAD_ETIQUETA) else colorDeltaTema(deltaMs)
    val forma = ParalelogramoShape(sesgo)
    val texto =
        if (deltaMs == null) {
            stringResource(R.string.crono_sin_delta)
        } else {
            "${flechaDelta(deltaMs)} ${formatearDelta(deltaMs)}".trim()
        }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .defaultMinSize(minWidth = anchoMinimo)
                .border(1.dp, color.copy(OPACIDAD_BORDE), forma)
                .padding(horizontal = 12.dp, vertical = 2.dp)
                .testTag(etiqueta),
    ) {
        Text(
            text = texto,
            style = estiloCifras(tamano),
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}
