package app.trombito.rallycopilot.ui.resumen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.analisis.ResumenViaje
import app.trombito.rallycopilot.motor.analisis.TramoHecho
import app.trombito.rallycopilot.motor.analisis.ViaRecorrida
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.PlacaCarretera
import app.trombito.rallycopilot.ui.comun.TamanoPlaca
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.CifraPequena
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.LocalColoresRally
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.tramos.colorDelta
import app.trombito.rallycopilot.ui.tramos.formatearDelta
import kotlin.math.abs

const val ETIQUETA_RESUMEN_LLEGADA = "resumen-llegada"
const val ETIQUETA_RESUMEN_LLEGADA_REAL = "resumen-llegada-real"
const val ETIQUETA_RESUMEN_LLEGADA_PREVISTA = "resumen-llegada-prevista"
const val ETIQUETA_RESUMEN_LLEGADA_DELTA = "resumen-llegada-delta"
const val ETIQUETA_RESUMEN_TRAMOS = "resumen-tramos"
const val ETIQUETA_RESUMEN_TRAMO_PREFIJO = "resumen-tramo-"
const val ETIQUETA_RESUMEN_TRAMO_RECORD_PREFIJO = "resumen-tramo-record-"
const val ETIQUETA_RESUMEN_VIAS = "resumen-vias"
const val ETIQUETA_RESUMEN_VIA_PREFIJO = "resumen-via-"
const val ETIQUETA_RESUMEN_VIA_DIFERENCIA_PREFIJO = "resumen-via-diferencia-"
const val ETIQUETA_RESUMEN_VIAS_CALLES = "resumen-vias-calles"

private const val METROS_CALLE_VISIBLE = 1_000.0
private const val PCT_BARRA_LLENA = 20.0
private val ALTO_BARRA = 10.dp
private val GROSOR_MARCA = 2.dp
private val ANCHO_PLACA = 72.dp
private val ANCHO_PLACA_MAXIMO = 120.dp
private val ANCHO_DIFERENCIA = 64.dp

@Composable
internal fun TituloSeccion(texto: String) {
    Text(
        text = texto,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.semantics { heading() },
    )
}

/**
 * La llegada en una sola tarjeta: el tiempo real, una barra con la marca de lo previsto y la diferencia (verde si
 * llegaste antes, roja si después).
 */
@Composable
internal fun TarjetaLlegada(resumen: ResumenViaje) {
    val previstoS = resumen.llegada.previstoS ?: return
    val desviacionS = resumen.llegada.desviacionS ?: 0L
    val colores = LocalColoresRally.current
    val puntual = minutosDeDesviacion(desviacionS) == 0
    val duracion = formatearDuracionLarga(desviacionS)
    val delta =
        when {
            puntual -> stringResource(R.string.resumen_llegada_puntual)
            desviacionS < 0 -> stringResource(R.string.resumen_llegada_antes, duracion)
            else -> stringResource(R.string.resumen_llegada_despues, duracion)
        }
    val colorDelta =
        when {
            puntual -> MaterialTheme.colorScheme.onSurface
            desviacionS < 0 -> colores.deltaMejor
            else -> colores.deltaPeor
        }
    TarjetaWrc(Modifier.fillMaxWidth().testTag(ETIQUETA_RESUMEN_LLEGADA), relleno = Espacio.m) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espacio.s)) {
            Icon(Iconos.Bandera, null, tint = MaterialTheme.colorScheme.primary)
            Text(
                text = stringResource(R.string.resumen_llegada_titulo),
                style = Cuerpo.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            Text(
                text = formatearDuracion(resumen.tiempoTotalS),
                style = CifraPequena,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag(ETIQUETA_RESUMEN_LLEGADA_REAL),
            )
            Text(
                text = delta,
                style = Cuerpo.copy(fontWeight = FontWeight.Bold),
                color = colorDelta,
                modifier = Modifier.testTag(ETIQUETA_RESUMEN_LLEGADA_DELTA),
            )
        }
        BarraLlegada(resumen.tiempoTotalS, previstoS, colorDelta)
        Text(
            text = stringResource(R.string.resumen_llegada_previsto, formatearDuracion(previstoS)),
            style = Ayuda,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().testTag(ETIQUETA_RESUMEN_LLEGADA_PREVISTA),
            textAlign = TextAlign.End,
        )
    }
}

/** El tiempo real como barra y una marca vertical en lo previsto, sobre la misma escala. */
@Composable
private fun BarraLlegada(
    realS: Long,
    previstoS: Long,
    color: Color,
) {
    val pista = MaterialTheme.colorScheme.surfaceVariant
    val marca = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.fillMaxWidth().height(ALTO_BARRA).clearAndSetSemantics {}) {
        val escala = maxOf(realS, previstoS, 1L).toFloat()
        val radio = CornerRadius(size.height / 2f)
        drawRoundRect(pista, size = size, cornerRadius = radio)
        val ancho = size.width * realS.coerceAtLeast(0L) / escala
        drawRoundRect(color, size = Size(ancho, size.height), cornerRadius = radio)
        val x = size.width * previstoS / escala
        drawLine(marca, Offset(x, 0f), Offset(x, size.height), GROSOR_MARCA.toPx())
    }
}

/** Los tramos cronometrados del viaje: nombre, tiempo, diferencia con el mejor anterior y la estrella del récord. */
@Composable
internal fun SeccionTramos(resumen: ResumenViaje) {
    TarjetaWrc(Modifier.fillMaxWidth().testTag(ETIQUETA_RESUMEN_TRAMOS)) {
        TituloSeccion(stringResource(R.string.resumen_tramos_titulo))
        resumen.tramos.forEachIndexed { i, tramo -> FilaTramoHecho(i, tramo) }
    }
}

