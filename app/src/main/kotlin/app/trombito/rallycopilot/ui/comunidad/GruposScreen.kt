package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.comunidad.Grupo
import app.trombito.rallycopilot.motor.comunidad.Invitacion
import app.trombito.rallycopilot.ui.comun.BotonIcono
import app.trombito.rallycopilot.ui.comun.EstadoVacioWrc
import app.trombito.rallycopilot.ui.comun.FilaWrc
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.ListaEsqueletoWrc
import app.trombito.rallycopilot.ui.comun.PantallaWrc
import app.trombito.rallycopilot.ui.comun.PoseMascota
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.TrombitoAnimado
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas

const val ETIQUETA_GRUPOS_CARGANDO = "comunidad-grupos-cargando"
const val ETIQUETA_GRUPOS_SIN_NORMAS = "comunidad-grupos-sin-normas"
const val ETIQUETA_GRUPOS_VACIO = "comunidad-grupos-vacio"
const val ETIQUETA_GRUPOS_LISTA = "comunidad-grupos-lista"
const val ETIQUETA_GRUPO_PREFIJO = "comunidad-grupo-"
const val ETIQUETA_GRUPOS_CREAR = "comunidad-grupos-crear"
const val ETIQUETA_GRUPOS_UNIRSE = "comunidad-grupos-unirse"
const val ETIQUETA_CREAR_CAMPO = "comunidad-crear-campo"
const val ETIQUETA_CREAR_CONFIRMAR = "comunidad-crear-confirmar"
const val ETIQUETA_CREAR_FALLO = "comunidad-crear-fallo"
const val ETIQUETA_UNIRSE_ESCANEAR = "comunidad-unirse-escanear"
const val ETIQUETA_UNIRSE_CAMPO = "comunidad-unirse-campo"
const val ETIQUETA_UNIRSE_CONTINUAR = "comunidad-unirse-continuar"

private val ICONO_BOTON = 20.dp

/** Callbacks de la lista de grupos. */
@Suppress("LongParameterList") // un callback por acción de la lista
class AccionesGrupos(
    val onVolver: () -> Unit = {},
    val onVerNormas: () -> Unit = {},
    val onAbrirGrupo: (String) -> Unit = {},
    val onCrear: (String) -> Unit = {},
    val onAbrirCrear: () -> Unit = {},
    val onAbrirUnirse: () -> Unit = {},
    val onCerrarDialogo: () -> Unit = {},
    val onEscanear: () -> Unit = {},
    val onPegarEnlace: (String) -> Unit = {},
    val onEditarIdentidad: () -> Unit = {},
    val identidad: AccionesIdentidad = AccionesIdentidad(),
)

/**
 * Los grupos de amigos: la lista (con tu seudónimo arriba), «Crear grupo» (nombre) y «Unirse» (escanear el QR o pegar
 * el enlace). Sin normas aceptadas, solo invita a leerlas; sin grupos, Trombito saluda y propone crear o unirse.
 */
@Composable
fun GruposScreen(
    estado: GruposUiState,
    acciones: AccionesGrupos,
    modifier: Modifier = Modifier,
) {
    PantallaWrc(
        titulo = stringResource(R.string.comunidad_grupos_titulo),
        onVolver = acciones.onVolver,
        modifier = modifier,
    ) {
        when {
            estado.cargando -> {
                Box(Modifier.weight(1f).fillMaxWidth().testTag(ETIQUETA_GRUPOS_CARGANDO)) {
                    ListaEsqueletoWrc(filas = 3)
                }
            }

            !estado.normasAceptadas -> {
                EstadoVacioWrc(
                    icono = IconosComunidad.Grupo,
                    titulo = stringResource(R.string.comunidad_grupos_sin_normas_titulo),
                    texto = stringResource(R.string.comunidad_grupos_sin_normas_texto),
                    etiqueta = ETIQUETA_GRUPOS_SIN_NORMAS,
                    etiquetaAccion = stringResource(R.string.comunidad_grupos_ver_normas),
                    onAccion = acciones.onVerNormas,
                    modifier = Modifier.weight(1f),
                )
            }

            else -> {
                ContenidoGrupos(estado, acciones)
            }
        }
    }
    when (estado.dialogo) {
        DialogoGrupos.NINGUNO -> {
            Unit
        }

        DialogoGrupos.CREAR -> {
            DialogoCrearGrupo(
                fallo = estado.falloAlCrear,
                ocupado = estado.creando,
                onCrear = acciones.onCrear,
                onCancelar = acciones.onCerrarDialogo,
            )
        }

        DialogoGrupos.UNIRSE -> {
            DialogoUnirse(
                onEscanear = acciones.onEscanear,
                onPegar = acciones.onPegarEnlace,
                onCancelar = acciones.onCerrarDialogo,
            )
        }

        DialogoGrupos.IDENTIDAD -> {
            DialogoIdentidad(estado, acciones.identidad)
        }
    }
}

