package app.trombito.rallycopilot.ui.repeticion

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.repeticion.VideoRepeticion
import app.trombito.rallycopilot.ui.theme.Medidas

const val ETIQUETA_REPETICION_MOVIL_DESCARGAR = "repeticion-movil-descargar"
const val ETIQUETA_REPETICION_MOVIL_SIN_DESCARGAR = "repeticion-movil-sin-descargar"
const val ETIQUETA_REPETICION_SALIR_CONFIRMAR = "repeticion-salir-confirmar"
const val ETIQUETA_REPETICION_SALIR_SEGUIR = "repeticion-salir-seguir"
const val ETIQUETA_REPETICION_BORRAR_CONFIRMAR = "repeticion-borrar-confirmar"
const val ETIQUETA_REPETICION_BORRAR_CONSERVAR = "repeticion-borrar-conservar"

/** Botón de diálogo con zona táctil de al menos 48 dp y su etiqueta de pruebas. */
private fun Modifier.botonDeDialogo(etiqueta: String): Modifier = heightIn(min = Medidas.zonaTactil).testTag(etiqueta)

/**
 * Los avisos de la pantalla: salir con la generación en marcha, borrar un vídeo y datos móviles. [confirmarSalida] y
 * [videoABorrar] los abre la pantalla; los cierra cada respuesta.
 */
@Composable
internal fun DialogosRepeticion(
    estado: RepeticionUiState,
    acciones: AccionesRepeticion,
    confirmarSalida: MutableState<Boolean>,
    videoABorrar: MutableState<VideoRepeticion?>,
) {
    if (confirmarSalida.value && estado.generando) {
        DialogoSalirGenerando(
            onSalir = {
                confirmarSalida.value = false
                acciones.onCancelar()
                acciones.onVolver()
            },
            onSeguir = { confirmarSalida.value = false },
        )
    }
    videoABorrar.value?.let { video ->
        DialogoBorrarVideo(
            onBorrar = {
                videoABorrar.value = null
                acciones.onBorrar(video)
            },
            onConservar = { videoABorrar.value = null },
        )
    }
    (estado.fase as? FaseRepeticion.ConfirmandoDatos)?.let { fase ->
        DialogoDatosMoviles(
            megabytes = fase.megabytes,
            onDescargar = { acciones.onConfirmarDatos(true) },
            onSinDescargar = { acciones.onConfirmarDatos(false) },
            onCerrar = acciones.onCancelarConfirmacion,
        )
    }
}

/** El aviso de datos móviles: descargar con ellos, generar sin descargar o cerrarlo sin hacer nada. */
@Composable
private fun DialogoDatosMoviles(
    megabytes: Int,
    onDescargar: () -> Unit,
    onSinDescargar: () -> Unit,
    onCerrar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text(stringResource(R.string.repeticion_movil_titulo)) },
        text = { Text(stringResource(R.string.repeticion_movil_texto, megabytes)) },
        confirmButton = {
            TextButton(onClick = onDescargar, modifier = Modifier.botonDeDialogo(ETIQUETA_REPETICION_MOVIL_DESCARGAR)) {
                Text(stringResource(R.string.repeticion_movil_descargar))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onSinDescargar,
                modifier = Modifier.botonDeDialogo(ETIQUETA_REPETICION_MOVIL_SIN_DESCARGAR),
            ) {
                Text(stringResource(R.string.repeticion_movil_sin_descargar))
            }
        },
    )
}

/** Salir con la generación en marcha: pregunta antes de tirar lo hecho. */
@Composable
private fun DialogoSalirGenerando(
    onSalir: () -> Unit,
    onSeguir: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onSeguir,
        title = { Text(stringResource(R.string.repeticion_salir_titulo)) },
        text = { Text(stringResource(R.string.repeticion_salir_texto)) },
        confirmButton = {
            TextButton(onClick = onSalir, modifier = Modifier.botonDeDialogo(ETIQUETA_REPETICION_SALIR_CONFIRMAR)) {
                Text(stringResource(R.string.repeticion_salir_confirmar))
            }
        },
        dismissButton = {
            TextButton(onClick = onSeguir, modifier = Modifier.botonDeDialogo(ETIQUETA_REPETICION_SALIR_SEGUIR)) {
                Text(stringResource(R.string.repeticion_salir_seguir))
            }
        },
    )
}

/** Borrar un vídeo que costó minutos generar: pide confirmación. */
@Composable
private fun DialogoBorrarVideo(
    onBorrar: () -> Unit,
    onConservar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onConservar,
        title = { Text(stringResource(R.string.repeticion_borrar_titulo)) },
        text = { Text(stringResource(R.string.repeticion_borrar_texto)) },
        confirmButton = {
            TextButton(onClick = onBorrar, modifier = Modifier.botonDeDialogo(ETIQUETA_REPETICION_BORRAR_CONFIRMAR)) {
                Text(stringResource(R.string.repeticion_borrar_confirmar))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onConservar,
                modifier = Modifier.botonDeDialogo(ETIQUETA_REPETICION_BORRAR_CONSERVAR),
            ) {
                Text(stringResource(R.string.repeticion_borrar_cancelar))
            }
        },
    )
}
