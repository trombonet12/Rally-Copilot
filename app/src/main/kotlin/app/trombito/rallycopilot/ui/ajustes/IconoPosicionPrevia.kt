package app.trombito.rallycopilot.ui.ajustes

import androidx.annotation.StringRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.ajustes.IconoPosicion
import app.trombito.rallycopilot.domain.ajustes.OpcionesMarcador
import app.trombito.rallycopilot.domain.ajustes.TamanoMarcador
import app.trombito.rallycopilot.ui.comun.nombre
import app.trombito.rallycopilot.ui.mapa.bitmapMarcador
import app.trombito.rallycopilot.ui.mapa.ladoBitmapMarcadorDp
import app.trombito.rallycopilot.ui.theme.Espacio

const val ETIQUETA_ICONO_PREVIA_PREFIJO = "icono-posicion-previa-"

/** Las opciones del marcador que enseñan las vistas previas de Ajustes (las pone la ruta desde las preferencias). */
internal val LocalOpcionesMarcador = staticCompositionLocalOf { OpcionesMarcador() }

private const val VUELTA_MS = 14_000
private const val GRADOS_VUELTA = 360f
private val ESQUINA_BALDOSA = 10.dp

/** Lado del dibujo del marcador (unidades del dibujo); abajo, lo que llega de su centro al punto más lejano. */
private const val UNIDADES_ICONO = 48f
private const val RADIO_MARCADOR_UNIDADES = 29f
private val MARGEN_BALDOSA = 4.dp

/**
 * Cuánto hay que encoger el marcador de [tamano] para que, girando, no se corte en una baldosa de [lado] dp: 1 si cabe
 * (con un margen de [MARGEN_BALDOSA]) y menos si no (el tamaño enorme es más grande que la baldosa de un móvil).
 */
internal fun escalaPreviaMarcador(
    lado: Dp,
    tamano: TamanoMarcador,
): Float {
    val radioDp = RADIO_MARCADOR_UNIDADES * tamano.dp / UNIDADES_ICONO
    val libreDp = lado.value / 2f - MARGEN_BALDOSA.value
    return (libreDp / radioDp).coerceIn(0f, 1f)
}

/** Los tres mapas de la vista previa: lo que hay debajo del marcador. [clave] va en la etiqueta de pruebas. */
private enum class FondoPrevia(
    val clave: String,
    @StringRes val descripcion: Int,
    val suelo: Color,
    val bordeVia: Color,
    val via: Color,
    val satelite: Boolean = false,
) {
    CLARO("claro", R.string.icono_posicion_previa_claro, Color(0xFFEDE9DF), Color(0xFFCFC8B8), Color(0xFFFFFFFF)),
    OSCURO("oscuro", R.string.icono_posicion_previa_oscuro, Color(0xFF16181D), Color(0xFF0A0B0D), Color(0xFF30343C)),
    SATELITE(
        "satelite",
        R.string.icono_posicion_previa_satelite,
        Color(0xFF3B4A36),
        Color(0xFF6F6C62),
        Color(0xFF8D8A7E),
        satelite = true,
    ),
}

private val RUTA_ROJA = Color(0xFFE02A32)
private val BOSQUE_OSCURO = Color(0xFF2F3D2C)
private val BOSQUE_CLARO = Color(0xFF4A5540)

/**
 * El marcador sobre un mapa claro, uno oscuro y uno de satélite, con los colores, el contorno, el halo, el tamaño y el
 * dorsal elegidos y girando despacio para enseñar el rumbo y que el dorsal gira con él. Es el mismo bitmap que sale
 * en el mapa. [horizontal]: las tres baldosas en fila (vertical) o apiladas (en apaisado, donde falta ancho).
 */
