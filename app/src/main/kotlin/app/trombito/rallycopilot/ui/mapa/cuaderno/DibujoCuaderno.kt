package app.trombito.rallycopilot.ui.mapa.cuaderno

import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.trombito.rallycopilot.ui.theme.LocalTemaOscuro

// Papel con renglones sutiles que sigue el tema: carbón en oscuro, superficie clara en claro.
private val PAPEL_OSCURO = Color(0xFF181A1F)
private val BORDE_HOJA_OSCURO = Color(0xFF3A3D44)
private val AGUJERO_OSCURO = Color(0xFF0E0F12)
private const val OPACIDAD_RENGLON = 0.09f
private const val AGUJEROS = 7
private const val OPACIDAD_MARCADOR = 0.28f
private const val SOMBRA_SALIENTE = 0.55f
private const val SOMBRA_ENTRANTE = 0.35f
private const val SOMBRA_MAXIMA = 0.7f
private const val ESCALA_MINIMA = 0.001f

/** Cuánto se ha desplazado la página [pagina] del centro: 0 la que se ve, 1 la siguiente, −1 la anterior. */
private fun distanciaDePagina(
    pager: PagerState,
    pagina: Int,
): Float = (pagina - pager.currentPage) - pager.currentPageOffsetFraction

/**
 * La hoja que se pasa como en un libro con el lomo a la izquierda: se anula el desplazamiento del pager y la hoja que
 * sale se pliega hacia el lomo (se estrecha y se oscurece) dejando ver la siguiente, que está debajo. Al volver atrás,
 * la hoja se despliega sobre la actual.
 */
internal fun Modifier.hojaQueSePasa(
    pager: PagerState,
    pagina: Int,
): Modifier =
    this
        .zIndex(-pagina.toFloat())
        .graphicsLayer {
            val o = distanciaDePagina(pager, pagina)
            translationX = -o * size.width
            transformOrigin = TransformOrigin(0f, 0.5f)
            if (o < 0f) scaleX = (1f + o).coerceIn(ESCALA_MINIMA, 1f)
        }.drawWithContent {
            drawContent()
            val o = distanciaDePagina(pager, pagina)
            val sombra = if (o < 0f) -o * SOMBRA_SALIENTE else (1f - o).coerceAtLeast(0f) * SOMBRA_ENTRANTE
            if (sombra > 0f) drawRect(Color.Black.copy(alpha = sombra.coerceAtMost(SOMBRA_MAXIMA)))
        }

/** El papel de la hoja. */
@Composable
@ReadOnlyComposable
internal fun papelHoja(): Color =
    if (LocalTemaOscuro.current) PAPEL_OSCURO else MaterialTheme.colorScheme.surfaceContainerLowest

/** El canto de la hoja y el aro de los agujeros. */
@Composable
@ReadOnlyComposable
internal fun bordeHoja(): Color =
    if (LocalTemaOscuro.current) BORDE_HOJA_OSCURO else MaterialTheme.colorScheme.outlineVariant

/** El renglón, sutil: una raya del color del texto casi transparente. */
@Composable
@ReadOnlyComposable
internal fun colorRenglon(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = OPACIDAD_RENGLON)

/** El hueco del espiral: más oscuro que el papel en oscuro, el fondo del tema en claro. */
@Composable
@ReadOnlyComposable
internal fun colorAgujero(): Color =
    if (LocalTemaOscuro.current) AGUJERO_OSCURO else MaterialTheme.colorScheme.surfaceVariant

/** Los agujeros del espiral, a la izquierda de la hoja. */
internal fun DrawScope.espiral(
    agujero: Color,
    borde: Color,
) {
    val radio = 5.dp.toPx()
    repeat(AGUJEROS) { i ->
        val centro = Offset(13.dp.toPx(), size.height * (i + 1) / (AGUJEROS + 1))
        drawCircle(agujero, radio, centro)
        drawCircle(borde, radio, centro, style = Stroke(1.dp.toPx()))
    }
}

/** La línea del renglón, sutil, al pie de cada uno. */
internal fun DrawScope.lineaDeRenglon(color: Color) {
    val y = size.height - 0.5.dp.toPx()
    drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
}

/** El rotulador: una banda del color de acento tras la nota y una raya gruesa debajo, como subrayada a mano. */
internal fun DrawScope.subrayado(laton: Color) {
    drawRoundRect(
        color = laton.copy(alpha = OPACIDAD_MARCADOR),
        cornerRadius = CornerRadius(6.dp.toPx()),
    )
    val y = size.height - 3.dp.toPx()
    drawLine(
        color = laton,
        start = Offset(4.dp.toPx(), y),
        end = Offset(size.width - 4.dp.toPx(), y),
        strokeWidth = 4.dp.toPx(),
        cap = StrokeCap.Round,
    )
}
