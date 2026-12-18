package app.trombito.rallycopilot.ui.repeticion

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.repeticion.FormatoRender
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import app.trombito.rallycopilot.ui.theme.RojoAcento
import kotlin.math.sin

const val ETIQUETA_REPETICION_PREVIA = "repeticion-previa"
const val ETIQUETA_REPETICION_PREVIA_VELOCIDAD = "repeticion-previa-velocidad"
const val ETIQUETA_REPETICION_PREVIA_LOGO = "repeticion-previa-logo"

private val CIELO_ALTO = Color(0xFF0B1626)
private val CIELO_BAJO = Color(0xFF5B6B78)
private val MONTANA_LEJOS = Color(0xFF2A3B3A)
private val MONTANA_CERCA = Color(0xFF16231F)
private val BLANCO_VIDEO = Color(0xFFFFFFFF)
private val VERDE_DELTA = Color(0xFF3DDC84)
private val SEPARACION_VIDEO = 6.dp
private val ESTILO_CRONO =
    TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, color = BLANCO_VIDEO)
private val ESTILO_CIFRA = ESTILO_CRONO.copy(fontSize = 22.sp)
private val ESTILO_PEQUENO = ESTILO_CRONO.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold)

/**
 * Fotograma de ejemplo del vídeo, dibujado con el lienzo mientras el render real no da un fotograma: cielo, dos
 * cordilleras (más altas cuanto más relieve), la ruta en rojo y los rótulos que estén activados (crono y delta
 * siempre; velocidad y logo según [opciones]). Es la imagen de un vídeo, no un panel de la interfaz: lleva sus colores
 * fijos en tema claro y oscuro. Con [formato] cambia el encuadre.
 */
@Composable
fun VistaPreviaPlaceholder(
    formato: FormatoRender,
    opciones: OpcionesRepeticion,
    modifier: Modifier = Modifier,
) {
    val descripcion =
        stringResource(
            R.string.repeticion_previa_desc,
            stringResource(
                if (formato == FormatoRender.VERTICAL_9_16) {
                    R.string.repeticion_formato_vertical
                } else {
                    R.string.repeticion_formato_horizontal
                },
            ),
        )
    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(8.dp))
                .testTag(ETIQUETA_REPETICION_PREVIA)
                .clearAndSetSemantics { contentDescription = descripcion },
    ) {
        Canvas(Modifier.fillMaxSize()) { dibujarEscena(opciones.exageracionVertical.toFloat()) }
        Text(
            text = stringResource(R.string.repeticion_previa_crono),
            style = ESTILO_CRONO,
            modifier = Modifier.align(Alignment.TopStart).padding(top = 14.dp, start = SEPARACION_VIDEO),
        )
        Text(
            text = stringResource(R.string.repeticion_previa_delta),
            style = ESTILO_PEQUENO.copy(color = VERDE_DELTA),
            modifier = Modifier.align(Alignment.TopStart).padding(top = 32.dp, start = SEPARACION_VIDEO),
        )
        if (opciones.mostrarVelocidad) {
            Text(
                text = stringResource(R.string.repeticion_previa_velocidad),
                style = ESTILO_CIFRA,
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = SEPARACION_VIDEO, bottom = 14.dp)
                        .testTag(ETIQUETA_REPETICION_PREVIA_VELOCIDAD),
            )
        }
        if (opciones.logo) {
            Text(
                text = stringResource(R.string.repeticion_previa_marca),
                style = ESTILO_PEQUENO,
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = SEPARACION_VIDEO, bottom = SEPARACION_VIDEO)
                        .testTag(ETIQUETA_REPETICION_PREVIA_LOGO),
            )
        }
    }
}

private fun DrawScope.dibujarEscena(exageracion: Float) {
    val ancho = size.width
    val alto = size.height
    drawRect(Brush.verticalGradient(listOf(CIELO_ALTO, CIELO_BAJO), 0f, alto * 0.7f))
    drawPath(cordillera(ancho, alto, base = 0.62f, amplitud = 0.16f * exageracion, fase = 0.7f), MONTANA_LEJOS)
    drawPath(cordillera(ancho, alto, base = 0.78f, amplitud = 0.2f * exageracion, fase = 2.1f), MONTANA_CERCA)
    val ruta =
        Path().apply {
            moveTo(ancho * 0.1f, alto)
            cubicTo(ancho * 0.7f, alto * 0.92f, ancho * 0.2f, alto * 0.84f, ancho * 0.62f, alto * 0.74f)
        }
    drawPath(ruta, RojoAcento, style = Stroke(width = ancho * 0.025f, cap = StrokeCap.Round))
    drawCircle(BLANCO_VIDEO, radius = ancho * 0.02f, center = Offset(ancho * 0.62f, alto * 0.74f))
}

private fun cordillera(
    ancho: Float,
    alto: Float,
    base: Float,
    amplitud: Float,
    fase: Float,
): Path {
    val pasos = 24
    return Path().apply {
        moveTo(0f, alto)
        for (i in 0..pasos) {
            val x = ancho * i / pasos
            val onda = sin(i * 0.55f + fase) * 0.5f + sin(i * 1.3f + fase * 2f) * 0.25f
            lineTo(x, alto * (base - amplitud * (onda + 0.5f)))
        }
        lineTo(ancho, alto)
        close()
    }
}