@Composable
private fun FilaTramoHecho(
    indice: Int,
    tramo: TramoHecho,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Medidas.zonaTactil)
                .testTag(ETIQUETA_RESUMEN_TRAMO_PREFIJO + indice)
                .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        if (tramo.esRecord) {
            Icon(
                imageVector = Iconos.Estrella,
                contentDescription = stringResource(R.string.resumen_tramo_record),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag(ETIQUETA_RESUMEN_TRAMO_RECORD_PREFIJO + indice),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = tramo.nombre,
                style = Cuerpo.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = FormatoEs.tiempo(tramo.tiempoMs),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DiferenciaDelTramo(tramo.deltaMs)
    }
}

/** La diferencia con el mejor tiempo anterior (verde si es más rápido, rojo si es más lento) o «Primera vez». */
@Composable
private fun DiferenciaDelTramo(deltaMs: Long?) {
    if (deltaMs != null) {
        Text(
            text = formatearDelta(deltaMs),
            style = MaterialTheme.typography.titleMedium,
            color = colorDelta(deltaMs, LocalColoresRally.current, MaterialTheme.colorScheme.onSurface),
        )
    } else {
        Text(
            text = stringResource(R.string.resumen_tramo_primera),
            style = Ayuda,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Las carreteras recorridas con su ritmo frente a tu media: placa (o nombre), una barra centrada en tu media (a la
 * derecha, más rápido) y la diferencia con signo. Las calles sin referencia de menos de 1 km van en una sola línea.
 */
@Composable
internal fun SeccionVias(resumen: ResumenViaje) {
    val (visibles, calles) = resumen.vias.partition { it.ref != null || it.metros >= METROS_CALLE_VISIBLE }
    TarjetaWrc(Modifier.fillMaxWidth().testTag(ETIQUETA_RESUMEN_VIAS)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espacio.s)) {
            TituloSeccion(stringResource(R.string.resumen_vias_titulo))
            Text(
                text = stringResource(R.string.resumen_vias_subtitulo),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        visibles.forEachIndexed { i, via -> FilaVia(i, via) }
        if (calles.isNotEmpty()) {
            val metros = FormatoEs.distancia(calles.sumOf { it.metros })
            Text(
                text =
                    if (calles.size == 1) {
                        stringResource(R.string.resumen_vias_calle, metros)
                    } else {
                        stringResource(R.string.resumen_vias_calles, calles.size, metros)
                    },
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(ETIQUETA_RESUMEN_VIAS_CALLES),
            )
        }
    }
}

@Composable
private fun FilaVia(
    indice: Int,
    via: ViaRecorrida,
) {
    val ref = via.ref
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Medidas.zonaTactil)
                .testTag(ETIQUETA_RESUMEN_VIA_PREFIJO + indice)
                .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.m),
    ) {
        Box(Modifier.widthIn(min = ANCHO_PLACA), contentAlignment = Alignment.CenterStart) {
            if (ref != null) {
                PlacaCarretera(ref, tamano = TamanoPlaca.PEQUENA)
            } else {
                Text(
                    text = via.etiqueta.orEmpty(),
                    style = Ayuda.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = ANCHO_PLACA_MAXIMO),
                )
            }
        }
        Box(Modifier.weight(1f)) {
            val pct = via.diferenciaPct
            if (pct != null) {
                BarraDivergente(pct)
            } else {
                Text(
                    text = stringResource(R.string.resumen_via_sin_historico),
                    style = Ayuda,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(min = ANCHO_DIFERENCIA)) {
            via.diferenciaPct?.let { DiferenciaDeLaVia(indice, it) }
            Text(
                text = FormatoEs.distancia(via.metros),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Barra centrada en tu media: verde a la derecha (más rápido), roja a la izquierda; llena a ±[PCT_BARRA_LLENA] %. */
@Composable
private fun BarraDivergente(pct: Double) {
    val colores = LocalColoresRally.current
    val pista = MaterialTheme.colorScheme.surfaceVariant
    val centro = MaterialTheme.colorScheme.onSurface
    val color = if (pct >= 0.0) colores.deltaMejor else colores.deltaPeor
    Canvas(Modifier.fillMaxWidth().height(ALTO_BARRA).clearAndSetSemantics {}) {
        val medio = size.width / 2f
        val largo = (abs(pct) / PCT_BARRA_LLENA).coerceAtMost(1.0).toFloat() * medio
        drawRoundRect(pista, size = size, cornerRadius = CornerRadius(size.height / 2f))
        if (largo > 0f) {
            val inicio = if (pct >= 0.0) medio else medio - largo
            drawRect(color, Offset(inicio, 0f), Size(largo, size.height))
        }
        drawLine(centro, Offset(medio, 0f), Offset(medio, size.height), GROSOR_MARCA.toPx())
    }
}

/** «+6 %» en verde si fuiste más rápido que tu media, «−3 %» en rojo si más lento. */
@Composable
private fun DiferenciaDeLaVia(
    indice: Int,
    pct: Double,
) {
    val colores = LocalColoresRally.current
    val color =
        when {
            Math.round(pct) > 0L -> colores.deltaMejor
            Math.round(pct) < 0L -> colores.deltaPeor
            else -> MaterialTheme.colorScheme.onSurface
        }
    Text(
        text = formatearPorcentaje(pct),
        style = MaterialTheme.typography.titleMedium,
        color = color,
        modifier = Modifier.testTag(ETIQUETA_RESUMEN_VIA_DIFERENCIA_PREFIJO + indice),
    )
}
