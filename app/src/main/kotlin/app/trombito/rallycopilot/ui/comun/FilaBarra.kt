package app.trombito.rallycopilot.ui.comun

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono

private val ALTO_BARRA = 8.dp
private val ANCHO_MARCA = 2.dp
private val SALIDA_MARCA = 3.dp
private val ANCHO_ETIQUETA = 68.dp
private val ANCHO_FINAL = 76.dp
private val ALTO_FILA = 32.dp
private const val OPACIDAD_MARCA = 0.7f

/** Ancho de la columna de la placa de carretera de una fila; lo comparten las filas de récords del perfil. */
internal val ANCHO_PLACA_FILA = 92.dp

/** Ancho de la columna de la etiqueta más su hueco: lo que se sangra para alinear algo bajo la barra. */
internal val ANCHO_ROTULO_FILA = ANCHO_ETIQUETA + Espacio.s

/**
 * Barra de progreso 0..1 sin texto: pista tenue y relleno ámbar de extremos redondos. Con [marca] (0..1) dibuja un
 * hilo vertical, el umbral con el que se compara el valor. Es decorativa; [FilaBarra] la anuncia con su fila.
 */
@Composable
fun BarraWrc(
    progreso: Float,
    modifier: Modifier = Modifier,
    marca: Float? = null,
    alto: Dp = ALTO_BARRA,
) {
    val valor = progreso.coerceIn(0f, 1f)
    val pista = MaterialTheme.colorScheme.surfaceContainerHighest
    val relleno = MaterialTheme.colorScheme.primary
    val hilo = MaterialTheme.colorScheme.onSurface.copy(alpha = OPACIDAD_MARCA)
    Canvas(modifier.fillMaxWidth().height(alto + SALIDA_MARCA * 2).clearAndSetSemantics {}) {
        val grosor = alto.toPx()
        val y = (size.height - grosor) / 2
        val radio = CornerRadius(grosor / 2)
        drawRoundRect(pista, Offset(0f, y), Size(size.width, grosor), radio)
        if (valor > 0f) drawRoundRect(relleno, Offset(0f, y), Size(size.width * valor, grosor), radio)
        if (marca != null) {
            val x = size.width * marca.coerceIn(0f, 1f) - ANCHO_MARCA.toPx() / 2
            drawRect(hilo, Offset(x, 0f), Size(ANCHO_MARCA.toPx(), size.height))
        }
    }
}

/**
 * Fila de una barra: a la izquierda la [placa] de carretera o la [etiqueta] de una palabra, en medio la barra y a la
 * derecha el [valor] en negrita con un [secundario] pequeño debajo. La barra es [progreso] 0..1 con [marca] opcional, o
 * las [partes] de una [BarraApilada]. Es un solo nodo accesible que se lee con la [descripcion]; la barra de progreso
 * lleva su rango. Alto mínimo [altoMinimo] (32 dp): no se toca; una fila pulsable debe pedir 48 dp.
 */
@Suppress("LongParameterList") // API de componente: cada pieza de la fila es un parámetro con valor por defecto
@Composable
fun FilaBarra(
    descripcion: String,
    modifier: Modifier = Modifier,
    progreso: Float = 0f,
    etiqueta: String? = null,
    placa: String? = null,
    valor: String? = null,
    secundario: String? = null,
    marca: Float? = null,
    partes: List<ParteBarra>? = null,
    anchoFinal: Dp = ANCHO_FINAL,
    altoMinimo: Dp = ALTO_FILA,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = altoMinimo)
            .clearAndSetSemantics {
                contentDescription = descripcion
                if (partes == null) progressBarRangeInfo = ProgressBarRangeInfo(progreso.coerceIn(0f, 1f), 0f..1f)
            },
        horizontalArrangement = Arrangement.spacedBy(Espacio.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (placa != null) {
            Box(Modifier.width(ANCHO_PLACA_FILA), contentAlignment = Alignment.CenterStart) {
                // Una vía con varias referencias («Ma-3;Ma-10») lleva en la placa la primera: caben en su columna.
                PlacaCarretera(placa.substringBefore(';').trim(), tamano = TamanoPlaca.PEQUENA)
            }
        } else if (etiqueta != null) {
            Text(
                text = etiqueta,
                style = EtiquetaIcono,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(ANCHO_ETIQUETA),
            )
        }
        Box(Modifier.weight(1f)) {
            if (partes != null) {
                BarraApilada(partes)
            } else {
                BarraWrc(progreso, marca = marca)
            }
        }
        if (valor != null) ValorDeFila(valor, secundario, Modifier.width(anchoFinal))
    }
}

@Composable
private fun ValorDeFila(
    valor: String,
    secundario: String?,
    modifier: Modifier = Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.End) {
        Text(
            text = valor,
            style = EtiquetaIcono.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
        if (secundario != null) {
            Text(
                text = secundario,
                style = EtiquetaIcono.copy(fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
        }
    }
}
