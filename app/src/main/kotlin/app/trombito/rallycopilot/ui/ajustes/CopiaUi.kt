package app.trombito.rallycopilot.ui.ajustes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.copia.MotivoCopiaInvalida
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comunidad.IconosComunidad
import app.trombito.rallycopilot.ui.repeticion.IconosRepeticion
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Espacio
import java.time.LocalDate

const val ETIQUETA_AJUSTES_GRUPOS = "ajustes-datos-grupos"
const val ETIQUETA_AJUSTES_PRIVACIDAD = "ajustes-datos-privacidad"
const val ETIQUETA_AJUSTES_ZONAS_PRIVADAS = "ajustes-datos-zonas-privadas"
const val ETIQUETA_AJUSTES_EXPORTAR = "ajustes-copia-exportar"
const val ETIQUETA_AJUSTES_IMPORTAR = "ajustes-copia-importar"
const val ETIQUETA_AJUSTES_COPIA_AUTOMATICA = "ajustes-copia-automatica"
const val ETIQUETA_AJUSTES_COPIAR_AHORA = "ajustes-copia-ahora"
const val ETIQUETA_COPIA_PROGRESO = "ajustes-copia-progreso"
const val ETIQUETA_COPIA_CONFIRMAR = "ajustes-copia-confirmar"
const val ETIQUETA_COPIA_CANCELAR = "ajustes-copia-cancelar"
const val ETIQUETA_COPIA_EXPORTAR_ACEPTAR = "ajustes-copia-exportar-aceptar"
const val ETIQUETA_COPIA_EXPORTAR_CANCELAR = "ajustes-copia-exportar-cancelar"

/** Nombre propuesto al guardar la copia: `rally-copilot-AAAA-MM-DD.zip`. */
fun nombreArchivoCopia(fecha: LocalDate = LocalDate.now()): String = "rally-copilot-$fecha.zip"

/**
 * Grupos y datos: la entrada a los grupos de amigos (tu seudónimo y tu color se eligen allí), la copia de seguridad
 * (automática, ahora, exportar e importar, con progreso mientras trabaja) y una nota de privacidad. Los mapas offline y
 * las regiones están en Mapa.
 */
@Composable
internal fun ControlesDatos(
    acciones: AccionesAjustes,
    copiaEnCurso: Boolean,
    copiaAutomatica: Boolean = true,
) {
    FilaAccion(
        titulo = stringResource(R.string.ajustes_datos_grupos_titulo),
        detalle = stringResource(R.string.ajustes_datos_grupos_detalle),
        etiqueta = ETIQUETA_AJUSTES_GRUPOS,
        onClick = acciones.onGrupos,
        icono = IconosComunidad.Grupo,
        navega = true,
    )
    FilaAccion(
        titulo = stringResource(R.string.zonas_titulo),
        detalle = stringResource(R.string.zonas_ajustes_detalle),
        etiqueta = ETIQUETA_AJUSTES_ZONAS_PRIVADAS,
        onClick = acciones.onZonasPrivadas,
        icono = IconosRepeticion.Candado,
        navega = true,
    )
    Opcion(R.string.ajustes_datos_copia_titulo, null) {
        Column(verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
            FilaInterruptor(
                titulo = stringResource(R.string.copia_automatica),
                marcado = copiaAutomatica,
                onCambio = acciones.onCopiaAutomatica,
                etiqueta = ETIQUETA_AJUSTES_COPIA_AUTOMATICA,
                detalle = stringResource(R.string.copia_automatica_detalle),
            )
            FilaAccion(
                titulo = stringResource(R.string.copia_ahora),
                detalle = stringResource(R.string.copia_ahora_detalle),
                etiqueta = ETIQUETA_AJUSTES_COPIAR_AHORA,
                onClick = acciones.onCopiarAhora,
                icono = Iconos.Descarga,
                habilitada = !copiaEnCurso,
            )
            FilaAccion(
                titulo = stringResource(R.string.copia_exportar),
                detalle = stringResource(R.string.copia_exportar_detalle),
                etiqueta = ETIQUETA_AJUSTES_EXPORTAR,
                onClick = acciones.onExportarCopia,
                icono = Iconos.Descarga,
                habilitada = !copiaEnCurso,
            )
            FilaAccion(
                titulo = stringResource(R.string.copia_importar),
                detalle = stringResource(R.string.copia_importar_detalle),
                etiqueta = ETIQUETA_AJUSTES_IMPORTAR,
                onClick = acciones.onImportarCopia,
                icono = Iconos.Importar,
                habilitada = !copiaEnCurso,
            )
            if (copiaEnCurso) {
                LinearProgressIndicator(Modifier.fillMaxWidth().testTag(ETIQUETA_COPIA_PROGRESO))
                Text(stringResource(R.string.copia_progreso), style = Ayuda)
            }
        }
    }
    NotaPrivacidadDatos()
}

