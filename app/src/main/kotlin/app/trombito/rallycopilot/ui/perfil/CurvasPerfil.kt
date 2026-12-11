package app.trombito.rallycopilot.ui.perfil

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.perfil.AnalisisPerfil
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import kotlin.math.roundToInt

private const val GRADOS = 6
private val ALTO_COLUMNAS_CURVAS = 58.dp
private val ALTO_MAXIMO_BARRA_CURVA = 40.dp
private val LADO_GLIFO = 14.dp
private val ALTO_CIFRAS_CURVA = 14.dp
private const val OPACIDAD_BARRA_CURVA = 0.7f

/** Las curvas por grado: columnas del 1 al 6, escuadras y horquillas, con su cuenta y la velocidad media de paso. */
@Composable
internal fun CurvasPorGrado(analisis: AnalisisPerfil) {
    val curvas = checkNotNull(analisis.curvas)
    val cuentas = curvas.porGrado + curvas.escuadras + curvas.horquillas
    val velocidades =
        analisis.velocidad?.let { v ->
            // Las escuadras no se miden (columna vacía); la horquilla sí.
            List(GRADOS) { i ->
                v
                    .deGrado(i + 1)
                    .velMediaKmh
                    ?.roundToInt()
                    ?.toString() ?: "–"
            } +
                listOf(
                    "",
                    v.horquillas.velMediaKmh
                        ?.roundToInt()
                        ?.toString() ?: "–",
                )
        }
    val descripcion = stringResource(R.string.perfil_curvas_descripcion, cuentas.sum())
    Column(
        Modifier
            .fillMaxWidth()
            .testTag(ETIQUETA_CONDUCE_CURVAS)
            .clearAndSetSemantics { contentDescription = descripcion },
        verticalArrangement = Arrangement.spacedBy(Espacio.xs),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.perfil_curvas_titulo),
                style = EtiquetaIcono.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = entero(cuentas.sum()),
                style = EtiquetaIcono.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ColumnasCurvas(cuentas)
        PieCurvas(cuentas.size)
        if (velocidades != null) {
            VelocidadesCurvas(velocidades)
        }
    }
}

/** Una columna por grado (1 a 6), escuadras y horquillas: la cuenta arriba y una barra proporcional a la mayor. */
@Composable
private fun ColumnasCurvas(cuentas: List<Int>) {
    val maximo = cuentas.max().coerceAtLeast(1)
    val maxIndice = cuentas.indexOf(cuentas.max())
    val fuerte = MaterialTheme.colorScheme.primary
    val suave = fuerte.copy(alpha = OPACIDAD_BARRA_CURVA)
    Row(
        Modifier.fillMaxWidth().height(ALTO_COLUMNAS_CURVAS),
        horizontalArrangement = Arrangement.spacedBy(Espacio.xs),
        verticalAlignment = Alignment.Bottom,
    ) {
        cuentas.forEachIndexed { i, cuenta ->
            Column(
                Modifier.weight(1f).testTag(ETIQUETA_CONDUCE_CURVAS_GRADO + i),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = entero(cuenta),
                    style = EtiquetaIcono.copy(fontSize = 10.sp, lineHeight = 12.sp, fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(maxOf(3.dp, ALTO_MAXIMO_BARRA_CURVA * cuenta / maximo))
                        .background(
                            if (i == maxIndice) fuerte else suave,
                            RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
                        ),
                )
            }
        }
    }
}

/** El pie de las columnas: los números 1 a 6 y, al final, el dibujo de la escuadra y el de la horquilla. */
@Composable
private fun PieCurvas(columnas: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Espacio.xs)) {
        repeat(columnas) { i ->
            Box(Modifier.weight(1f).height(ALTO_CIFRAS_CURVA), contentAlignment = Alignment.Center) {
                if (i < GRADOS) {
                    Text(
                        text = (i + 1).toString(),
                        style = EtiquetaIcono.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                } else {
                    GlifoCurva(escuadra = i == GRADOS, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

/** La velocidad media de paso de cada columna (km/h) y la unidad debajo. */
@Composable
private fun VelocidadesCurvas(velocidades: List<String>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Espacio.xs)) {
        velocidades.forEach { velocidad ->
            Text(
                text = velocidad,
                style = EtiquetaIcono.copy(fontSize = 10.sp, lineHeight = 14.sp, fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
        }
    }
    Text(
        text = stringResource(R.string.perfil_curvas_kmh),
        style = EtiquetaIcono.copy(fontWeight = FontWeight.Normal),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Dibujo de la escuadra (esquina recta) o de la horquilla (U invertida) para el pie de las columnas de curvas. */
@Composable
private fun GlifoCurva(
    escuadra: Boolean,
    color: Color,
) {
    Canvas(Modifier.size(LADO_GLIFO).clearAndSetSemantics {}) {
        val trazo = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val l = size.width
        val trazado =
            Path().apply {
                if (escuadra) {
                    moveTo(l * 0.15f, l * 0.2f)
                    lineTo(l * 0.15f, l * 0.85f)
                    lineTo(l * 0.85f, l * 0.85f)
                } else {
                    moveTo(l * 0.15f, l * 0.9f)
                    lineTo(l * 0.15f, l * 0.45f)
                    cubicTo(l * 0.15f, l * 0.05f, l * 0.85f, l * 0.05f, l * 0.85f, l * 0.45f)
                    lineTo(l * 0.85f, l * 0.9f)
                }
            }
        drawPath(trazado, color, style = trazo)
    }
}
