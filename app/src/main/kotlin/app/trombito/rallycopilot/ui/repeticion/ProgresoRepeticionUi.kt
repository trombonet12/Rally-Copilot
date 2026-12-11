package app.trombito.rallycopilot.ui.repeticion

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.repeticion.CalidadSatelite
import app.trombito.rallycopilot.domain.repeticion.MotivoFalloRepeticion
import app.trombito.rallycopilot.domain.repeticion.Preparacion
import app.trombito.rallycopilot.domain.repeticion.ProgresoRepeticion
import app.trombito.rallycopilot.domain.repeticion.RedDisponible
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas

const val ETIQUETA_REPETICION_PROGRESO = "repeticion-progreso"
const val ETIQUETA_REPETICION_PROGRESO_TEXTO = "repeticion-progreso-texto"
const val ETIQUETA_REPETICION_CANCELAR = "repeticion-cancelar"
const val ETIQUETA_REPETICION_GENERAR = "repeticion-generar"
const val ETIQUETA_REPETICION_PREPARACION = "repeticion-preparacion"
const val ETIQUETA_REPETICION_LISTO = "repeticion-listo"
const val ETIQUETA_REPETICION_LISTO_OTRA = "repeticion-listo-otra"
const val ETIQUETA_REPETICION_FALLO = "repeticion-fallo"
const val ETIQUETA_REPETICION_FALLO_VOLVER = "repeticion-fallo-volver"

private const val PORCENTAJE_MAX = 100f

@StringRes
internal fun CalidadSatelite.texto(): Int =
    when (this) {
        CalidadSatelite.DETALLE_Z18 -> R.string.repeticion_calidad_z18
        CalidadSatelite.MEDIA_Z17 -> R.string.repeticion_calidad_z17
        CalidadSatelite.BAJA_Z16 -> R.string.repeticion_calidad_z16
        CalidadSatelite.SIN_SATELITE -> R.string.repeticion_calidad_ninguno
    }

/** La línea de lo que falta: MB y red, o la calidad sin red; sin icono de más y sin parrafadas. */
@Composable
internal fun textoDeLaPreparacion(preparacion: Preparacion): String =
    when {
        !preparacion.disponible -> {
            stringResource(R.string.repeticion_prep_no_disponible)
        }

        preparacion.red == RedDisponible.SIN_RED && preparacion.megabytesFaltantes > 0 -> {
            stringResource(R.string.repeticion_prep_sin_red, stringResource(preparacion.calidadSinRed.texto()))
        }

        preparacion.megabytesFaltantes == 0 -> {
            stringResource(R.string.repeticion_prep_nada)
        }

        preparacion.red == RedDisponible.DATOS_MOVILES -> {
            stringResource(R.string.repeticion_prep_movil, preparacion.megabytesFaltantes)
        }

        else -> {
            stringResource(R.string.repeticion_prep_wifi, preparacion.megabytesFaltantes)
        }
    }

/**
 * El panel de progreso: fase y porcentaje, barra, aviso de dejar la app abierta y «Cancelar». La pantalla se mantiene
 * encendida desde `RepeticionScreen`, que no se desecha al desplazar la lista.
 */