@Composable
private fun NotaPrivacidadDatos() {
    Opcion(R.string.ajustes_datos_privacidad_titulo, null) {
        Text(
            text = stringResource(R.string.ajustes_datos_privacidad_texto),
            style = Ayuda,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(ETIQUETA_AJUSTES_PRIVACIDAD),
        )
    }
}

/**
 * Aviso antes de elegir dónde guardar la copia: lleva los recorridos (con por dónde y a qué hora has estado) y la
 * ubicación de Casa, así que conviene guardarla en un sitio privado.
 */
@Composable
internal fun DialogoExportarCopia(
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(stringResource(R.string.copia_exportar_aviso_titulo)) },
        text = { Text(stringResource(R.string.copia_exportar_aviso_texto)) },
        confirmButton = {
            TextButton(onClick = onConfirmar, modifier = Modifier.testTag(ETIQUETA_COPIA_EXPORTAR_ACEPTAR)) {
                Text(stringResource(R.string.copia_exportar_aviso_aceptar))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancelar, modifier = Modifier.testTag(ETIQUETA_COPIA_EXPORTAR_CANCELAR)) {
                Text(stringResource(R.string.copia_cancelar))
            }
        },
    )
}

/** Confirmación antes de elegir la copia: importar sustituye lo que hay. */
@Composable
internal fun DialogoImportarCopia(
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(stringResource(R.string.copia_confirmar_titulo)) },
        text = { Text(stringResource(R.string.copia_confirmar_texto)) },
        confirmButton = {
            TextButton(onClick = onConfirmar, modifier = Modifier.testTag(ETIQUETA_COPIA_CONFIRMAR)) {
                Text(stringResource(R.string.copia_confirmar_aceptar))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancelar, modifier = Modifier.testTag(ETIQUETA_COPIA_CANCELAR)) {
                Text(stringResource(R.string.copia_cancelar))
            }
        },
    )
}

/** Avisa (snackbar) de cómo acabó la copia y da el aviso por visto. */
@Composable
internal fun AvisoCopia(
    estado: EstadoCopia,
    avisos: SnackbarHostState,
    onVisto: () -> Unit,
) {
    val mensaje =
        when (estado) {
            EstadoCopia.Exportada -> stringResource(R.string.copia_exportada)
            EstadoCopia.Copiada -> stringResource(R.string.copia_guardada_movil)
            EstadoCopia.Importada -> stringResource(R.string.copia_importada)
            is EstadoCopia.Fallo -> stringResource(textoFallo(estado.motivo))
            else -> null
        }
    LaunchedEffect(estado) {
        if (mensaje != null) {
            avisos.showSnackbar(mensaje, duration = SnackbarDuration.Long)
            onVisto()
        }
    }
}

private fun textoFallo(motivo: MotivoCopiaInvalida): Int =
    when (motivo) {
        MotivoCopiaInvalida.NO_SE_PUEDE_ABRIR -> R.string.copia_fallo_abrir
        MotivoCopiaInvalida.ARCHIVO_INVALIDO -> R.string.copia_fallo_invalido
        MotivoCopiaInvalida.DEMASIADO_GRANDE -> R.string.copia_fallo_grande
        MotivoCopiaInvalida.ESQUEMA_FUTURO -> R.string.copia_fallo_futuro
        MotivoCopiaInvalida.BASE_DANADA -> R.string.copia_fallo_danada
        MotivoCopiaInvalida.INCOMPATIBLE -> R.string.copia_fallo_incompatible
    }
