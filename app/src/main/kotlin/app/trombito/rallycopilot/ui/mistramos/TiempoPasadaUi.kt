package app.trombito.rallycopilot.ui.mistramos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.LocalColoresRally
import app.trombito.rallycopilot.ui.theme.Rotulo
import app.trombito.rallycopilot.ui.tramos.colorDelta
import app.trombito.rallycopilot.ui.tramos.formatearDelta
import app.trombito.rallycopilot.ui.tramos.formatearTiempo

/** Cifra de un tile o de una pasada: 22 sp, cursiva Black, sin el apretado de las cifras grandes. */
private val CifraTile = Rotulo.copy(fontSize = 22.sp, lineHeight = 26.sp, letterSpacing = 0.sp)

@Composable
internal fun TiempoYDiferencia(
    pasada: FilaPasada,
    marcarMejor: Boolean,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espacio.s)) {
        Text(
            text = formatearTiempo(pasada.totalMs),
            style = CifraTile,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (pasada.esMejor) {
            if (marcarMejor) MarcaMejor()
        } else {
            Text(
                text = formatearDelta(pasada.deltaMejorMs),
                style = MaterialTheme.typography.titleMedium,
                color = colorDelta(pasada.deltaMejorMs, LocalColoresRally.current, MaterialTheme.colorScheme.onSurface),
            )
        }
    }
}

/** Estrella y «Mejor»: la pasada más rápida del tramo (no es un récord: la primera pasada tampoco lo sería). */
@Composable
private fun MarcaMejor() {
    Icon(Iconos.Estrella, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    Text(
        text = stringResource(R.string.mistramos_mejor),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}