@Composable
internal fun PanelProgreso(
    progreso: ProgresoRepeticion,
    onCancelar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val porcentaje = porcentajeDe(progreso)
    val titulo = tituloDe(progreso)
    val descripcion = stringResource(R.string.repeticion_progreso_desc, porcentaje)
    TarjetaWrc(
        modifier = modifier.fillMaxWidth().testTag(ETIQUETA_REPETICION_PROGRESO),
        activa = true,
        acentoRojo = true,
    ) {
        Text(
            text = titulo,
            style = Cuerpo,
            color = MaterialTheme.colorScheme.onSurface,
            modifier =
                Modifier
                    .testTag(ETIQUETA_REPETICION_PROGRESO_TEXTO)
                    .semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (progreso is ProgresoRepeticion.Descargando) {
            Text(
                text = stringResource(R.string.repeticion_progreso_descargando_mb, progreso.megabytesRestantes),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LinearProgressIndicator(
            progress = { porcentaje / PORCENTAJE_MAX },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = Espacio.m)
                    .semantics { contentDescription = descripcion },
        )
        Text(
            text = stringResource(R.string.repeticion_progreso_aviso),
            style = Ayuda,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = onCancelar,
            modifier =
                Modifier
                    .padding(top = Espacio.m)
                    .fillMaxWidth()
                    .heightIn(min = Medidas.zonaTactil)
                    .testTag(ETIQUETA_REPETICION_CANCELAR),
        ) {
            Text(stringResource(R.string.repeticion_cancelar), style = MaterialTheme.typography.labelLarge)
        }
    }
}

private fun porcentajeDe(progreso: ProgresoRepeticion): Int =
    when (progreso) {
        is ProgresoRepeticion.Descargando -> progreso.porcentaje
        is ProgresoRepeticion.Renderizando -> progreso.porcentaje
        else -> 0
    }.coerceIn(0, PORCENTAJE_MAX.toInt())

@Composable
private fun tituloDe(progreso: ProgresoRepeticion): String =
    when (progreso) {
        is ProgresoRepeticion.Descargando -> {
            stringResource(R.string.repeticion_progreso_descargando, progreso.porcentaje.coerceIn(0, 100))
        }

        is ProgresoRepeticion.Renderizando -> {
            if (progreso.total > 1) {
                stringResource(
                    R.string.repeticion_progreso_render_n,
                    progreso.indice,
                    progreso.total,
                    progreso.porcentaje.coerceIn(0, 100),
                )
            } else {
                stringResource(R.string.repeticion_progreso_render, progreso.porcentaje.coerceIn(0, 100))
            }
        }

        else -> {
            stringResource(R.string.repeticion_progreso_preparando)
        }
    }

/** «Repetición lista» con «Generar otra» (los vídeos nuevos salen en la lista de debajo). */
@Composable
internal fun PanelListo(
    onOtra: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TarjetaWrc(
        modifier =
            modifier.fillMaxWidth().testTag(ETIQUETA_REPETICION_LISTO).semantics {
                liveRegion = LiveRegionMode.Polite
            },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espacio.m),
        ) {
            Icon(Iconos.Hecho, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
                text = stringResource(R.string.repeticion_listo),
                style = Cuerpo,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
        }
        TextButton(
            onClick = onOtra,
            modifier = Modifier.defaultMinSize(minHeight = Medidas.zonaTactil).testTag(ETIQUETA_REPETICION_LISTO_OTRA),
        ) {
            Text(stringResource(R.string.repeticion_listo_otra), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@StringRes
internal fun MotivoFalloRepeticion.texto(): Int =
    when (this) {
        MotivoFalloRepeticion.VIAJE_NO_ENCONTRADO -> R.string.repeticion_fallo_viaje
        MotivoFalloRepeticion.SIN_ESPACIO -> R.string.repeticion_fallo_espacio
        MotivoFalloRepeticion.DESCARGA -> R.string.repeticion_fallo_descarga
        MotivoFalloRepeticion.CODIFICADOR -> R.string.repeticion_fallo_codificador
        MotivoFalloRepeticion.NO_DISPONIBLE -> R.string.repeticion_fallo_no_disponible
        MotivoFalloRepeticion.DESCONOCIDO -> R.string.repeticion_fallo_desconocido
    }

/** El fallo con su motivo en una frase y «Volver a las opciones». */
@Composable
internal fun PanelFallo(
    motivo: MotivoFalloRepeticion,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TarjetaWrc(
        modifier =
            modifier.fillMaxWidth().testTag(ETIQUETA_REPETICION_FALLO).semantics {
                liveRegion = LiveRegionMode.Polite
            },
        acentoRojo = true,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espacio.m),
        ) {
            Icon(Iconos.Informacion, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Text(
                text = stringResource(R.string.repeticion_fallo_titulo),
                style = Cuerpo,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = stringResource(motivo.texto()),
            style = Ayuda,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Espacio.xs),
        )
        TextButton(
            onClick = onVolver,
            modifier =
                Modifier
                    .defaultMinSize(minHeight = Medidas.zonaTactil)
                    .testTag(ETIQUETA_REPETICION_FALLO_VOLVER),
        ) {
            Text(stringResource(R.string.repeticion_fallo_reintentar), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Barra inferior con lo que falta y «Generar» (apagado mientras no se pueda generar); no existe mientras se genera. */
@Composable
internal fun BarraGenerar(
    textoPreparacion: String,
    duracionS: Int?,
    onGenerar: () -> Unit,
    modifier: Modifier = Modifier,
    generarActivo: Boolean = true,
) {
    val generar = stringResource(R.string.repeticion_generar_desc)
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = Espacio.l, vertical = Espacio.s),
        verticalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        Text(
            text = textoPreparacion,
            style = Ayuda,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(ETIQUETA_REPETICION_PREPARACION),
        )
        if (duracionS != null) {
            Text(
                text = stringResource(R.string.repeticion_prep_duracion, duracionS),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Button(
            onClick = onGenerar,
            enabled = generarActivo,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = Medidas.accionPrincipal)
                    .testTag(ETIQUETA_REPETICION_GENERAR)
                    .semantics { contentDescription = generar },
        ) {
            Icon(IconosRepeticion.Claqueta, contentDescription = null)
            Text(
                text = stringResource(R.string.repeticion_generar),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = Espacio.s),
            )
        }
    }
}
