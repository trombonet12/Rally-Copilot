package app.trombito.rallycopilot.ui.mapasoffline

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.region.EstadoRegion
import app.trombito.rallycopilot.motor.region.CapaRegion
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas

private const val PORCIENTO = 100

/** Descargando: el progreso de cada capa (mapas y vías, relieve, satélite) y «Cancelar descarga». */
@Composable
internal fun ProgresoDeRegion(
    region: EstadoRegion,
    acciones: AccionesMapasOffline,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
        val capas = region.capas
        if (capas.datos == null && capas.relieve == null) {
            ProgresoGeneral(region)
        }
        capas.datos?.let { FilaProgresoCapa("datos", stringResource(R.string.regiones_hoja_datos), it, false) }
        capas.relieve?.let { FilaProgresoCapa("relieve", stringResource(R.string.regiones_hoja_relieve), it, false) }
        capas.satelite?.let {
            FilaProgresoCapa("satelite", stringResource(R.string.regiones_capa_satelite), it, capas.sateliteEsperando)
        }
        OutlinedButton(
            onClick = { acciones.onCancelarRegion(region.id) },
            modifier = Modifier.fillMaxWidth().heightIn(min = Medidas.zonaTactil).testTag(ETIQUETA_REGION_CANCELAR),
        ) { Text(stringResource(R.string.regiones_cancelar_descarga)) }
    }
}

/** La barra de la descarga de los packs cuando no hay desglose por capa: porcentaje o barra sin fin. */
@Composable
private fun ProgresoGeneral(region: EstadoRegion) {
    val progreso = region.progreso
    val porcentaje = region.porcentajeProgreso()
    val barra = Modifier.fillMaxWidth().testTag(ETIQUETA_REGION_PROGRESO)
    if (progreso == null || porcentaje == null) {
        if (region.descargando) LinearProgressIndicator(barra)
    } else {
        val estado = stringResource(R.string.regiones_hoja_progreso, porcentaje)
        LinearProgressIndicator(
            progress = { progreso.coerceIn(0f, 1f) },
            modifier = barra.semantics { stateDescription = estado },
        )
        Text(estado, style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun EstadoRegion.porcentajeProgreso(): Int? = progreso?.let { (it.coerceIn(0f, 1f) * PORCIENTO).toInt() }

@Composable
private fun FilaProgresoCapa(
    clave: String,
    nombre: String,
    progreso: Float,
    esperando: Boolean,
) {
    val porcentaje = (progreso.coerceIn(0f, 1f) * PORCIENTO).toInt()
    val texto =
        if (esperando) {
            stringResource(R.string.regiones_progreso_capa_esperando, nombre)
        } else {
            stringResource(R.string.regiones_progreso_capa, nombre, porcentaje)
        }
    Column(
        Modifier.fillMaxWidth().testTag(ETIQUETA_CAPA_PROGRESO_PREFIJO + clave),
        verticalArrangement = Arrangement.spacedBy(Espacio.xs),
    ) {
        Text(texto, style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val descripcion = stringResource(R.string.regiones_hoja_progreso, porcentaje)
        if (esperando) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(
                progress = { progreso.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().semantics { stateDescription = descripcion },
            )
        }
    }
}

/**
 * Los diálogos de la hoja de capas: la confirmación de una descarga grande ([confirmando], con los [bytesExtra] de las
 * capas) y la de quitar una capa instalada ([capaAQuitar]).
 */
@Composable
@Suppress("LongParameterList") // los dos diálogos con sus tres respuestas cada uno
internal fun DialogosDeCapas(
    confirmando: Boolean,
    bytesExtra: Long,
    capaAQuitar: CapaRegion?,
    onConfirmar: () -> Unit,
    onNoConfirmar: () -> Unit,
    onQuitar: (CapaRegion) -> Unit,
    onNoQuitar: () -> Unit,
) {
    if (confirmando) DialogoDescargaGrande(bytesExtra, onConfirmar, onNoConfirmar)
    if (capaAQuitar != null) DialogoQuitarCapa(capaAQuitar, { onQuitar(capaAQuitar) }, onNoQuitar)
}

@Composable
private fun DialogoDescargaGrande(
    bytes: Long,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(stringResource(R.string.regiones_confirmar_titulo)) },
        text = { Text(stringResource(R.string.regiones_confirmar_texto, FormatoEs.tamano(bytes))) },
        confirmButton = {
            TextButton(
                onClick = onConfirmar,
                modifier = Modifier.heightIn(min = Medidas.zonaTactil).testTag(ETIQUETA_REGION_CONFIRMAR_DESCARGA),
            ) { Text(stringResource(R.string.regiones_confirmar_descargar)) }
        },
        dismissButton = {
            TextButton(
                onClick = onCancelar,
                modifier = Modifier.heightIn(min = Medidas.zonaTactil).testTag(ETIQUETA_REGION_CONFIRMAR_CANCELAR),
            ) { Text(stringResource(R.string.regiones_confirmar_cancelar)) }
        },
    )
}

@Composable
private fun DialogoQuitarCapa(
    capa: CapaRegion,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit,
) {
    val recurso = if (capa == CapaRegion.SATELITE) R.string.regiones_capa_satelite else R.string.regiones_hoja_relieve
    val nombre = stringResource(recurso)
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(stringResource(R.string.regiones_quitar_titulo, nombre.lowercase())) },
        text = { Text(stringResource(R.string.regiones_quitar_texto)) },
        confirmButton = {
            TextButton(
                onClick = onConfirmar,
                modifier = Modifier.heightIn(min = Medidas.zonaTactil).testTag(ETIQUETA_CAPA_QUITAR_CONFIRMAR),
            ) { Text(stringResource(R.string.regiones_quitar_confirmar), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = {
            TextButton(onClick = onCancelar, modifier = Modifier.heightIn(min = Medidas.zonaTactil)) {
                Text(stringResource(R.string.regiones_quitar_cancelar))
            }
        },
    )
}
