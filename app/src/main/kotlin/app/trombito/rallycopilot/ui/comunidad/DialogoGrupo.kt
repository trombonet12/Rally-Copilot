package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.comunidad.ResumenGrupo

/** El diálogo abierto en la pantalla de un grupo (solo hay uno a la vez). */
internal enum class DialogoGrupo { INVITAR, SALIR_JUNTOS, TERMINAR_SESION, SALIR }

/** Los diálogos de la pantalla de un grupo: el que toque según [dialogo] (null = ninguno); [alCerrar] lo cierra. */
@Composable
internal fun DialogosDelGrupo(
    resumen: ResumenGrupo,
    acciones: AccionesGrupo,
    dialogo: DialogoGrupo?,
    alCerrar: () -> Unit,
) {
    when (dialogo) {
        DialogoGrupo.INVITAR -> {
            DialogoInvitar(
                nombre = resumen.grupo.nombre,
                enlace = resumen.grupo.invitacion.enlace(),
                onCompartir = { acciones.onCompartirEnlace(resumen.grupo.nombre, resumen.grupo.invitacion.enlace()) },
                onCerrar = alCerrar,
            )
        }

        DialogoGrupo.SALIR_JUNTOS -> {
            DialogoSalirJuntos(
                nombre = resumen.grupo.nombre,
                onElegir = { conRuta ->
                    alCerrar()
                    acciones.onSalirJuntos(conRuta)
                },
                onCancelar = alCerrar,
            )
        }

        DialogoGrupo.TERMINAR_SESION -> {
            DialogoTerminarSesion(
                onConfirmar = {
                    alCerrar()
                    acciones.onTerminarSesion()
                },
                onCancelar = alCerrar,
            )
        }

        DialogoGrupo.SALIR -> {
            DialogoSalirDelGrupo(resumen.grupo.nombre, acciones.onSalir, alCerrar)
        }

        null -> {
            Unit
        }
    }
}

@Composable
private fun DialogoSalirDelGrupo(
    nombre: String,
    onSalir: () -> Unit,
    alCerrar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(stringResource(R.string.comunidad_salir_titulo, nombre)) },
        text = { Text(stringResource(R.string.comunidad_salir_texto)) },
        confirmButton = {
            TextButton(
                onClick = {
                    alCerrar()
                    onSalir()
                },
                modifier = Modifier.testTag(ETIQUETA_GRUPO_SALIR_CONFIRMAR),
            ) { Text(stringResource(R.string.comunidad_salir_confirmar)) }
        },
        dismissButton = {
            TextButton(onClick = alCerrar) { Text(stringResource(R.string.comunidad_cancelar)) }
        },
    )
}

/**
 * «Salir juntos» con una ruta guiada en curso: ofrece compartirla (serás el líder) o salir sin ruta. Tocar fuera
 * cancela.
 */
@Composable
private fun DialogoSalirJuntos(
    nombre: String,
    onElegir: (conRuta: Boolean) -> Unit,
    onCancelar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(stringResource(R.string.comunidad_salir_juntos_titulo, nombre)) },
        text = {
            Text(
                text =
                    stringResource(R.string.comunidad_salir_juntos_ruta_texto) +
                        " " + stringResource(R.string.comunidad_salir_juntos_texto),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(
                    onClick = { onElegir(true) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag(ETIQUETA_GRUPO_JUNTOS_CON_RUTA),
                ) { Text(stringResource(R.string.comunidad_salir_juntos_con_ruta)) }
                TextButton(
                    onClick = { onElegir(false) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag(ETIQUETA_GRUPO_JUNTOS_SIN_RUTA),
                ) { Text(stringResource(R.string.comunidad_salir_juntos_sin_ruta)) }
                TextButton(onClick = onCancelar, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.comunidad_cancelar))
                }
            }
        },
    )
}
