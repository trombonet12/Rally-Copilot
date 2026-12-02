package app.trombito.rallycopilot.ui.copiloto

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.voz.VozCopiloto
import app.trombito.rallycopilot.ui.ajustes.EstadoDescargaVoz
import app.trombito.rallycopilot.ui.ajustes.EstadoVozDescarga
import app.trombito.rallycopilot.ui.comun.BotonIcono
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.PoseMascota
import app.trombito.rallycopilot.ui.comun.TrombitoAnimado
import app.trombito.rallycopilot.ui.theme.Espacio

const val ETIQUETA_VOZ_DIALOGO = "copiloto-voz-dialogo"
const val ETIQUETA_VOZ_ELEGIR = "copiloto-voz-elegir"
const val ETIQUETA_VOZ_OPCION_PREFIJO = "copiloto-voz-opcion-"
const val ETIQUETA_VOZ_PROBAR_PREFIJO = "copiloto-voz-probar-"
const val ETIQUETA_VOZ_MASCOTA = "copiloto-voz-mascota"

private val ALTO_MINIMO_TACTIL = 48.dp
private val ALTO_FILA = 56.dp
private val LADO_MASCOTA_DIALOGO = 72.dp

/**
 * Diálogo del primer uso: «Elige la voz del copiloto», con Trombito saludando arriba. Cada voz se puede probar con
 * ▶ antes de elegirla. No se cierra tocando fuera ni sin elegir: solo «Elegir» guarda la voz y atrás
 * ([onPosponer]) lo deja para la próxima apertura. Sharvard no va en el APK: al marcarla se lanza su descarga
 * ([onDescargar]) y debajo se ve el mismo estado que en Ajustes ([sharvard]: tamaño y «Descargar», progreso o
 * «lista»); mientras no esté, su ▶ pide descargarla en vez de sonar con Dave.
 */
@Composable
@Suppress("LongParameterList") // las dos acciones del primer uso, el estado de Sharvard y su descarga
fun DialogoVozCopiloto(
    onElegir: (VozCopiloto) -> Unit,
    onProbar: (VozCopiloto) -> Unit,
    onPosponer: () -> Unit,
    modifier: Modifier = Modifier,
    sharvard: EstadoVozDescarga = EstadoVozDescarga(),
    onDescargar: (VozCopiloto) -> Unit = {},
) {
    var elegida by remember { mutableStateOf(VozCopiloto.entries.first()) }
    AlertDialog(
        onDismissRequest = onPosponer,
        properties = DialogProperties(dismissOnClickOutside = false),
        modifier = modifier.testTag(ETIQUETA_VOZ_DIALOGO),
        icon = {
            TrombitoAnimado(
                pose = PoseMascota.SALUDANDO,
                modifier = Modifier.testTag(ETIQUETA_VOZ_MASCOTA),
                lado = LADO_MASCOTA_DIALOGO,
            )
        },
        title = { Text(stringResource(R.string.copiloto_voz_dialogo_titulo)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Espacio.s),
            ) {
                Text(
                    text = stringResource(R.string.copiloto_voz_dialogo_texto),
                    style = MaterialTheme.typography.bodyMedium,
                )
                VozCopiloto.entries.forEach { voz ->
                    val descarga = sharvard.takeIf { voz == VozCopiloto.SHARVARD }
                    FilaVozCopiloto(
                        voz = voz,
                        seleccionada = voz == elegida,
                        onElegir = {
                            elegida = voz
                            if (descarga != null && !descarga.instalada && !descarga.descargando) onDescargar(voz)
                        },
                        onProbar = { onProbar(voz) },
                        descarga = descarga,
                        onDescargar = { onDescargar(voz) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onElegir(elegida) },
                modifier = Modifier.heightIn(min = ALTO_MINIMO_TACTIL).testTag(ETIQUETA_VOZ_ELEGIR),
            ) { Text(stringResource(R.string.copiloto_voz_elegir)) }
        },
    )
}

/**
 * Una voz: radio con su nombre («Dave», «Sharvard») y, aparte, el botón ▶ que la prueba. Probar no la elige. Si es una
 * voz que se descarga ([descarga] no es null) y aún no está, debajo va su estado (tamaño y «Descargar», progreso o
 * «lista») y el ▶ pide descargarla primero en vez de sonar.
 */
@Composable
@Suppress("LongParameterList") // la fila lleva su nombre, la selección, las dos acciones y la descarga opcional
fun FilaVozCopiloto(
    voz: VozCopiloto,
    seleccionada: Boolean,
    onElegir: () -> Unit,
    onProbar: () -> Unit,
    modifier: Modifier = Modifier,
    descarga: EstadoVozDescarga? = null,
    onDescargar: () -> Unit = {},
) {
    val nombre = stringResource(voz.nombre())
    val clave = voz.name.lowercase()
    val sinInstalar = descarga != null && !descarga.instalada
    var probarSinVoz by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier =
                    Modifier
                        .weight(1f)
                        .testTag(ETIQUETA_VOZ_OPCION_PREFIJO + clave)
                        .heightIn(min = ALTO_FILA)
                        .selectable(selected = seleccionada, role = Role.RadioButton, onClick = onElegir)
                        .padding(horizontal = Espacio.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Espacio.m),
            ) {
                RadioButton(selected = seleccionada, onClick = null)
                Text(text = nombre, style = MaterialTheme.typography.titleMedium)
            }
            BotonIcono(
                descripcion = stringResource(R.string.copiloto_voz_probar, nombre),
                onClick = { if (sinInstalar) probarSinVoz = true else onProbar() },
                modifier = Modifier.testTag(ETIQUETA_VOZ_PROBAR_PREFIJO + clave),
            ) { Icon(Iconos.Empezar, contentDescription = null) }
        }
        if (descarga != null) {
            EstadoDescargaVoz(
                descarga = descarga,
                clave = clave,
                avisarDeProbar = probarSinVoz && sinInstalar,
                onDescargar = onDescargar,
            )
        }
    }
}
