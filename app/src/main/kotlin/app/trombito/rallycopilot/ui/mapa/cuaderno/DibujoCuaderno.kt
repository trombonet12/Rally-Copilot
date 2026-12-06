package app.trombito.rallycopilot.ui.mapa.cuaderno

import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.ui.theme.LocalTemaOscuro
import kotlin.math.abs

// Papel con renglones sutiles que sigue el tema: carbón en oscuro, superficie clara en claro.
private val PAPEL_OSCURO = Color(0xFF181A1F)
private val BORDE_HOJA_OSCURO = Color(0xFF3A3D44)
private const val OPACIDAD_RENGLON = 0.09f
private const val OPACIDAD_MARCADOR = 0.28f
private const val OPACIDAD_PAGINA_LEJANA = 0.35f

/** Cuánto se ha desplazado la página [pagina] del centro: 0 la que se ve, 1 la siguiente, −1 la anterior. */
private fun distanciaDePagina(
    pager: PagerState,
    pagina: Int,
): Float = (pagina - pager.currentPage) - pager.currentPageOffsetFraction

/**
 * El cambio de hoja, sobrio: la página se desliza de lado con el dedo (la del pager, sin pliegues ni sombras) y se
 * atenúa un poco mientras sale, para que la que entra se lea limpia.
 */
internal fun Modifier.hojaQueSeDesliza(
    pager: PagerState,
    pagina: Int,
): Modifier =
    graphicsLayer {
        val lejania = abs(distanciaDePagina(pager, pagina)).coerceIn(0f, 1f)
        alpha = 1f - lejania * (1f - OPACIDAD_PAGINA_LEJANA)
    }

/** El papel de la hoja. */
@Composable
@ReadOnlyComposable
internal fun papelHoja(): Color =
    if (LocalTemaOscuro.current) PAPEL_OSCURO else MaterialTheme.colorScheme.surfaceContainerLowest

/** El canto de la hoja. */
@Composable
@ReadOnlyComposable
internal fun bordeHoja(): Color =
    if (LocalTemaOscuro.current) BORDE_HOJA_OSCURO else MaterialTheme.colorScheme.outlineVariant

/** El renglón, sutil: una raya del color del texto casi transparente. */
@Composable
@ReadOnlyComposable
internal fun colorRenglon(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = OPACIDAD_RENGLON)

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
