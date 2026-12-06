package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.ResumenGrupo
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Espacio

const val ETIQUETA_GRUPO_REGENERAR_CONFIRMAR = "comunidad-grupo-regenerar-confirmar"
const val ETIQUETA_GRUPO_REGENERAR_ELEGIR_PREFIJO = "comunidad-grupo-regenerar-elegir-"
const val ETIQUETA_GRUPO_BLOQUEAR_CONFIRMAR = "comunidad-grupo-bloquear-confirmar"

/** El diálogo abierto en la pantalla de un grupo (solo hay uno a la vez). */
internal enum class DialogoGrupo { INVITAR, SALIR_JUNTOS, TERMINAR_SESION, SALIR, REGENERAR, BLOQUEAR }

/**
 * Los diálogos de la pantalla de un grupo: el que toque según [dialogo] (null = ninguno); [alCerrar] lo cierra.
 * [autorElegido] es el miembro del diálogo de bloqueo. El aviso de «invitación regenerada» sale del estado.
 */
@Composable
@Suppress("LongParameterList") // el grupo, su estado, las acciones y el diálogo abierto con el miembro elegido
internal fun DialogosDelGrupo(
    resumen: ResumenGrupo,
    estado: GrupoUiState,
    acciones: AccionesGrupo,
    dialogo: DialogoGrupo?,
    autorElegido: String?,
    alCerrar: () -> Unit,
) {
    estado.regenerado?.let { DialogoRegenerado(it, acciones) }
    val nombre = resumen.grupo.nombre
    when (dialogo) {
        DialogoGrupo.INVITAR -> {
            val enlace = resumen.grupo.invitacion.enlace()
            DialogoInvitar(
                nombre = nombre,
                enlace = enlace,
                onCompartir = { acciones.onCompartirEnlace(nombre, enlace) },
                onCerrar = alCerrar,
            )
        }

        DialogoGrupo.SALIR_JUNTOS -> {
            DialogoSalirJuntos(
                nombre = nombre,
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
            DialogoSalirDelGrupo(nombre, acciones.onSalir, alCerrar)
        }

        DialogoGrupo.REGENERAR -> {
            DialogoRegenerarDelGrupo(resumen, estado, acciones, alCerrar)
        }

        DialogoGrupo.BLOQUEAR -> {
            DialogoBloquearDelGrupo(resumen, autorElegido, acciones, alCerrar)
        }

        null -> {
            Unit
        }
    }
}

/** «Regenerar invitación»: los candidatos son todos menos tú y los bloqueados. */
@Composable
private fun DialogoRegenerarDelGrupo(
    resumen: ResumenGrupo,
    estado: GrupoUiState,
    acciones: AccionesGrupo,
    alCerrar: () -> Unit,
) {
    val candidatos = resumen.grupo.miembros.filter { it.autor != estado.yoAutor && it.autor !in estado.bloqueados }
    DialogoRegenerar(
        nombre = resumen.grupo.nombre,
        candidatos = candidatos,
        onConfirmar = { elegidos ->
            alCerrar()
            acciones.onRegenerar(elegidos)
        },
        onCancelar = alCerrar,
    )
}

/** «¿Bloquear a X?»; si el miembro elegido ya no está en el grupo, el diálogo se cierra solo. */
@Composable
private fun DialogoBloquearDelGrupo(
    resumen: ResumenGrupo,
    autorElegido: String?,
    acciones: AccionesGrupo,
    alCerrar: () -> Unit,
) {
    val miembro = resumen.grupo.miembros.firstOrNull { it.autor == autorElegido }
    if (miembro == null) {
        LaunchedEffect(Unit) { alCerrar() }
    } else {
        DialogoBloquear(
            nombre = miembro.seudonimo,
            onConfirmar = {
                alCerrar()
                acciones.onBloquear(miembro.autor)
            },
            onCancelar = alCerrar,
        )
    }
}

/** El grupo nuevo ya existe: su QR y su enlace (con el aviso de a quién dársela) y la salida hacia él. */
@Composable
private fun DialogoRegenerado(
    regenerado: GrupoRegenerado,
    acciones: AccionesGrupo,
) {
    val grupo = regenerado.grupo
    val nota =
        if (regenerado.invitar.isEmpty()) {
            stringResource(R.string.comunidad_regenerado_sin_elegidos)
        } else {
            stringResource(R.string.comunidad_regenerado_nota, regenerado.invitar.joinToString(", "))
        }
    DialogoInvitar(
        nombre = grupo.nombre,
        enlace = grupo.invitacion.enlace(),
        onCompartir = { acciones.onCompartirEnlace(grupo.nombre, grupo.invitacion.enlace()) },
        onCerrar = {
            acciones.onCerrarRegenerado()
            acciones.onAbrirGrupo(grupo.id)
        },
        nota = nota,
        textoCerrar = stringResource(R.string.comunidad_regenerado_ir),
    )
}

/**
 * «Regenerar invitación»: explica qué pasa y deja elegir a quién se le dará la invitación nueva (todos menos tú y los
 * bloqueados, de entrada). Crea un grupo nuevo con el mismo nombre; el viejo no cambia.
 */
@Composable
private fun DialogoRegenerar(
    nombre: String,
    candidatos: List<Miembro>,
    onConfirmar: (Set<String>) -> Unit,
    onCancelar: () -> Unit,
) {
    var elegidos by rememberSaveable { mutableStateOf(candidatos.map { it.autor }.toSet()) }
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(stringResource(R.string.comunidad_regenerar_titulo, nombre)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.comunidad_regenerar_texto),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (candidatos.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.comunidad_regenerar_elegir),
                        style = Ayuda,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Espacio.m),
                    )
                }
                candidatos.forEach { m ->
                    val marcado = m.autor in elegidos
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag(ETIQUETA_GRUPO_REGENERAR_ELEGIR_PREFIJO + m.autor)
                                .toggleable(
                                    value = marcado,
                                    role = Role.Checkbox,
                                    onValueChange = { elegidos = if (it) elegidos + m.autor else elegidos - m.autor },
                                ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Espacio.m),
                    ) {
                        Checkbox(checked = marcado, onCheckedChange = null)
                        FlechaMiembro(m.color)
                        Text(m.seudonimo, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirmar(elegidos) },
                modifier = Modifier.heightIn(min = 48.dp).testTag(ETIQUETA_GRUPO_REGENERAR_CONFIRMAR),
            ) { Text(stringResource(R.string.comunidad_regenerar_confirmar)) }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) { Text(stringResource(R.string.comunidad_cancelar)) }
        },
    )
}

/** «¿Bloquear a X?»: explica que solo vale en este móvil y que se puede deshacer. */
@Composable
private fun DialogoBloquear(
    nombre: String,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(stringResource(R.string.comunidad_bloquear_titulo, nombre)) },
        text = { Text(stringResource(R.string.comunidad_bloquear_texto)) },
        confirmButton = {
            TextButton(onClick = onConfirmar, modifier = Modifier.testTag(ETIQUETA_GRUPO_BLOQUEAR_CONFIRMAR)) {
                Text(stringResource(R.string.comunidad_bloquear))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) { Text(stringResource(R.string.comunidad_cancelar)) }
        },
    )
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
