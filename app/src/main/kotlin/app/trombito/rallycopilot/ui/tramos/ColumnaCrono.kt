package app.trombito.rallycopilot.ui.tramos

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.tramos.SegmentoVivo
import app.trombito.rallycopilot.domain.tramos.TipoCorte
import app.trombito.rallycopilot.domain.tramos.TipoSegmento
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.navegacion.guiado.ColoresGuiado
import app.trombito.rallycopilot.ui.theme.LimitarEscalaHud
import app.trombito.rallycopilot.ui.theme.LocalColoresRally

/** La columna mínima del tramo en ruta guiada: tiempo, delta y barra vertical. */
const val ETIQUETA_CRONO_COLUMNA = "crono-columna"

private const val OPACIDAD_FONDO = 0.94f
private const val OPACIDAD_VIA = 0.18f
private const val OPACIDAD_MICRO = 0.55f
private const val PORCENTAJE = 100

/** Medidas de la columna en vertical y en apaisado (poca altura). */
private class MedidasColumna(
    val tiempo: TextUnit,
    val delta: TextUnit,
    val puesto: TextUnit,
    val barraAlto: Dp,
)

private val NORMAL = MedidasColumna(tiempo = 22.sp, delta = 16.sp, puesto = 11.sp, barraAlto = 112.dp)
private val COMPACTA = MedidasColumna(tiempo = 18.sp, delta = 14.sp, puesto = 10.sp, barraAlto = 52.dp)

private val ANCHO_BARRA = 10.dp
private val FORMA = RoundedCornerShape(10.dp)

/**
 * El panel del tramo (o subtramo) en ruta guiada: una columna mínima y vertical pensada para ir pegada al borde
 * izquierdo del mapa sin tapar la maniobra ni la carretera: el cronómetro, el delta en verde o rojo contra la mejor
 * pasada y una barra vertical de progreso (de abajo arriba, la meta arriba) con los cortes de sector y microsector. Los
 * parciales y la media van solo en el resumen final ([TarjetaMeta]). Bajo el delta, el puesto provisional del grupo
 * («P2 · +1,4», [PildoraPuesto]) si lo hay. Con [compacta] (apaisado, donde falta alto) la
 * barra va a la derecha del tiempo y el delta.
 */
@Composable
fun ColumnaCrono(
    crono: CronoEnCurso,
    modifier: Modifier = Modifier,
    compacta: Boolean = false,
    reloj: () -> Long = System::currentTimeMillis,
) {
    val segmento = crono.segmento ?: return
    val base = rememberBaseDelSegmento(crono, segmento)
    val transcurrido = rememberTranscurridoMs(base, reloj, PERIODO_HUD_MS)
    val medidas = if (compacta) COMPACTA else NORMAL
    val listo = !base.enMarcha
    val recursos = LocalContext.current.resources
    val deltas = DeltasCrono(segmento.deltaMs, segmento.deltaMediaMs)
    // Con la salida pendiente («LISTO») no hay celda en curso ni puesto que enseñar.
    val puesto = if (listo) null else LocalPuestoProvisional.current?.value
    val distanciaSubtramo =
        if (segmento.tipo == TipoSegmento.SUBTRAMO) FormatoEs.distancia(segmento.progresoM) else null
    val textos: @Composable () -> Unit = {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier =
                Modifier.clearAndSetSemantics {
                    val cronometro = descripcionCronometro(recursos, transcurrido(), deltas, listo, distanciaSubtramo)
                    contentDescription = puesto?.let { "$cronometro. ${descripcionPuesto(recursos, it)}" } ?: cronometro
                },
        ) {
            TiempoVivo(
                transcurridoMs = transcurrido,
                listo = listo,
                tamano = medidas.tiempo,
                modifier = Modifier.alpha(if (listo) ALFA_LISTO_COLUMNA else 1f).testTag(ETIQUETA_CRONO_TIEMPO),
            )
            if (!listo) PildoraDelta(deltas.recordMs, medidas.delta, 0.dp, 4.dp)
            // El puesto provisional del grupo («P2 · +1,4»), pequeño bajo el delta, solo si hay grupo y rivales.
            puesto?.let { PildoraPuesto(it, medidas.puesto, 4.dp) }
        }
    }
    val fondo =
        modifier
            .testTag(ETIQUETA_CRONO_COLUMNA)
            .background(ColoresGuiado.Carbon.copy(OPACIDAD_FONDO), FORMA)
            .border(1.5.dp, ColoresGuiado.Laton.copy(OPACIDAD_BORDE), FORMA)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    LimitarEscalaHud {
        if (compacta) {
            // Apaisado: el alto es lo que falta; la barra vertical va a la derecha del tiempo y el delta.
            Row(
                fondo,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                textos()
                BarraVertical(segmento, medidas.barraAlto)
            }
        } else {
            Column(
                fondo,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                textos()
                BarraVertical(segmento, medidas.barraAlto)
            }
        }
    }
}

private const val ALFA_LISTO_COLUMNA = 0.8f

/**
 * Barra vertical de progreso: relleno de latón desde abajo hasta lo recorrido, un corte ancho por cada fin de sector y
 * un punto por cada microsector. Los ya pasados toman el color de su diferencia con la mejor pasada.
 */
@Composable
private fun BarraVertical(
    segmento: SegmentoVivo,
    alto: Dp,
) {
    val fraccion = fraccionProgreso(segmento.progresoM, segmento.longitudM)
    val marcas =
        remember(segmento.longitudM, segmento.sectoresM, segmento.microsectoresM, segmento.parciales) {
            marcasDeBarra(segmento.longitudM, segmento.sectoresM, segmento.microsectoresM, segmento.parciales)
        }
    val descripcion = stringResource(R.string.crono_barra_descripcion, (fraccion * PORCENTAJE).toInt())
    val colores = LocalColoresRally.current
    val neutro = ColoresGuiado.Texto
    val laton = ColoresGuiado.Laton
    Canvas(
        Modifier
            .width(ANCHO_BARRA + 12.dp)
            .height(alto)
            .testTag(ETIQUETA_CRONO_BARRA)
            .clearAndSetSemantics {
                contentDescription = descripcion
                progressBarRangeInfo = ProgressBarRangeInfo(fraccion, 0f..1f)
            },
    ) {
        val ancho = ANCHO_BARRA.toPx()
        val izquierda = (size.width - ancho) / 2
        val radio = CornerRadius(ancho / 2)
        drawRoundRect(neutro.copy(OPACIDAD_VIA), Offset(izquierda, 0f), Size(ancho, size.height), radio)
        val relleno = size.height * fraccion
        drawRoundRect(laton, Offset(izquierda, size.height - relleno), Size(ancho, relleno), radio)
        marcas.forEach { marca ->
            val y = size.height * (1f - marca.fraccion)
            val color = marca.signo?.let { colorSigno(it, colores, neutro) }
            if (marca.tipo == TipoCorte.SECTOR) {
                drawRect(color ?: neutro, Offset(0f, y - 1.5.dp.toPx()), Size(size.width, 3.dp.toPx()))
            } else {
                drawCircle(color ?: neutro.copy(OPACIDAD_MICRO), 2.5.dp.toPx(), Offset(size.width / 2, y))
            }
        }
    }
}