@Composable
internal fun PreviaMarcador(
    icono: IconoPosicion,
    opciones: OpcionesMarcador,
    modifier: Modifier = Modifier,
    horizontal: Boolean = true,
    rotar: Boolean = true,
) {
    val grados = if (rotar) giroContinuo() else 0f
    if (horizontal) {
        Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Espacio.s)) {
            FondoPrevia.entries.forEach { fondo ->
                BaldosaMapa(fondo, icono, opciones, grados, Modifier.weight(1f).aspectRatio(1f))
            }
        }
    } else {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
            FondoPrevia.entries.forEach { fondo ->
                BaldosaMapa(fondo, icono, opciones, grados, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

/** Los grados de la vuelta lenta y continua del marcador (una vuelta cada [VUELTA_MS] ms). */
@Composable
private fun giroContinuo(): Float {
    val giro by rememberInfiniteTransition(label = "giro-marcador").animateFloat(
        initialValue = 0f,
        targetValue = GRADOS_VUELTA,
        animationSpec = infiniteRepeatable(tween(VUELTA_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "giro",
    )
    return giro
}

@Composable
private fun BaldosaMapa(
    fondo: FondoPrevia,
    icono: IconoPosicion,
    opciones: OpcionesMarcador,
    grados: Float,
    modifier: Modifier = Modifier,
) {
    val descripcion =
        stringResource(
            R.string.icono_posicion_previa_descripcion,
            stringResource(icono.nombre()),
            stringResource(fondo.descripcion),
        )
    BoxWithConstraints(
        modifier =
            modifier
                .clip(RoundedCornerShape(ESQUINA_BALDOSA))
                .testTag(ETIQUETA_ICONO_PREVIA_PREFIJO + fondo.clave)
                .semantics { contentDescription = descripcion },
        contentAlignment = Alignment.Center,
    ) {
        val escala = escalaPreviaMarcador(minOf(maxWidth, maxHeight), opciones.tamano)
        Canvas(Modifier.fillMaxSize()) { dibujarMapa(fondo) }
        ImagenMarcador(
            icono,
            opciones,
            Modifier.graphicsLayer {
                rotationZ = grados
                scaleX = escala
                scaleY = escala
            },
        )
    }
}

/** El bitmap del marcador a su tamaño real en dp (pintado para la densidad de la pantalla). */
@Composable
internal fun ImagenMarcador(
    icono: IconoPosicion,
    opciones: OpcionesMarcador,
    modifier: Modifier = Modifier,
) {
    val densidad = LocalDensity.current.density
    val imagen = remember(icono, opciones, densidad) { bitmapMarcador(icono, opciones, densidad).asImageBitmap() }
    Image(
        bitmap = imagen,
        contentDescription = null,
        modifier = modifier.size(ladoBitmapMarcadorDp(opciones.tamano).dp),
    )
}

/** Un mapa de ejemplo: suelo, una carretera en diagonal con su borde y la ruta en rojo; el satélite añade monte. */
private fun DrawScope.dibujarMapa(fondo: FondoPrevia) {
    drawRect(fondo.suelo)
    if (fondo.satelite) {
        val bosque =
            Path().apply {
                moveTo(0f, size.height * 0.26f)
                lineTo(size.width * 0.36f, size.height * 0.45f)
                lineTo(size.width * 0.62f, size.height * 0.15f)
                lineTo(size.width, size.height * 0.55f)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
        drawPath(bosque, BOSQUE_OSCURO)
        val cumbre =
            Path().apply {
                moveTo(size.width * 0.71f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width, size.height * 0.38f)
                close()
            }
        drawPath(cumbre, BOSQUE_CLARO)
    }
    val inicio = Offset(size.width * 0.2f, size.height * 1.13f)
    val fin = Offset(size.width * 0.8f, -size.height * 0.13f)
    drawLine(fondo.bordeVia, inicio, fin, strokeWidth = size.width * 0.26f)
    drawLine(fondo.via, inicio, fin, strokeWidth = size.width * 0.21f)
    drawLine(RUTA_ROJA, center, fin, strokeWidth = size.width * 0.06f, cap = StrokeCap.Butt)
}
