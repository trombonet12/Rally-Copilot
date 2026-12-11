package app.trombito.rallycopilot.ui.ajustes

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.repeticion.RADIO_ZONA_MAX_M
import app.trombito.rallycopilot.domain.repeticion.RADIO_ZONA_MIN_M
import app.trombito.rallycopilot.domain.repeticion.ZonaPrivadaGuardada
import app.trombito.rallycopilot.ui.comun.ChipIconoWrc
import app.trombito.rallycopilot.ui.comun.EstadoVacioWrc
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.PantallaWrc
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.repeticion.IconosRepeticion
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas
import kotlin.math.roundToInt

const val ETIQUETA_ZONAS_LISTA = "zonas-lista"
const val ETIQUETA_ZONAS_VACIO = "zonas-vacio"
const val ETIQUETA_ZONAS_ANADIR = "zonas-anadir"
const val ETIQUETA_ZONAS_SUGERENCIA_PREFIJO = "zonas-sugerencia-"
const val ETIQUETA_ZONA_PREFIJO = "zona-"
const val ETIQUETA_ZONA_EDITAR_PREFIJO = "zona-editar-"
const val ETIQUETA_ZONA_BORRAR_PREFIJO = "zona-borrar-"
const val ETIQUETA_ZONAS_DIALOGO_NOMBRE = "zonas-dialogo-nombre"
const val ETIQUETA_ZONAS_DIALOGO_LATITUD = "zonas-dialogo-latitud"
const val ETIQUETA_ZONAS_DIALOGO_LONGITUD = "zonas-dialogo-longitud"
const val ETIQUETA_ZONAS_DIALOGO_RADIO = "zonas-dialogo-radio"
const val ETIQUETA_ZONAS_DIALOGO_GUARDAR = "zonas-dialogo-guardar"
const val ETIQUETA_ZONAS_DIALOGO_CANCELAR = "zonas-dialogo-cancelar"
const val ETIQUETA_ZONAS_DIALOGO_ERROR = "zonas-dialogo-error"

private const val PASO_RADIO_M = 100
private const val DECIMALES_COORDENADA = 5

/**
 * Ajustes > Zonas privadas: la lista de círculos (nombre, centro y radio) que no salen en los vídeos de repetición,
 * con «Añadir zona». Casa y trabajo se ofrecen como sugerencia si están fijados, pero no se activan solos: hasta
 * guardar la zona no se oculta nada. [onGuardar] devuelve el error de validación o null si guardó.
 */
@Composable
@Suppress("LongMethod") // la lista, las sugerencias, «Añadir» y el formulario de una pantalla
fun ZonasPrivadasScreen(
    estado: ZonasPrivadasUiState,
    onVolver: () -> Unit,
    onGuardar: (BorradorZona) -> ErrorZona?,
    onBorrar: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dialogo by remember { mutableStateOf<BorradorZona?>(null) }
    PantallaWrc(titulo = stringResource(R.string.zonas_titulo), onVolver = onVolver, modifier = modifier) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().testTag(ETIQUETA_ZONAS_LISTA),
            contentPadding = PaddingValues(Espacio.l),
            verticalArrangement = Arrangement.spacedBy(Espacio.m),
        ) {
            item(key = "ayuda") {
                Text(
                    text = stringResource(R.string.zonas_ayuda),
                    style = Ayuda,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (estado.sugerencias.isNotEmpty()) {
                item(key = "sugerencias") {
                    Sugerencias(estado.sugerencias) { sugerencia, nombre -> dialogo = borradorDe(sugerencia, nombre) }
                }
            }
            if (estado.zonas.isEmpty()) {
                item(key = "vacio") {
                    EstadoVacioWrc(
                        icono = IconosRepeticion.Candado,
                        titulo = stringResource(R.string.zonas_vacio_titulo),
                        texto = stringResource(R.string.zonas_vacio_texto),
                        etiqueta = ETIQUETA_ZONAS_VACIO,
                        mascota = false,
                    )
                }
            }
            items(estado.zonas, key = { it.id }) { zona ->
                FilaZona(zona, onEditar = { dialogo = borradorDe(zona) }, onBorrar = { onBorrar(zona.id) })
            }
        }
        Button(
            onClick = { dialogo = BorradorZona() },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Espacio.l, vertical = Espacio.s)
                    .heightIn(min = Medidas.accionPrincipal)
                    .testTag(ETIQUETA_ZONAS_ANADIR),
        ) {
            Icon(Iconos.AnadirLugar, contentDescription = null)
            Text(
                text = stringResource(R.string.zonas_anadir),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = Espacio.s),
            )
        }
    }
    dialogo?.let { borrador ->
        DialogoZona(
            inicial = borrador,
            editando = estado.zonas.any { it.id == borrador.id },
            onGuardar = onGuardar,
            onCerrar = { dialogo = null },
        )
    }
}

