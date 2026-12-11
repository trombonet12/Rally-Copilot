package app.trombito.rallycopilot.ui.perfil.vitrina

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.ui.theme.LocalTemaOscuro
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Materiales del mueble de la vitrina (madera, cristal, balda y placa de latón). La madera y el latón son materiales,
 * como los metales de los trofeos: cambian con el tema claro u oscuro, no con la paleta de Material.
 */
@Suppress("LongParameterList") // un material por cada parte del mueble
@Immutable
internal class PaletaVitrina(
    val madera: List<Color>,
    val fondoCristal: List<Color>,
    val tabla: List<Color>,
    val reflejo: Float,
    val brillo: Float,
    val placa: List<Color>,
    val textoPlaca: Color,
    val laton2: Color,
)

private val PaletaOscura =
    PaletaVitrina(
        madera = listOf(Color(0xFF4D3825), Color(0xFF26190F)),
        fondoCristal = listOf(Color(0xFF1D2025), Color(0xFF0F1114)),
        tabla = listOf(Color(0xFF6A4C30), Color(0xFF3A2818)),
        reflejo = 0.10f,
        brillo = 0.30f,
        placa = listOf(Color(0xFFF0C46A), Color(0xFFA87420)),
        textoPlaca = Color(0xFF2A1C00),
        laton2 = Color(0xFF9B6F1E),
    )

private val PaletaClara =
    PaletaVitrina(
        madera = listOf(Color(0xFFCFA772), Color(0xFF8F6B3D)),
        fondoCristal = listOf(Color(0xFFFDFCF8), Color(0xFFE5E2D8)),
        tabla = listOf(Color(0xFFC19A66), Color(0xFF8C6A3C)),
        reflejo = 0.55f,
        brillo = 0.55f,
        placa = listOf(Color(0xFFE9BD60), Color(0xFF8C5A04)),
        textoPlaca = Color(0xFF2A1C00),
        laton2 = Color(0xFFC79A4A),
    )

@Composable
internal fun paletaVitrina(): PaletaVitrina = if (LocalTemaOscuro.current) PaletaOscura else PaletaClara

private const val GRADOS_MADERA = 150f
private const val GRADOS_REFLEJO = 112f
private const val FRACCION_ELIPSE_BRILLO = 0.6f
private const val OPACIDAD_REFLEJO = 0.55f
private val LUZ_CALIDA = Color(0xFFFFECB4)

/** Los extremos de un degradado a [grados] como lo calcula CSS (0° hacia arriba, en sentido horario) en una caja. */
internal fun lineaCss(
    grados: Float,
    ancho: Float,
    alto: Float,
): Pair<Offset, Offset> {
    val radianes = Math.toRadians(grados.toDouble())
    val dx = sin(radianes).toFloat()
    val dy = -cos(radianes).toFloat()
    val largo = abs(ancho * dx) + abs(alto * dy)
    val centro = Offset(ancho / 2f, alto / 2f)
    val mitad = Offset(dx, dy) * (largo / 2f)
    return (centro - mitad) to (centro + mitad)
}

/** Marco de madera del mueble: degradado en diagonal, sombra y un filo de luz arriba. */
internal fun Modifier.maderaDeMueble(
    paleta: PaletaVitrina,
    forma: RoundedCornerShape,
): Modifier =
    clip(forma)
        .drawBehind {
            val (inicio, fin) = lineaCss(GRADOS_MADERA, size.width, size.height)
            drawRect(Brush.linearGradient(paleta.madera, start = inicio, end = fin))
            drawLine(
                Color.White.copy(alpha = 0.25f),
                Offset(8.dp.toPx(), 0.5.dp.toPx()),
                Offset(size.width - 8.dp.toPx(), 0.5.dp.toPx()),
                strokeWidth = 1.dp.toPx(),
            )
        }

/**
 * Cristal de la vitrina: fondo en degradado, un foco de luz cálida arriba, un reflejo en diagonal por encima de lo que
 * hay dentro y una sombra interior; todo recortado con las esquinas redondeadas.
 */
