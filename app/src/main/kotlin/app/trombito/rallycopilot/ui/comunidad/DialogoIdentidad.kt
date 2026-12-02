package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.comunidad.Identidad
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Espacio

const val ETIQUETA_IDENTIDAD_EDITAR = "comunidad-identidad-editar"
const val ETIQUETA_IDENTIDAD_GUARDAR = "comunidad-identidad-guardar"

/** Lo que edita el diálogo de identidad y qué hacer con ello. */
class AccionesIdentidad(
    val onSeudonimo: (String) -> Unit = {},
    val onColor: (Int) -> Unit = {},
    val onGuardar: () -> Unit = {},
    val onCancelar: () -> Unit = {},
)

/**
 * Cambia el seudónimo y el color con los mismos controles que las normas (campo con contador y los 8 colores) y la
 * vista previa de cómo saldrás. Guardar queda apagado mientras el seudónimo esté vacío o se esté guardando.
 */
@Composable
internal fun DialogoIdentidad(
    estado: GruposUiState,
    acciones: AccionesIdentidad,
) {
    AlertDialog(
        onDismissRequest = acciones.onCancelar,
        title = { Text(stringResource(R.string.comunidad_identidad_titulo)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).testTag(ETIQUETA_IDENTIDAD),
                verticalArrangement = Arrangement.spacedBy(Espacio.m),
            ) {
                OutlinedTextField(
                    value = estado.seudonimoEdicion,
                    onValueChange = acciones.onSeudonimo,
                    singleLine = true,
                    label = { Text(stringResource(R.string.comunidad_identidad_campo)) },
                    supportingText = {
                        val largo = estado.seudonimoEdicion.let { it.codePointCount(0, it.length) }
                        Text(stringResource(R.string.comunidad_identidad_contador, largo, Identidad.MAX_SEUDONIMO))
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth().testTag(ETIQUETA_IDENTIDAD_CAMPO),
                )
                SelectorColor(estado.colorEdicion, acciones.onColor)
                PrevistaMiembro(estado.seudonimoFinal, estado.colorEdicion)
                if (estado.falloIdentidad) {
                    Text(
                        text = stringResource(R.string.comunidad_identidad_fallo),
                        style = Ayuda,
                        color = MaterialTheme.colorScheme.error,
                        modifier =
                            Modifier
                                .testTag(ETIQUETA_IDENTIDAD_FALLO)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = acciones.onGuardar,
                enabled = estado.puedeGuardarIdentidad,
                modifier = Modifier.testTag(ETIQUETA_IDENTIDAD_GUARDAR),
            ) { Text(stringResource(R.string.comunidad_identidad_guardar)) }
        },
        dismissButton = {
            TextButton(onClick = acciones.onCancelar) { Text(stringResource(R.string.comunidad_cancelar)) }
        },
    )
}