private fun borradorDe(
    sugerencia: SugerenciaZona,
    nombre: String,
) = BorradorZona(
    id = sugerencia.tipo.idZona,
    nombre = nombre,
    latitud = FormatoEs.decimal(sugerencia.punto.lat, DECIMALES_COORDENADA),
    longitud = FormatoEs.decimal(sugerencia.punto.lon, DECIMALES_COORDENADA),
)

private fun borradorDe(zona: ZonaPrivadaGuardada) =
    BorradorZona(
        id = zona.id,
        nombre = zona.nombre,
        latitud = FormatoEs.decimal(zona.lat, DECIMALES_COORDENADA),
        longitud = FormatoEs.decimal(zona.lon, DECIMALES_COORDENADA),
        radioM = zona.radioM,
    )

@Composable
private fun Sugerencias(
    sugerencias: List<SugerenciaZona>,
    onElegir: (SugerenciaZona, String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Espacio.xs)) {
        Text(
            text = stringResource(R.string.zonas_sugerencias),
            style = Ayuda,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Espacio.s)) {
            sugerencias.forEach { sugerencia ->
                val casa = sugerencia.tipo == TipoSugerencia.CASA
                val nombre = stringResource(if (casa) R.string.zonas_sugerir_casa else R.string.zonas_sugerir_trabajo)
                ChipIconoWrc(
                    icono = if (casa) Iconos.Casa else Iconos.Trabajo,
                    texto = nombre,
                    onClick = { onElegir(sugerencia, nombre) },
                    modifier = Modifier.testTag(ETIQUETA_ZONAS_SUGERENCIA_PREFIJO + sugerencia.tipo.idZona),
                )
            }
        }
    }
}

