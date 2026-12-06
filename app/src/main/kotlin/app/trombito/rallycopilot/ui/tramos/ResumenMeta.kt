package app.trombito.rallycopilot.ui.tramos

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.tramos.ParcialCrono
import app.trombito.rallycopilot.domain.tramos.ResultadoCrono
import app.trombito.rallycopilot.domain.tramos.TipoCorte
import app.trombito.rallycopilot.ui.navegacion.guiado.ColoresGuiado

/** Un sector del resumen final de la tarjeta de meta: `crono-meta-parcial-S1`. */
const val ETIQUETA_CRONO_META_PARCIAL_PREFIJO = "crono-meta-parcial-"

/** Los sectores cerrados de la pasada (los microsectores no entran en el resumen). */
private fun ResultadoCrono.sectores(): List<ParcialCrono> = parcialesSector.filter { it.tipo == TipoCorte.SECTOR }

/**
 * Lo que TalkBack añade a la tarjeta de meta del resumen final: cada sector con su diferencia contra el sector del
 * récord (o su duración si no hay récord) y el delta contra la media. Vacío si el resultado no trae ni sectores ni
 * media.
 */
internal fun descripcionResumenMeta(
    recursos: Resources,
    resultado: ResultadoCrono,
): String =
    buildList {
        resultado.sectores().forEach { add(descripcionSector(recursos, it)) }
        resultado.deltaMediaMs?.let {
            add(recursos.getString(R.string.crono_hud_descripcion_media, descripcionDeltaMedia(recursos, it)) + ".")
        }
    }.joinToString(" ")

private fun descripcionSector(
    recursos: Resources,
    parcial: ParcialCrono,
): String {
    val etiqueta = recursos.getString(R.string.crono_sector_etiqueta, parcial.numero)
    val cuerpo =
        parcial.diferenciaMs?.let { descripcionDelta(recursos, it) }
            ?: recursos.getString(
                R.string.crono_parcial_con_tiempo,
                etiqueta,
                descripcionTiempo(recursos, parcial.duracionMs),
            )
    return recursos.getString(R.string.crono_sector_descripcion, parcial.numero, cuerpo) + "."
}

/** ¿Hay algo que enseñar en el resumen final (sectores o delta contra la media)? */
internal fun ResultadoCrono.tieneResumen(): Boolean = sectores().isNotEmpty() || deltaMediaMs != null

/**
 * El resumen final bajo el tiempo de meta: un chip por sector («S1 ▼ 0,3», verde o rojo contra el sector del récord) y,
 * si la pasada tiene media, el delta contra ella («Ø ▼ 0,4»). Se pliega a varias filas si no caben. No pinta nada sin
 * datos.
 */
@Composable
internal fun ResumenMeta(
    resultado: ResultadoCrono,
    compacta: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!resultado.tieneResumen()) return
    val tamano = if (compacta) 12.sp else 14.sp
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        resultado.sectores().forEach { ChipSector(it, tamano) }
        resultado.deltaMediaMs?.let { PildoraDeltaMedia(it, tamano, 3.dp) }
    }
}

@Composable
private fun ChipSector(
    parcial: ParcialCrono,
    tamano: TextUnit,
) {
    val etiqueta = stringResource(R.string.crono_sector_etiqueta, parcial.numero)
    val color = colorParcialTema(parcial.diferenciaMs)
    val valor =
        parcial.diferenciaMs?.let { "${flechaDelta(it)} ${formatearDelta(it)}".trim() }
            ?: formatearTiempo(parcial.duracionMs, conDecimas = false)
    Row(
        modifier =
            Modifier
                .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp)
                .testTag(ETIQUETA_CRONO_META_PARCIAL_PREFIJO + etiqueta),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = etiqueta,
            style = estiloCifras(tamano).copy(fontWeight = FontWeight.Bold),
            color = ColoresGuiado.Texto.copy(alpha = OPACIDAD_ETIQUETA),
        )
        Text(
            text = valor,
            style = estiloCifras(tamano),
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}
