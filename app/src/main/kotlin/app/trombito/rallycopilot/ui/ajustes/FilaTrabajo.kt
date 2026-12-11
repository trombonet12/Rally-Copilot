package app.trombito.rallycopilot.ui.ajustes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.navegacion.coordenadasCortas
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Radios

const val ETIQUETA_AJUSTES_TRABAJO = "ajustes-trabajo"
const val ETIQUETA_AJUSTES_TRABAJO_BORRAR = "ajustes-trabajo-borrar"

private val TITULO = Cuerpo.copy(fontWeight = FontWeight.SemiBold)

/**
 * El trabajo de «Ir al trabajo»: sus coordenadas con «Borrar»; sin trabajo explica cómo fijarlo (mantener pulsado el
 * mapa y tocar «Trabajo»). Es la fila hermana de [FilaCasa].
 */
@Composable
internal fun FilaTrabajo(
    trabajo: PuntoGeo?,
    onBorrar: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = Radios.formaTarjeta,
        modifier = Modifier.fillMaxWidth().testTag(ETIQUETA_AJUSTES_TRABAJO),
    ) {
        Row(
            modifier = Modifier.heightIn(min = Medidas.accionPrincipal).padding(start = Espacio.l, end = Espacio.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espacio.m),
        ) {
            Icon(Iconos.Trabajo, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).padding(vertical = Espacio.m)) {
                Text(
                    stringResource(R.string.ajustes_trabajo_titulo),
                    style = TITULO,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = trabajo?.let(::coordenadasCortas) ?: stringResource(R.string.ajustes_trabajo_sin_fijar),
                    style = Ayuda,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
            if (trabajo != null) {
                TextButton(
                    onClick = onBorrar,
                    modifier = Modifier.heightIn(min = Medidas.zonaTactil).testTag(ETIQUETA_AJUSTES_TRABAJO_BORRAR),
                ) { Text(stringResource(R.string.ajustes_trabajo_borrar)) }
            }
        }
    }
}
