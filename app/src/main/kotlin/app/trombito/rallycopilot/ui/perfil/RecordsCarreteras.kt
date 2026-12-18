package app.trombito.rallycopilot.ui.perfil

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.comun.ANCHO_PLACA_FILA
import app.trombito.rallycopilot.ui.comun.ChipDelta
import app.trombito.rallycopilot.ui.comun.FilaBarra
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.PlacaCarretera
import app.trombito.rallycopilot.ui.comun.SentidoDelta
import app.trombito.rallycopilot.ui.comun.TamanoPlaca
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.mistramos.formatearFechaCorta
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.Medidas

const val ETIQUETA_PERFIL_RECORDS = "perfil-records"
const val ETIQUETA_PERFIL_RECORD = "perfil-record-"
const val ETIQUETA_PERFIL_VER_RECORDS = "perfil-ver-records"
const val ETIQUETA_PERFIL_CARRETERAS = "perfil-carreteras"
const val ETIQUETA_PERFIL_CARRETERA = "perfil-carretera-"
const val ETIQUETA_PERFIL_VER_CARRETERAS_BLOQUE = "perfil-ver-carreteras-bloque"

/** Cuántos récords salen en el perfil, y cuántas carreteras. */
internal const val RECORDS_VISIBLES = 3
internal const val CARRETERAS_VISIBLES = 5

private val ANCHO_TIEMPO = 68.dp
private val LADO_FLECHA = 12.dp
private const val GRADOS_ASCENDENTE = -45f
private const val GRADOS_DESCENDENTE = 135f

/**
 * Récords: los tres últimos tramos mejorados, cada uno con su placa, el sentido, los kilómetros y la fecha, el tiempo
 * y lo que mejora en un chip. No se filtra ninguna mejora. [total] son los tramos con récord; «Ver» abre los tramos.
 */
@Composable
internal fun BloqueRecords(
    filas: List<FilaRecord>,
    total: Int,
    onVer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TarjetaWrc(modifier.fillMaxWidth().testTag(ETIQUETA_PERFIL_RECORDS), relleno = Espacio.m) {
        EncabezadoBloque(
            icono = Iconos.Cronometro,
            titulo = stringResource(R.string.perfil_records_titulo),
            contador = total.toString(),
            onAccion = onVer,
            descripcionAccion = stringResource(R.string.perfil_ver_records),
            etiquetaAccion = ETIQUETA_PERFIL_VER_RECORDS,
        )
        filas.forEach { FilaRecordPerfil(it) }
    }
}

@Composable
private fun FilaRecordPerfil(fila: FilaRecord) {
    val tramo = tramoLegible(fila.nombre)
    val tiempo = FormatoEs.tiempo(fila.tiempoMs)
    val mejora = formatoMejora(fila.mejoraMs)
    val descripcion =
        stringResource(
            R.string.perfil_record_descripcion,
            tramo.ref ?: tramo.nombre,
            tramo.rango.orEmpty(),
            tiempo,
            mejora,
        )
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Medidas.zonaTactil)
            .testTag(ETIQUETA_PERFIL_RECORD + fila.tramoId)
            .semantics(mergeDescendants = true) { contentDescription = descripcion },
        horizontalArrangement = Arrangement.spacedBy(Espacio.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(ANCHO_PLACA_FILA), contentAlignment = Alignment.CenterStart) {
            if (tramo.ref != null) {
                PlacaCarretera(tramo.ref, tamano = TamanoPlaca.PEQUENA)
            } else {
                Text(
                    text = tramo.nombre,
                    style = EtiquetaIcono.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                )
            }
        }
        RangoYFecha(tramo, fila.fechaMs, Modifier.weight(1f))
        Column(Modifier.width(ANCHO_TIEMPO), horizontalAlignment = Alignment.End) {
            Text(
                text = tiempo,
                style = EtiquetaIcono.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
            ChipDelta(texto = mejora, sentido = SentidoDelta.BAJA, favorable = true)
        }
    }
}

/** Los kilómetros del tramo en negrita y, debajo, la flecha del sentido con la fecha del récord. */
@Composable
private fun RangoYFecha(
    tramo: TramoLegible,
    fechaMs: Long,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        if (tramo.rango != null) {
            Text(
                text = tramo.rango,
                style = EtiquetaIcono.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(Espacio.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tramo.ascendente != null) {
                Icon(
                    Iconos.FlechaDerecha,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                        Modifier
                            .size(LADO_FLECHA)
                            .rotate(if (tramo.ascendente) GRADOS_ASCENDENTE else GRADOS_DESCENDENTE),
                )
            }
            Text(
                text = formatearFechaCorta(fechaMs),
                style = EtiquetaIcono.copy(fontWeight = FontWeight.Normal, fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Tus carreteras: las cinco con referencia más conducidas, cada una con su placa, una barra frente a la primera, los
 * kilómetros y las veces que se pasó. Las calles no cuentan. [total] son todas las carreteras con referencia.
 */
@Composable
internal fun BloqueCarreteras(
    filas: List<FilaCarretera>,
    total: Int,
    onVer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val maximo = filas.maxOfOrNull { it.km } ?: 0.0
    TarjetaWrc(modifier.fillMaxWidth().testTag(ETIQUETA_PERFIL_CARRETERAS), relleno = Espacio.m) {
        EncabezadoBloque(
            icono = Iconos.Direcciones,
            titulo = stringResource(R.string.perfil_carreteras_titulo),
            contador = total.toString(),
            onAccion = onVer,
            descripcionAccion = stringResource(R.string.perfil_ver_carreteras_lista),
            etiquetaAccion = ETIQUETA_PERFIL_VER_CARRETERAS_BLOQUE,
        )
        filas.forEach { fila ->
            val km = kilometrosSinUnidad(fila.km)
            val viajes = fila.viajes
            FilaBarra(
                descripcion =
                    if (viajes != null) {
                        pluralStringResource(R.plurals.perfil_carretera_descripcion, viajes, fila.nombre, km, viajes)
                    } else {
                        stringResource(R.string.perfil_carretera_descripcion_km, fila.nombre, km)
                    },
                modifier = Modifier.testTag(ETIQUETA_PERFIL_CARRETERA + fila.nombre),
                progreso = if (maximo > 0.0) (fila.km / maximo).toFloat() else 0f,
                placa = fila.nombre,
                valor = stringResource(R.string.perfil_km, km),
                secundario = viajes?.let { stringResource(R.string.perfil_veces, it) },
            )
        }
    }
}
