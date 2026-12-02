package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.comunidad.Identidad
import app.trombito.rallycopilot.motor.comunidad.PaletaMiembros
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.PantallaWrc
import app.trombito.rallycopilot.ui.comun.PoseMascota
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.TrombitoAnimado
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Titulo

const val ETIQUETA_NORMAS_LISTA = "comunidad-normas"
const val ETIQUETA_NORMAS_ACEPTAR = "comunidad-normas-aceptar"
const val ETIQUETA_IDENTIDAD = "comunidad-identidad"
const val ETIQUETA_IDENTIDAD_CAMPO = "comunidad-identidad-campo"
const val ETIQUETA_IDENTIDAD_EMPEZAR = "comunidad-identidad-empezar"
const val ETIQUETA_IDENTIDAD_FALLO = "comunidad-identidad-fallo"
const val ETIQUETA_COLOR_PREFIJO = "comunidad-color-"

private val LADO_COLOR = 48.dp
private val GROSOR_SELECCION = 3.dp
private val ICONO_NORMA = 28.dp
private const val COLORES_POR_FILA = 4

/** Callbacks de las normas y la identidad. */
class AccionesNormas(
    val onVolver: () -> Unit = {},
    val onAceptarNormas: () -> Unit = {},
    val onSeudonimo: (String) -> Unit = {},
    val onColor: (Int) -> Unit = {},
    val onEmpezar: () -> Unit = {},
)

/**
 * Pantalla única al activar la comunidad: primero las normas (tráfico, qué se comparte, con quién y dónde se queda) y,
 * al aceptarlas, el seudónimo (1–20) y el color de la paleta de miembros.
 */
@Composable
fun NormasScreen(
    estado: NormasUiState,
    acciones: AccionesNormas,
    modifier: Modifier = Modifier,
) {
    PantallaWrc(
        titulo = stringResource(R.string.comunidad_normas_titulo),
        onVolver = acciones.onVolver,
        modifier = modifier,
    ) {
        when (estado.paso) {
            PasoNormas.NORMAS -> PasoDeNormas(acciones.onAceptarNormas)
            PasoNormas.IDENTIDAD -> PasoDeIdentidad(estado, acciones)
        }
    }
}

@Composable
private fun BotonPrincipal(
    texto: String,
    etiqueta: String,
    onClick: () -> Unit,
    habilitado: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = habilitado,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Espacio.l, vertical = Espacio.m)
                .heightIn(min = Medidas.accionPrincipal)
                .testTag(etiqueta),
    ) {
        Text(text = texto, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun PasoDeNormas(onAceptar: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Espacio.l)
                    .testTag(ETIQUETA_NORMAS_LISTA),
            verticalArrangement = Arrangement.spacedBy(Espacio.m),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TrombitoAnimado(PoseMascota.SALUDANDO)
            Text(
                text = stringResource(R.string.comunidad_normas_cabecera),
                style = Titulo,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() },
            )
            FilaNorma(
                Iconos.Velocimetro,
                R.string.comunidad_norma_trafico_titulo,
                R.string.comunidad_norma_trafico,
            )
            FilaNorma(
                Iconos.Cronometro,
                R.string.comunidad_norma_datos_titulo,
                R.string.comunidad_norma_datos,
            )
            FilaNorma(
                IconosComunidad.Grupo,
                R.string.comunidad_norma_quien_titulo,
                R.string.comunidad_norma_quien,
            )
            FilaNorma(
                IconosComunidad.Candado,
                R.string.comunidad_norma_movil_titulo,
                R.string.comunidad_norma_movil,
            )
        }
        BotonPrincipal(stringResource(R.string.comunidad_normas_aceptar), ETIQUETA_NORMAS_ACEPTAR, onAceptar)
    }
}

