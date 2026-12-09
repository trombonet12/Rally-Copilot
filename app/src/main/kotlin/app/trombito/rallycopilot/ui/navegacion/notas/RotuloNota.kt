package app.trombito.rallycopilot.ui.navegacion.notas

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.theme.Rotulo
import app.trombito.rallycopilot.ui.theme.SobreMapa

private const val FRACCION_TEXTO_MINIMO = 0.55f
private const val TEXTO_MINIMO_SP = 10f
private const val FRACCION_INSIGNIA = 0.62f

/**
 * Texto de la nota en el estilo [Rotulo]: nunca se corta ni lleva «…». Se prefiere una línea y se encoge (autoSize)
 * hasta el 55 % de la fuente (o [minimoSp]); si ni así cabe en una línea admite [Medidas.lineas] líneas y se encoge
 * hasta [TEXTO_MINIMO_SP] (10 dp reales aunque la letra del sistema sea grande), el último mínimo legible.
 */
@Composable
internal fun TextoRotulo(
    texto: AnnotatedString,
    color: Color,
    medidas: Medidas,
    modifier: Modifier = Modifier,
    minimoSp: Float = 0f,
) {
    val medidor = rememberTextMeasurer()
    val densidad = LocalDensity.current
    BoxWithConstraints(modifier) {
        val disponible = constraints.maxWidth
        val completo = medidas.texto.value
        val preferido = maxOf(completo * FRACCION_TEXTO_MINIMO, minimoSp)
        val unaLinea =
            remember(texto, preferido, disponible, densidad) {
                medidor.measure(texto, estiloRotulo(preferido), softWrap = false, maxLines = 1).size.width <= disponible
            }
        Text(
            text = texto,
            color = color,
            style = estiloRotulo(completo),
            maxLines = if (unaLinea) 1 else medidas.lineas,
            textAlign = TextAlign.Start,
            autoSize =
                TextAutoSize.StepBased(
                    minFontSize = (TEXTO_MINIMO_SP / maxOf(densidad.fontScale, 1f)).sp,
                    maxFontSize = completo.sp,
                    stepSize = 0.5.sp,
                ),
        )
    }
}

internal fun estiloRotulo(tamano: Float): TextStyle = Rotulo.copy(fontSize = tamano.sp, lineHeight = 1.1.em)

/** Círculo ámbar con «!»: la nota pide precaución (resalto, badén, cuidado). */
@Composable
internal fun InsigniaCuidado(
    lado: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.size(lado).background(SobreMapa.acento, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.notas_insignia_cuidado),
            color = SobreMapa.panelOpaco,
            style = estiloRotulo(lado.value * FRACCION_INSIGNIA).copy(fontWeight = FontWeight.Black),
            maxLines = 1,
        )
    }
}
