package app.trombito.rallycopilot.ui.resumen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.analisis.ResumenViaje
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.theme.CifraPequena
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.LocalColoresRally
import app.trombito.rallycopilot.ui.theme.RojoAcento
import kotlin.math.abs

const val ETIQUETA_RESUMEN_DELTA_MEDIA = "resumen-delta-media"
const val ETIQUETA_RESUMEN_VELOCIDAD = "resumen-velocidad"

private val ALTO_AREA = 54.dp
private val GROSOR_LINEA = 1.8.dp
private val RADIO_MAXIMA = 3.5.dp
private const val ALFA_AREA = 0.28f
private const val MINIMO_PUNTOS_AREA = 2

/** Las cifras del viaje en una fila de tres: km, tiempo en marcha y velocidad media con su delta frente a ti. */
@Composable
internal fun CabeceraResumen(resumen: ResumenViaje) {
    val enMarcha = duracionDeTarjeta(resumen.tiempoEnMarchaS)
    val delta = deltaKmhFrenteATuMedia(resumen.vias)
    val colores = LocalColoresRally.current
    val neutro = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.fillMaxWidth().testTag(ETIQUETA_RESUMEN_CABECERA),
        horizontalArrangement = Arrangement.spacedBy(Espacio.m),
    ) {
        TarjetaCifra(
            cifra = formatearKm(resumen.distanciaM),
            etiqueta = stringResource(R.string.resumen_kpi_km),
            modifier = Modifier.weight(1f).testTag(ETIQUETA_RESUMEN_KM),
        )
        TarjetaCifra(
            cifra = if (enMarcha.unidad == "h") "${enMarcha.cifra} h" else enMarcha.cifra,
            etiqueta = stringResource(R.string.resumen_kpi_en_marcha),
            modifier = Modifier.weight(1f).testTag(ETIQUETA_RESUMEN_EN_MARCHA),
        )
        TarjetaCifra(
            cifra = resumen.mediaEnMarchaKmh?.let { formatearKmhEntero(it) } ?: "—",
            etiqueta = stringResource(R.string.resumen_unidad_kmh),
            modifier = Modifier.weight(1f).testTag(ETIQUETA_RESUMEN_MEDIA),
            extra =
                delta?.let {
                    when {
                        it > 0 -> stringResource(R.string.resumen_kpi_mas_rapido, it) to colores.deltaMejor
                        it < 0 -> stringResource(R.string.resumen_kpi_mas_lento, abs(it)) to colores.deltaPeor
                        else -> stringResource(R.string.resumen_kpi_igual) to neutro
                    }
                },
        )
    }
}

/** Una cifra con su rótulo y, si la hay, una tercera línea de color (el delta). */
@Composable
private fun TarjetaCifra(
    cifra: String,
    etiqueta: String,
    modifier: Modifier = Modifier,
    extra: Pair<String, Color>? = null,
) {
    TarjetaWrc(modifier, relleno = Espacio.m) {
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            Text(
                text = cifra,
                style = CifraPequena,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(text = etiqueta, style = EtiquetaIcono, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (extra != null) {
                Text(
                    text = extra.first,
                    style = EtiquetaIcono.copy(fontWeight = FontWeight.Bold),
                    color = extra.second,
                    modifier = Modifier.padding(top = 2.dp).testTag(ETIQUETA_RESUMEN_DELTA_MEDIA),
                )
            }
        }
    }
}

/**
 * La velocidad a lo largo del viaje como un área fina, con un punto rojo en la máxima y su cifra arriba a la derecha.
 * Con menos de dos trozos de traza no se pinta.
 */
@Composable
internal fun AreaVelocidad(
    resumen: ResumenViaje,
    modifier: Modifier = Modifier,
) {
    val velocidades = resumen.segmentos.map { it.velocidadKmh }
    if (velocidades.size < MINIMO_PUNTOS_AREA) return
    val maxima = formatearKmhEntero(resumen.velocidadMaxKmh)
    val descripcion = stringResource(R.string.resumen_velocidad_descripcion, maxima)
    val color = MaterialTheme.colorScheme.primary
    Box(modifier.fillMaxWidth().height(ALTO_AREA).testTag(ETIQUETA_RESUMEN_VELOCIDAD)) {
        Canvas(Modifier.fillMaxWidth().height(ALTO_AREA).clearAndSetSemantics { contentDescription = descripcion }) {
            val tope = velocidades.max().coerceAtLeast(1.0)
            val pasoX = size.width / (velocidades.size - 1)
            val puntos =
                velocidades.mapIndexed { i, v ->
                    Offset(i * pasoX, size.height - (v / tope).toFloat() * (size.height - GROSOR_LINEA.toPx() * 2f))
                }
            val linea =
                Path().apply {
                    moveTo(puntos.first().x, puntos.first().y)
                    puntos.drop(1).forEach { lineTo(it.x, it.y) }
                }
            val area =
                Path().apply {
                    addPath(linea)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
            drawPath(area, color.copy(alpha = ALFA_AREA))
            drawPath(linea, color, style = Stroke(GROSOR_LINEA.toPx()))
            val mayor = velocidades.indices.maxBy { velocidades[it] }
            drawCircle(RojoAcento, RADIO_MAXIMA.toPx(), puntos[mayor])
        }
        Text(
            text = stringResource(R.string.resumen_velocidad_maxima, maxima),
            style = EtiquetaIcono.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(Alignment.TopEnd),
        )
    }
}