@Composable
private fun FilaNorma(
    icono: ImageVector,
    titulo: Int,
    texto: Int,
) {
    TarjetaWrc(Modifier.fillMaxWidth(), acentoRojo = true) {
        Row(horizontalArrangement = Arrangement.spacedBy(Espacio.m)) {
            Icon(
                imageVector = icono,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(ICONO_NORMA),
            )
            Column(verticalArrangement = Arrangement.spacedBy(Espacio.xs)) {
                Text(
                    text = stringResource(titulo),
                    style = Cuerpo.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(text = stringResource(texto), style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PasoDeIdentidad(
    estado: NormasUiState,
    acciones: AccionesNormas,
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Espacio.l)
                    .testTag(ETIQUETA_IDENTIDAD),
            verticalArrangement = Arrangement.spacedBy(Espacio.m),
        ) {
            Text(
                text = stringResource(R.string.comunidad_identidad_titulo),
                style = Titulo,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.comunidad_identidad_ayuda),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = estado.seudonimo,
                onValueChange = acciones.onSeudonimo,
                singleLine = true,
                label = { Text(stringResource(R.string.comunidad_identidad_campo)) },
                supportingText = {
                    Text(
                        stringResource(
                            R.string.comunidad_identidad_contador,
                            estado.seudonimo.codePointCount(0, estado.seudonimo.length),
                            Identidad.MAX_SEUDONIMO,
                        ),
                    )
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().testTag(ETIQUETA_IDENTIDAD_CAMPO),
            )
            Text(
                text = stringResource(R.string.comunidad_identidad_color),
                style = Cuerpo.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            SelectorColor(estado.color, acciones.onColor)
            PrevistaMiembro(estado)
            if (estado.fallo) {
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
        BotonPrincipal(
            texto = stringResource(R.string.comunidad_identidad_empezar),
            etiqueta = ETIQUETA_IDENTIDAD_EMPEZAR,
            onClick = acciones.onEmpezar,
            habilitado = estado.puedeEmpezar,
        )
    }
}

/** Cómo saldrás en el grupo: tu flecha del color elegido y el seudónimo (o «Piloto» mientras esté vacío). */
@Composable
private fun PrevistaMiembro(estado: NormasUiState) {
    val nombre = estado.seudonimoFinal
    TarjetaWrc(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espacio.m),
            modifier = Modifier.semantics(mergeDescendants = true) {},
        ) {
            FlechaMiembro(estado.color)
            Text(
                text = stringResource(R.string.comunidad_identidad_previa, nombre),
                style = Cuerpo,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** Los 8 colores de la paleta de miembros en círculos de 48 dp, en dos filas; el elegido lleva aro y una marca. */
@Composable
fun SelectorColor(
    seleccionado: Int,
    onSeleccion: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val nombres = stringArrayResource(R.array.comunidad_colores)
    Column(
        modifier = modifier.selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        PaletaMiembros.colores.chunked(COLORES_POR_FILA).forEachIndexed { fila, grupo ->
            Row(horizontalArrangement = Arrangement.spacedBy(Espacio.m)) {
                grupo.forEachIndexed { columna, color ->
                    val indice = fila * COLORES_POR_FILA + columna
                    CirculoColor(
                        color = color,
                        nombre = nombres.getOrElse(indice) { "" },
                        elegido = color == seleccionado,
                        etiqueta = ETIQUETA_COLOR_PREFIJO + indice,
                        onClick = { onSeleccion(color) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CirculoColor(
    color: Int,
    nombre: String,
    elegido: Boolean,
    etiqueta: String,
    onClick: () -> Unit,
) {
    val aro = if (elegido) BorderStroke(GROSOR_SELECCION, MaterialTheme.colorScheme.onSurface) else null
    Box(
        modifier =
            Modifier
                .size(LADO_COLOR)
                .clip(CircleShape)
                .background(Color(color))
                .then(if (aro != null) Modifier.border(aro, CircleShape) else Modifier)
                .selectable(selected = elegido, role = Role.RadioButton, onClick = onClick)
                .semantics { contentDescription = nombre }
                .testTag(etiqueta),
        contentAlignment = Alignment.Center,
    ) {
        if (elegido) {
            Icon(
                imageVector = Iconos.Hecho,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(Medidas.iconoLista),
            )
        }
    }
}
