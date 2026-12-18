package app.trombito.rallycopilot.ui.repeticion

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.comun.ChipIconoWrc
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.theme.Espacio

const val ETIQUETA_REPETICION_BOTON = "repeticion-boton"

/**
 * El botón «Repetición» (claqueta y texto) que abre la pantalla de repetición en vídeo de un viaje: va en la cabecera
 * del resumen del viaje y en el detalle de la pasada de Mis viajes.
 */
@Composable
fun BotonRepeticion(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val descripcion = stringResource(R.string.repeticion_entrada_desc)
    ChipIconoWrc(
        icono = Iconos.Claqueta,
        texto = stringResource(R.string.repeticion_entrada),
        onClick = onClick,
        modifier =
            modifier
                .padding(end = Espacio.s)
                .testTag(ETIQUETA_REPETICION_BOTON)
                .semantics { contentDescription = descripcion },
    )
}