@Composable
internal fun CristalVitrina(
    modifier: Modifier = Modifier,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    val paleta = paletaVitrina()
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(Brush.verticalGradient(paleta.fondoCristal))
            .drawBehind { dibujarFoco(paleta.brillo) }
            .drawWithContent {
                drawContent()
                dibujarReflejo(paleta.reflejo)
                dibujarSombraInterior()
            },
        content = contenido,
    )
}

private fun DrawScope.dibujarFoco(brillo: Float) {
    val ancho = size.width
    val alto = 60.dp.toPx()
    val radio = FRACCION_ELIPSE_BRILLO * ancho
    withTransform({ scale(1f, alto / radio, pivot = Offset(ancho / 2f, 0f)) }) {
        drawRect(
            Brush.radialGradient(
                0f to LUZ_CALIDA.copy(alpha = brillo),
                0.75f to Color.Transparent,
                center = Offset(ancho / 2f, 0f),
                radius = radio,
            ),
            size = Size(ancho, radio),
        )
    }
}

private fun DrawScope.dibujarReflejo(reflejo: Float) {
    val fuerte = Color.White.copy(alpha = reflejo * OPACIDAD_REFLEJO)
    val suave = Color.White.copy(alpha = reflejo * OPACIDAD_REFLEJO * OPACIDAD_REFLEJO)
    val (inicio, fin) = lineaCss(GRADOS_REFLEJO, size.width, size.height)
    drawRect(
        Brush.linearGradient(
            0f to fuerte,
            0.14f to fuerte,
            0.14f to Color.Transparent,
            0.24f to Color.Transparent,
            0.24f to suave,
            0.28f to suave,
            0.28f to Color.Transparent,
            1f to Color.Transparent,
            start = inicio,
            end = fin,
        ),
    )
}

private fun DrawScope.dibujarSombraInterior() {
    val alto = 10.dp.toPx()
    drawRect(
        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent), startY = 0f, endY = alto),
        size = Size(size.width, alto),
    )
    drawRoundRect(
        Color.Black.copy(alpha = 0.35f),
        cornerRadius = CornerRadius(9.dp.toPx()),
        style = Stroke(1.dp.toPx()),
    )
}

/** Balda de madera bajo una fila de trofeos, con su sombra corta y un filo de luz. */
@Composable
internal fun TablaVitrina(modifier: Modifier = Modifier) {
    val paleta = paletaVitrina()
    Box(
        modifier
            .fillMaxWidth()
            .height(8.dp)
            .drawBehind {
                val sombra = 8.dp.toPx()
                drawRect(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent),
                        startY = size.height,
                        endY = size.height + sombra,
                    ),
                    topLeft = Offset(0f, size.height),
                    size = Size(size.width, sombra),
                )
                drawRoundRect(
                    Brush.verticalGradient(paleta.tabla),
                    size = size,
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
                drawLine(
                    Color.White.copy(alpha = 0.3f),
                    Offset(0f, 0.5.dp.toPx()),
                    Offset(size.width, 0.5.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                )
            },
    )
}

/** Barra de progreso de latón: pista del tema y relleno en degradado; [progreso] 0..1. */
@Composable
internal fun BarraLaton(
    progreso: Float,
    modifier: Modifier = Modifier,
    alto: Dp = 8.dp,
) {
    val paleta = paletaVitrina()
    val forma = RoundedCornerShape(alto / 2)
    val relleno = Brush.horizontalGradient(listOf(paleta.laton2, MaterialTheme.colorScheme.primary))
    Box(
        modifier
            .fillMaxWidth()
            .height(alto)
            .clip(forma)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .drawBehind {
                val ancho = size.width * progreso.coerceIn(0f, 1f)
                if (ancho > 0f) {
                    val esquina = CornerRadius(size.height / 2f)
                    drawRoundRect(relleno, size = Size(ancho, size.height), cornerRadius = esquina)
                }
            },
    )
}
