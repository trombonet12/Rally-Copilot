package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas

const val ETIQUETA_UNIRSE_CONFIRMAR = "comunidad-unirse-confirmar"
const val ETIQUETA_UNIRSE_DIALOGO = "comunidad-unirse-dialogo"
const val ETIQUETA_UNIRSE_CANCELAR = "comunidad-unirse-cancelar"
const val ETIQUETA_UNIRSE_FALLO = "comunidad-unirse-fallo"
const val ETIQUETA_UNIRSE_INVALIDA = "comunidad-unirse-invalida"
const val ETIQUETA_UNIRSE_AVISO = "comunidad-unirse-aviso"

/** Callbacks de los diálogos de unirse. */
class AccionesUnirse(
    val onConfirmar: () -> Unit = {},
    val onDescartar: () -> Unit = {},
    val onInvalidaVista: () -> Unit = {},
    val onAvisoVisto: () -> Unit = {},
)

/**
 * Los diálogos de «unirse»: la confirmación «Unirte a <nombre>» cuando hay una invitación válida y las normas están
 * aceptadas, el aviso de que un texto no es una invitación y el aviso que deja la capa de datos al recibir un archivo
 * de grupo. Se pinta encima de la pantalla en que estés.
 */
@Composable
fun DialogosUnirse(
    estado: UnirseUiState,
    acciones: AccionesUnirse,
) {
    estado.aviso?.let { DialogoAviso(it, acciones.onAvisoVisto) }
    val invitacion = estado.invitacion
    if (estado.confirmando && invitacion != null) DialogoConfirmarUnirse(invitacion.nombre, estado, acciones)
    val invalida = estado.mensajeInvalida
    if (invalida != null && invitacion == null) {
        val texto = invalida.ifBlank { stringResource(R.string.comunidad_invitacion_invalida_texto) }
        AlertDialog(
            onDismissRequest = acciones.onInvalidaVista,
            modifier = Modifier.testTag(ETIQUETA_UNIRSE_INVALIDA),
            title = { Text(stringResource(R.string.comunidad_invitacion_invalida_titulo)) },
            text = { Text(texto, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = acciones.onInvalidaVista) { Text(stringResource(R.string.comunidad_entendido)) }
            },
        )
    }
}

@Composable
private fun DialogoConfirmarUnirse(
    nombre: String,
    estado: UnirseUiState,
    acciones: AccionesUnirse,
) {
    AlertDialog(
        onDismissRequest = { if (!estado.uniendo) acciones.onDescartar() },
        modifier = Modifier.testTag(ETIQUETA_UNIRSE_DIALOGO),
        title = { Text(stringResource(R.string.comunidad_confirmar_titulo, nombre)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
                Text(
                    text = stringResource(R.string.comunidad_confirmar_texto),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (estado.uniendo) {
                    Uniendo()
                }
                if (estado.falloAlUnirse) {
                    Text(
                        text = stringResource(R.string.comunidad_confirmar_fallo),
                        style = Ayuda,
                        color = MaterialTheme.colorScheme.error,
                        modifier =
                            Modifier
                                .testTag(ETIQUETA_UNIRSE_FALLO)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = acciones.onConfirmar,
                enabled = !estado.uniendo,
                modifier = Modifier.testTag(ETIQUETA_UNIRSE_CONFIRMAR),
            ) { Text(stringResource(R.string.comunidad_confirmar_boton)) }
        },
        dismissButton = {
            TextButton(
                onClick = acciones.onDescartar,
                enabled = !estado.uniendo,
                modifier = Modifier.testTag(ETIQUETA_UNIRSE_CANCELAR),
            ) { Text(stringResource(R.string.comunidad_cancelar)) }
        },
    )
}

@Composable
private fun DialogoAviso(
    aviso: String,
    onVisto: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onVisto,
        modifier = Modifier.testTag(ETIQUETA_UNIRSE_AVISO),
        title = { Text(stringResource(R.string.comunidad_aviso_titulo)) },
        text = { Text(aviso, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onVisto) { Text(stringResource(R.string.comunidad_entendido)) }
        },
    )
}

@Composable
private fun Uniendo() {
    val texto = stringResource(R.string.comunidad_confirmar_uniendo)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.m),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        CircularProgressIndicator(Modifier.size(Medidas.indicadorCarga))
        Text(texto, style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
