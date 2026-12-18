package app.trombito.rallycopilot.ui.mistramos

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.comun.CargandoWrc
import app.trombito.rallycopilot.ui.comun.Iconos

const val ETIQUETA_EDITAR_DESHACER = "editar-tramo-deshacer"
const val ETIQUETA_EDITAR_RESTAURAR_CONFIRMAR = "editar-tramo-restaurar-confirmar"
const val ETIQUETA_EDITAR_RESTAURAR_CANCELAR = "editar-tramo-restaurar-cancelar"

private const val ALFA_APAGADO = 0.38f

/** Deshacer la última edición de esta sesión; apagado mientras no haya ninguna. */
@Composable
internal fun BotonDeshacer(
    deshacibles: Int,
    onDeshacer: () -> Unit,
) {
    val hay = deshacibles > 0
    val colores = MaterialTheme.colorScheme
    val descripcion = stringResource(R.string.edicion_deshacer)
    IconButton(
        onClick = onDeshacer,
        enabled = hay,
        // La descripción va en el propio botón, no solo en el icono: se lee en el nodo etiquetado.
        modifier =
            Modifier
                .size(48.dp)
                .testTag(ETIQUETA_EDITAR_DESHACER)
                .semantics { contentDescription = descripcion },
    ) {
        Icon(
            imageVector = Iconos.Deshacer,
            contentDescription = null,
            tint = if (hay) colores.onSurface else colores.onSurface.copy(alpha = ALFA_APAGADO),
        )
    }
}

/** «¿Volver a las notas originales? Se pierden N ediciones»: restaurar borra todas las ediciones del tramo. */
@Composable
internal fun DialogoRestaurar(
    ediciones: Int,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(stringResource(R.string.edicion_restaurar_titulo)) },
        text = { Text(pluralStringResource(R.plurals.edicion_restaurar_texto, ediciones, ediciones)) },
        confirmButton = {
            TextButton(
                onClick = onConfirmar,
                modifier = Modifier.heightIn(min = 48.dp).testTag(ETIQUETA_EDITAR_RESTAURAR_CONFIRMAR),
            ) {
                Text(stringResource(R.string.edicion_restaurar_confirmar))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancelar,
                modifier = Modifier.heightIn(min = 48.dp).testTag(ETIQUETA_EDITAR_RESTAURAR_CANCELAR),
            ) {
                Text(stringResource(R.string.edicion_cancelar))
            }
        },
    )
}

/** «Restaurar las notas automáticas»: pide confirmación (se pierden todas las ediciones) antes de borrar. */
@Composable
internal fun BotonRestaurar(
    ediciones: Int,
    onRestaurar: () -> Unit,
) {
    var confirmando by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { confirmando = true }, modifier = Modifier.testTag(ETIQUETA_EDITAR_RESTAURAR)) {
        Text(stringResource(R.string.edicion_restaurar))
    }
    if (confirmando) {
        DialogoRestaurar(
            ediciones = ediciones,
            onConfirmar = {
                confirmando = false
                onRestaurar()
            },
            onCancelar = { confirmando = false },
        )
    }
}

@Composable
internal fun CargandoTramo(etiqueta: String) {
    Box(Modifier.fillMaxSize().testTag(etiqueta), contentAlignment = Alignment.Center) {
        CargandoWrc(stringResource(R.string.edicion_cargando))
    }
}
