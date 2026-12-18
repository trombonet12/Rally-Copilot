package app.trombito.rallycopilot.ui.miscarreteras

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.analisis.CurvasPorGrado
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.RojoAcento

const val ETIQUETA_CARRETERAS_CURVAS = "carreteras-curvas"
const val ETIQUETA_CARRETERAS_CURVAS_FILA_PREFIJO = "carreteras-curvas-"

private val ALTO_COLUMNAS = 48.dp
private val LADO_ICONO_BLOQUE = 22.dp
private const val FRACCION_MIN_COLUMNA = 0.04f
private const val ANCHO_COLUMNA = 0.7f
private const val OPACIDAD_COLUMNA = 0.55f
private const val GRADOS = 6
private val EstiloRecuento = Ayuda.copy(fontSize = 11.sp, lineHeight = 14.sp)

/** Una columna de las curvas: etiqueta corta, texto del grado para TalkBack, cuántas curvas y si es la horquilla. */
private class ColumnaCurvas(
    val corta: String,
    val larga: String,
    val clave: String,
    val cuenta: Int,
)

/** Cabecera de un bloque de una tarjeta: icono, título (encabezado para TalkBack) y, a la derecha, su contador. */
@Composable
internal fun CabeceraBloque(
    icono: ImageVector,
    titulo: String,
    modifier: Modifier = Modifier,
    contador: String? = null,
) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        Icon(
            icono,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(LADO_ICONO_BLOQUE),
        )
        Text(
            titulo,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (contador != null) {
            Text(contador, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/**
 * Las curvas por grado en ocho columnas, de la más cerrada (grado 1) a la más suave (grado 6) y, al final, escuadras y
 * horquillas; encima de cada una cuántas son y la mayor resaltada. [etiqueta] es la etiqueta de prueba del bloque; las
 * columnas son `[prefijoFila]g1`… `[prefijoFila]horquilla`.
 */
@Composable
internal fun ColumnasCurvas(
    curvas: CurvasPorGrado,
    modifier: Modifier = Modifier,
    etiqueta: String = ETIQUETA_CARRETERAS_CURVAS,
    prefijoFila: String = ETIQUETA_CARRETERAS_CURVAS_FILA_PREFIJO,
) {
    val columnas =
        (1..GRADOS).map {
            ColumnaCurvas(it.toString(), stringResource(R.string.carreteras_grado, it), "g$it", curvas.deGrado(it))
        } +
            ColumnaCurvas(
                stringResource(R.string.carreteras_escuadra_corta),
                stringResource(R.string.carreteras_escuadra),
                "escuadra",
                curvas.escuadras,
            ) +
            ColumnaCurvas(
                stringResource(R.string.carreteras_horquilla_corta),
                stringResource(R.string.carreteras_horquilla),
                "horquilla",
                curvas.horquillas,
            )
    val maximo = columnas.maxOf { it.cuenta }.coerceAtLeast(1)
    Column(modifier.testTag(etiqueta), verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
        CabeceraBloque(
            Iconos.Curvas,
            stringResource(R.string.carreteras_curvas_titulo),
            contador = curvas.total.toString(),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Espacio.xs)) {
            columnas.forEach { Columna(it, maximo, prefijoFila, Modifier.weight(1f)) }
        }
    }
}

/** La tarjeta de las curvas por grado de todo lo conducido (la lista de «Mis carreteras»). */
@Composable
fun TarjetaCurvasPorGrado(
    curvas: CurvasPorGrado,
    modifier: Modifier = Modifier,
) {
    TarjetaWrc(modifier) { ColumnasCurvas(curvas) }
}

@Composable
private fun Columna(
    columna: ColumnaCurvas,
    maximo: Int,
    prefijoFila: String,
    modifier: Modifier = Modifier,
) {
    val descripcion =
        stringResource(
            R.string.carreteras_curvas_fila,
            columna.larga,
            pluralStringResource(R.plurals.carreteras_curvas_cuenta, columna.cuenta, columna.cuenta),
        )
    val fraccion =
        if (columna.cuenta == 0) 0f else (columna.cuenta.toFloat() / maximo).coerceAtLeast(FRACCION_MIN_COLUMNA)
    val color =
        when {
            columna.clave == "horquilla" -> RojoAcento
            columna.cuenta == maximo -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.primary.copy(alpha = OPACIDAD_COLUMNA)
        }
    Column(
        modifier
            .testTag(prefijoFila + columna.clave)
            .clearAndSetSemantics { contentDescription = descripcion },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            formatoRecuento(columna.cuenta),
            style = EstiloRecuento,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
        )
        Box(Modifier.fillMaxWidth().height(ALTO_COLUMNAS), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier
                    .fillMaxWidth(ANCHO_COLUMNA)
                    .height(ALTO_COLUMNAS * fraccion)
                    .background(color, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
            )
        }
        Text(
            columna.corta,
            style = Ayuda,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
        )
    }
}
