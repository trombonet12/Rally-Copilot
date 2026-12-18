package app.trombito.rallycopilot.ui.miscarreteras

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.tramos.ResumenTramo
import app.trombito.rallycopilot.ui.comun.FilaWrc
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.CifraPequena
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Radios

private val LADO_FLECHA_DETALLE = 16.dp

/** Prefijo de la etiqueta de prueba de cada fila de tramo: `ficha-tramo-<id del tramo>`. */
const val ETIQUETA_FICHA_TRAMO_PREFIJO = "ficha-tramo-"
const val ETIQUETA_FICHA_DETALLE = "ficha-detalle"
const val ETIQUETA_FICHA_ABRIR_TRAMO = "ficha-abrir-tramo"
const val ETIQUETA_FICHA_TRAMOS_VACIO = "ficha-tramos-vacio"

/** El rango de kilómetros de un tramo de vía con hitos («km 20,1 → 32,4»); null si no los tiene. */
@Composable
internal fun rangoDeTramo(tramo: ResumenTramo): String? {
    val desde = tramo.via?.pkDesde
    val hasta = tramo.via?.pkHasta
    return if (desde != null && hasta != null) {
        stringResource(R.string.ficha_rango_km, formatoKm(minOf(desde, hasta)), formatoKm(maxOf(desde, hasta)))
    } else {
        null
    }
}

/** «5,0 km · 3 pasadas», con «· Media 03:30,1» cuando hay varias pasadas que promediar. */
@Composable
private fun medidasDeTramo(tramo: ResumenTramo): String {
    val base =
        stringResource(
            R.string.ficha_tramo_medidas,
            FormatoEs.distancia(tramo.longitudM),
            pluralStringResource(R.plurals.ficha_pasadas, tramo.pasadas, tramo.pasadas),
        )
    val media = tramo.mediaMs?.takeIf { tramo.pasadas >= 2 }
    return if (media != null) {
        base + " · " + stringResource(R.string.ficha_tramo_media, FormatoEs.tiempo(media))
    } else {
        base
    }
}

/**
 * Todos los tramos de la carretera en un solo bloque: la regla de kilómetros (la franja tocada es el selector), debajo
 * el detalle del tramo elegido y, si algún tramo no tiene kilómetros que situar, su fila al final. Cada fila abre el
 * tramo.
 */
@Composable
internal fun BloqueTramosFicha(
    estado: FichaCarreteraUiState,
    onFranja: (String) -> Unit,
    onAbrirTramo: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tramos = estado.tramos
    val regla = estado.regla
    val elegido = tramos.firstOrNull { it.id == estado.seleccionado }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
        CabeceraBloque(
            Iconos.Cronometro,
            stringResource(R.string.ficha_tramos_titulo),
            contador = tramos.size.toString().takeIf { tramos.isNotEmpty() },
        )
        when {
            tramos.isEmpty() -> {
                Text(
                    stringResource(R.string.ficha_tramos_vacio),
                    style = Ayuda,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag(ETIQUETA_FICHA_TRAMOS_VACIO),
                )
            }

            regla == null -> {
                Text(
                    stringResource(R.string.ficha_regla_sin_km),
                    style = Ayuda,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag(ETIQUETA_FICHA_REGLA_VACIA),
                )
            }

            else -> {
                ReglaDeTramos(regla, estado.destinos, estado.seleccionado, onFranja)
                Text(
                    stringResource(R.string.ficha_regla_ayuda),
                    style = Ayuda,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (elegido != null) DetalleTramoFicha(elegido, onAbrir = { onAbrirTramo(elegido.id) })
        val sobre =
            regla
                ?.franjas
                ?.map { it.tramoId }
                .orEmpty()
                .toSet()
        tramos.filter { it.id !in sobre }.forEach { FilaTramoFicha(it, onAbrirTramo) }
    }
}

@Composable
private fun FilaTramoFicha(
    tramo: ResumenTramo,
    onAbrirTramo: (String) -> Unit,
) {
    val rango = rangoDeTramo(tramo)
    val titulo = tramo.nombrePropio ?: rango ?: tramo.nombre
    val mejor =
        tramo.mejorTotalMs?.let { stringResource(R.string.ficha_tramo_mejor, FormatoEs.tiempo(it)) }
            ?: stringResource(R.string.ficha_tramo_sin_tiempo)
    val detalle = listOfNotNull(rango.takeIf { tramo.nombrePropio != null }, medidasDeTramo(tramo)).joinToString(" · ")
    FilaWrc(
        titulo = titulo,
        detalle = detalle,
        valor = mejor,
        navega = true,
        onClick = { onAbrirTramo(tramo.id) },
        modifier = Modifier.testTag(ETIQUETA_FICHA_TRAMO_PREFIJO + tramo.id),
    )
}

/**
 * El tramo tocado en la regla: su rango y flecha de sentido, su mejor tiempo y, debajo, pasadas, media e ideal. Toda la
 * caja es un botón que abre el tramo.
 */
@Composable
internal fun DetalleTramoFicha(
    tramo: ResumenTramo,
    onAbrir: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val forma = RoundedCornerShape(Radios.tarjeta)
    Box(modifier.testTag(ETIQUETA_FICHA_DETALLE)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(forma)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(Medidas.bordeActivo, MaterialTheme.colorScheme.primary, forma)
                .clickable(
                    onClickLabel = stringResource(R.string.ficha_tramo_abrir),
                    role = Role.Button,
                    onClick = onAbrir,
                ).heightIn(min = Medidas.zonaTactil)
                .padding(Espacio.m)
                .testTag(ETIQUETA_FICHA_ABRIR_TRAMO),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espacio.m),
        ) {
            TextosDetalleTramo(tramo, Modifier.weight(1f))
            Text(
                tramo.mejorTotalMs?.let { FormatoEs.tiempo(it) } ?: stringResource(R.string.ficha_tramo_sin_tiempo),
                style = if (tramo.mejorTotalMs != null) CifraPequena else MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
            )
            Icon(Iconos.Siguiente, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Lo que dice el detalle de un tramo a la izquierda: flecha y rango, y debajo pasadas, media e ideal. */
@Composable
private fun TextosDetalleTramo(
    tramo: ResumenTramo,
    modifier: Modifier = Modifier,
) {
    val sentido = tramo.via?.sentido
    val partes =
        listOfNotNull(
            pluralStringResource(R.plurals.ficha_pasadas, tramo.pasadas, tramo.pasadas),
            tramo.mediaMs?.takeIf { tramo.pasadas >= 2 }?.let {
                stringResource(R.string.ficha_detalle_media, FormatoEs.tiempo(it))
            },
            tramo.idealMs?.let { stringResource(R.string.ficha_detalle_ideal, FormatoEs.tiempo(it)) },
        )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Espacio.xs)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espacio.xs),
        ) {
            if (sentido != null) {
                Icon(
                    iconoDeSentido(sentido),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(LADO_FLECHA_DETALLE),
                )
            }
            Text(
                rangoDeTramo(tramo) ?: tramo.nombre,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(partes.joinToString(" · "), style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