@Composable
private fun ColumnScope.ContenidoGrupos(
    estado: GruposUiState,
    acciones: AccionesGrupos,
) {
    if (estado.grupos.isEmpty()) {
        EstadoVacioWrc(
            icono = IconosComunidad.Grupo,
            titulo = stringResource(R.string.comunidad_grupos_vacio_titulo),
            texto = stringResource(R.string.comunidad_grupos_vacio_texto),
            etiqueta = ETIQUETA_GRUPOS_VACIO,
            ilustracion = { TrombitoAnimado(PoseMascota.SALUDANDO) },
            modifier = Modifier.weight(1f),
        )
    } else {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().testTag(ETIQUETA_GRUPOS_LISTA),
            contentPadding = PaddingValues(Espacio.l),
            verticalArrangement = Arrangement.spacedBy(Espacio.m),
        ) {
            estado.yo?.let { yo ->
                item(key = "yo") {
                    TarjetaWrc(Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Espacio.m),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Espacio.m),
                                modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {},
                            ) {
                                FlechaMiembro(yo.color)
                                Text(
                                    text = stringResource(R.string.comunidad_grupos_yo, yo.seudonimo),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            BotonIcono(
                                descripcion = stringResource(R.string.comunidad_grupos_identidad_editar),
                                onClick = acciones.onEditarIdentidad,
                                modifier = Modifier.testTag(ETIQUETA_IDENTIDAD_EDITAR),
                            ) {
                                Icon(Iconos.Editar, contentDescription = null, modifier = Modifier.size(ICONO_BOTON))
                            }
                        }
                    }
                }
            }
            items(estado.grupos, key = { it.id }) { grupo ->
                FilaGrupo(grupo) { acciones.onAbrirGrupo(grupo.id) }
            }
        }
    }
    BarraAcciones(acciones.onAbrirCrear, acciones.onAbrirUnirse)
}

@Composable
private fun FilaGrupo(
    grupo: Grupo,
    onClick: () -> Unit,
) {
    val miembros = pluralStringResource(R.plurals.comunidad_miembros, grupo.miembros.size, grupo.miembros.size)
    val descripcion = stringResource(R.string.comunidad_grupo_fila, grupo.nombre, miembros)
    FilaWrc(
        titulo = grupo.nombre,
        detalle = miembros,
        icono = IconosComunidad.Grupo,
        navega = true,
        onClick = onClick,
        modifier = Modifier.testTag(ETIQUETA_GRUPO_PREFIJO + grupo.id).semantics { contentDescription = descripcion },
    )
}

@Composable
private fun BarraAcciones(
    onCrear: () -> Unit,
    onUnirse: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Espacio.l, vertical = Espacio.m),
        horizontalArrangement = Arrangement.spacedBy(Espacio.m),
    ) {
        Button(
            onClick = onCrear,
            modifier = Modifier.weight(1f).heightIn(min = Medidas.accionPrincipal).testTag(ETIQUETA_GRUPOS_CREAR),
        ) {
            Icon(Iconos.Mas, contentDescription = null, modifier = Modifier.size(ICONO_BOTON))
            Text(
                text = stringResource(R.string.comunidad_crear),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(start = Espacio.s),
            )
        }
        OutlinedButton(
            onClick = onUnirse,
            modifier = Modifier.weight(1f).heightIn(min = Medidas.accionPrincipal).testTag(ETIQUETA_GRUPOS_UNIRSE),
        ) {
            Icon(IconosComunidad.Qr, contentDescription = null, modifier = Modifier.size(ICONO_BOTON))
            Text(
                text = stringResource(R.string.comunidad_unirse),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(start = Espacio.s),
            )
        }
    }
}

/** Pide el nombre del grupo (hasta 40 caracteres). Crear queda apagado mientras esté vacío o se esté creando. */
@Composable
private fun DialogoCrearGrupo(
    fallo: Boolean,
    ocupado: Boolean,
    onCrear: (String) -> Unit,
    onCancelar: () -> Unit,
) {
    var nombre by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(stringResource(R.string.comunidad_crear_titulo)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
                OutlinedTextField(
                    value = nombre,
                    onValueChange = { nombre = it.take(Invitacion.MAX_NOMBRE) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.comunidad_crear_campo)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth().testTag(ETIQUETA_CREAR_CAMPO),
                )
                if (fallo) {
                    Text(
                        text = stringResource(R.string.comunidad_crear_fallo),
                        style = Ayuda,
                        color = MaterialTheme.colorScheme.error,
                        modifier =
                            Modifier
                                .testTag(ETIQUETA_CREAR_FALLO)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCrear(nombre) },
                enabled = nombre.isNotBlank() && !ocupado,
                modifier = Modifier.testTag(ETIQUETA_CREAR_CONFIRMAR),
            ) { Text(stringResource(R.string.comunidad_crear_boton)) }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) { Text(stringResource(R.string.comunidad_cancelar)) }
        },
    )
}

/** «Unirse»: escanear el QR (cámara) o pegar el enlace de invitación. */
@Composable
private fun DialogoUnirse(
    onEscanear: () -> Unit,
    onPegar: (String) -> Unit,
    onCancelar: () -> Unit,
) {
    var enlace by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(stringResource(R.string.comunidad_unirse_titulo)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Espacio.m)) {
                Button(
                    onClick = onEscanear,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = Medidas.zonaTactil)
                            .testTag(ETIQUETA_UNIRSE_ESCANEAR),
                ) {
                    Icon(IconosComunidad.Camara, contentDescription = null, modifier = Modifier.size(ICONO_BOTON))
                    Text(
                        text = stringResource(R.string.comunidad_unirse_escanear),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = Espacio.s),
                    )
                }
                Text(
                    text = stringResource(R.string.comunidad_unirse_o_pegar),
                    style = Ayuda,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = enlace,
                    onValueChange = { enlace = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.comunidad_unirse_campo)) },
                    modifier = Modifier.fillMaxWidth().testTag(ETIQUETA_UNIRSE_CAMPO),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onPegar(enlace) },
                enabled = enlace.isNotBlank(),
                modifier = Modifier.testTag(ETIQUETA_UNIRSE_CONTINUAR),
            ) { Text(stringResource(R.string.comunidad_unirse_boton)) }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) { Text(stringResource(R.string.comunidad_cancelar)) }
        },
    )
}
