package app.trombito.rallycopilot.ui.navegacion.notas

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.theme.Rotulo
import app.trombito.rallycopilot.ui.theme.SobreMapa

private const val FRACCION_INSIGNIA = 0.62f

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