@Composable
private fun FilaZona(
    zona: ZonaPrivadaGuardada,
    onEditar: () -> Unit,
    onBorrar: () -> Unit,
) {
    val detalle =
        stringResource(
            R.string.zonas_fila_detalle,
            zona.radioM,
            FormatoEs.decimal(zona.lat, 3),
            FormatoEs.decimal(zona.lon, 3),
        )
    TarjetaWrc(modifier = Modifier.fillMaxWidth().testTag(ETIQUETA_ZONA_PREFIJO + zona.id), relleno = Espacio.m) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espacio.m)) {
            Icon(IconosRepeticion.Candado, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(zona.nombre, style = Cuerpo, color = MaterialTheme.colorScheme.onSurface)
                Text(detalle, style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            IconButton(
                onClick = onEditar,
                modifier = Modifier.size(Medidas.zonaTactil).testTag(ETIQUETA_ZONA_EDITAR_PREFIJO + zona.id),
            ) {
                Icon(
                    Iconos.Editar,
                    contentDescription = stringResource(R.string.zonas_editar, zona.nombre),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(
                onClick = onBorrar,
                modifier = Modifier.size(Medidas.zonaTactil).testTag(ETIQUETA_ZONA_BORRAR_PREFIJO + zona.id),
            ) {
                Icon(
                    Iconos.Borrar,
                    contentDescription = stringResource(R.string.zonas_borrar, zona.nombre),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** Formulario de una zona: nombre, coordenadas del centro y radio de 200 a 1 000 m. */
@Composable
@Suppress("LongMethod") // los cuatro campos del formulario y sus botones
private fun DialogoZona(
    inicial: BorradorZona,
    editando: Boolean,
    onGuardar: (BorradorZona) -> ErrorZona?,
    onCerrar: () -> Unit,
) {
    var borrador by remember { mutableStateOf(inicial) }
    var error by remember { mutableStateOf<ErrorZona?>(null) }
    val titulo = if (editando) R.string.zonas_editar_titulo else R.string.zonas_nueva_titulo
    val textoError =
        when (error) {
            ErrorZona.NOMBRE -> stringResource(R.string.zonas_error_nombre)
            ErrorZona.COORDENADAS -> stringResource(R.string.zonas_error_coordenadas)
            null -> null
        }
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text(stringResource(titulo)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
                val texto = KeyboardType.Text
                val decimal = KeyboardType.Decimal
                CampoTexto(R.string.zonas_campo_nombre, borrador.nombre, ETIQUETA_ZONAS_DIALOGO_NOMBRE, texto) {
                    borrador = borrador.copy(nombre = it)
                }
                CampoTexto(R.string.zonas_campo_latitud, borrador.latitud, ETIQUETA_ZONAS_DIALOGO_LATITUD, decimal) {
                    borrador = borrador.copy(latitud = it)
                }
                CampoTexto(R.string.zonas_campo_longitud, borrador.longitud, ETIQUETA_ZONAS_DIALOGO_LONGITUD, decimal) {
                    borrador = borrador.copy(longitud = it)
                }
                SelectorRadio(borrador.radioM) { borrador = borrador.copy(radioM = it) }
                if (textoError != null) {
                    Text(
                        text = textoError,
                        style = Ayuda,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag(ETIQUETA_ZONAS_DIALOGO_ERROR),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    error = onGuardar(borrador)
                    if (error == null) onCerrar()
                },
                modifier =
                    Modifier
                        .defaultMinSize(minHeight = Medidas.zonaTactil)
                        .testTag(ETIQUETA_ZONAS_DIALOGO_GUARDAR),
            ) { Text(stringResource(R.string.zonas_guardar)) }
        },
        dismissButton = {
            TextButton(
                onClick = onCerrar,
                modifier =
                    Modifier
                        .defaultMinSize(minHeight = Medidas.zonaTactil)
                        .testTag(ETIQUETA_ZONAS_DIALOGO_CANCELAR),
            ) { Text(stringResource(R.string.zonas_cancelar)) }
        },
    )
}

@Composable
private fun CampoTexto(
    @StringRes etiqueta: Int,
    valor: String,
    testTag: String,
    teclado: KeyboardType,
    onCambio: (String) -> Unit,
) {
    OutlinedTextField(
        value = valor,
        onValueChange = onCambio,
        label = { Text(stringResource(etiqueta)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = teclado),
        modifier = Modifier.fillMaxWidth().testTag(testTag),
    )
}

@Composable
private fun SelectorRadio(
    radioM: Int,
    onRadio: (Int) -> Unit,
) {
    val texto = stringResource(R.string.zonas_radio, radioM)
    Column {
        Text(texto, style = Ayuda, color = MaterialTheme.colorScheme.onSurface)
        Slider(
            value = radioM.toFloat(),
            onValueChange = { onRadio((it / PASO_RADIO_M).roundToInt() * PASO_RADIO_M) },
            valueRange = RADIO_ZONA_MIN_M.toFloat()..RADIO_ZONA_MAX_M.toFloat(),
            steps = (RADIO_ZONA_MAX_M - RADIO_ZONA_MIN_M) / PASO_RADIO_M - 1,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = Medidas.zonaTactil)
                    .testTag(ETIQUETA_ZONAS_DIALOGO_RADIO)
                    .semantics {
                        contentDescription = texto
                        stateDescription = texto
                    },
        )
    }
}
