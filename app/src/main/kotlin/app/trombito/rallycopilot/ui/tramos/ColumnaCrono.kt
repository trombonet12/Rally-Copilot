package app.trombito.rallycopilot.ui.tramos

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.comunidad.PuestoProvisional
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.tramos.ParcialCrono
import app.trombito.rallycopilot.domain.tramos.SegmentoVivo
import app.trombito.rallycopilot.domain.tramos.TipoCorte
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.domain.tramos.TipoSegmento
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.theme.ColoresRally
import app.trombito.rallycopilot.ui.theme.LimitarEscalaHud
import app.trombito.rallycopilot.ui.theme.LocalColoresRally
import app.trombito.rallycopilot.ui.theme.Movimiento
import app.trombito.rallycopilot.ui.theme.SobreMapa
import kotlin.math.roundToInt

/** La columna mínima del tramo en ruta guiada: una línea fina vertical con las marcas de sector y tu posición. */
const val ETIQUETA_CRONO_COLUMNA = "crono-columna"

/** Los datos del sector recién cerrado (parcial, delta y puesto): salen junto a su marca unos segundos y se retiran. */
const val ETIQUETA_CRONO_DATOS = "crono-datos"

/** Cuánto se queda en pantalla el parcial de un sector recién cerrado junto a su marca. */
internal const val DURACION_DATOS_SECTOR_MS = 4_500L

private const val OPACIDAD_VIA = 0.5f
private const val OPACIDAD_HALO = 0.5f
private const val PORCENTAJE = 100
private const val OPACIDAD_SECUNDARIO = 0.85f
private const val DESPLAZAMIENTO_DATOS = 4
private const val ESCALA_PUESTO = 0.8f
private val GROSOR_SECTOR = 3.5.dp
private val GROSOR_MICRO = 1.5.dp

/** Medidas de la columna en vertical y en apaisado (poca altura). */
private class MedidasColumna(
    val linea: Dp,
    val marca: Dp,
    val microMarca: Dp,
    val posicion: Dp,
    val fantasma: Dp,
    val datos: TextUnit,
)

private val NORMAL =
    MedidasColumna(linea = 5.dp, marca = 18.dp, microMarca = 8.dp, posicion = 7.dp, fantasma = 4.5.dp, datos = 17.sp)
private val COMPACTA =
    MedidasColumna(linea = 4.dp, marca = 14.dp, microMarca = 6.dp, posicion = 6.dp, fantasma = 4.dp, datos = 15.sp)

/** Ancho de la franja de la barra: da sitio a las marcas y al punto sin que toquen el borde. */
private val ANCHO_ZONA = 24.dp

/** Hueco sobre el primer y bajo el último extremo de la línea: por ahí asoman el punto y las marcas. */
private val MARGEN_BARRA = 8.dp

/** Alto que se supone si quien la pone no le da un hueco acotado (nunca pasa en la pantalla del mapa). */
private val ALTO_SIN_LIMITE = 220.dp

/**
 * El tramo (o subtramo) en ruta guiada, lo mínimo posible: una línea vertical fina pegada al borde izquierdo del mapa,
 * sin caja ni fondo, que ocupa casi todo el alto del hueco que le dan (centrada en él) y no tapa la maniobra ni la
 * carretera. Lleva una marca corta por cada fin de sector (del color de su delta una vez pasada), un punto con tu
 * posición (de abajo arriba, la meta arriba) y, si hay fantasma, un aro pequeño con el suyo. En reposo no hay cifras:
 * al cerrar un sector salen unos segundos junto a su marca el parcial, el delta con su color y, si hay grupo, el puesto
 * provisional, con una animación suave de entrada y de salida ([DURACION_DATOS_SECTOR_MS]). La meta y los parciales
 * completos van en el resumen final ([TarjetaMeta]). Tiempo y delta en vivo no se pintan, pero TalkBack puede leerlos.
 * Con [compacta] (apaisado, poca altura) las medidas son menores; el concepto es el mismo.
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
    val transcurrido = rememberTranscurridoMs(base, reloj, PERIODO_MINI_MS)
    val listo = !base.enMarcha
    val recursos = LocalContext.current.resources
    val deltas = DeltasCrono(segmento.deltaMs, segmento.deltaMediaMs)
    // Con la salida pendiente («LISTO») no hay celda en curso ni puesto que enseñar.
    val puesto = if (listo) null else LocalPuestoProvisional.current?.value
    val distanciaSubtramo =
        if (segmento.tipo == TipoSegmento.SUBTRAMO) FormatoEs.distancia(segmento.progresoM) else null
    val medidas = if (compacta) COMPACTA else NORMAL
    val sector = rememberSectorReciente(segmento, listo)
    LimitarEscalaHud {
        BoxWithConstraints(modifier.fillMaxHeight().testTag(ETIQUETA_CRONO_COLUMNA)) {
            val alto = if (constraints.hasBoundedHeight) maxHeight else ALTO_SIN_LIMITE
            // El cronómetro no se pinta, pero TalkBack lo lee desde aquí (el tiempo se pide al leerlo).
            Box(
                Modifier.size(1.dp).clearAndSetSemantics {
                    val cronometro = descripcionCronometro(recursos, transcurrido(), deltas, listo, distanciaSubtramo)
                    contentDescription = puesto?.let { "$cronometro. ${descripcionPuesto(recursos, it)}" } ?: cronometro
                },
            )
            BarraVertical(segmento, medidas)
            AnimatedVisibility(
                visible = sector.visible,
                modifier = Modifier.alineadoConMarca(sector.fraccion(segmento), alto, MARGEN_BARRA, ANCHO_ZONA + 2.dp),
                enter = entradaDatos,
                exit = salidaDatos,
            ) {
                sector.parcial?.let { DatosDeSector(it, puesto, medidas) }
            }
        }
    }
}

private val entradaDatos =
    fadeIn(tween(Movimiento.MEDIA)) + slideInHorizontally(tween(Movimiento.MEDIA)) { -it / DESPLAZAMIENTO_DATOS }
private val salidaDatos =
    fadeOut(tween(Movimiento.LARGA)) + slideOutHorizontally(tween(Movimiento.LARGA)) { -it / DESPLAZAMIENTO_DATOS }

/** El último sector cerrado y si sus datos están a la vista ahora. */
private class SectorReciente(
    val parcial: ParcialCrono?,
    val visible: Boolean,
) {
    fun fraccion(segmento: SegmentoVivo): Float =
        parcial?.let { fraccionProgreso(it.distanciaM, segmento.longitudM) } ?: 0f
}

/**
 * El sector recién cerrado durante [DURACION_DATOS_SECTOR_MS]; el que ya había al montar no sale. Los microsectores no
 * cuentan: la columna solo habla de sectores.
 */
@Composable
private fun rememberSectorReciente(
    segmento: SegmentoVivo,
    listo: Boolean,
): SectorReciente {
    val ultimo = remember(segmento.parciales) { segmento.parciales.lastOrNull { it.tipo == TipoCorte.SECTOR } }
    val inicial = remember { ultimo }
    var reciente by remember { mutableStateOf<ParcialCrono?>(null) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(ultimo, listo) {
        if (!listo && ultimo != null && ultimo != inicial) {
            reciente = ultimo
            visible = true
            esperarEnPrincipal(DURACION_DATOS_SECTOR_MS)
        }
        visible = false
    }
    return SectorReciente(reciente, visible)
}

/**
 * Coloca el contenido a la derecha de la barra, centrado en la altura de su marca y sin salirse del hueco. Mide el
 * hueco entero ([alto]) para que aparecer o desaparecer no mueva nada de alrededor.
 */
private fun Modifier.alineadoConMarca(
    fraccion: Float,
    alto: Dp,
    margen: Dp,
    inicio: Dp,
): Modifier =
    layout { medible, restricciones ->
        val colocable = medible.measure(restricciones.copy(minWidth = 0, minHeight = 0))
        val altoPx = alto.roundToPx()
        val margenPx = margen.roundToPx()
        val centro = margenPx + ((altoPx - 2 * margenPx) * (1f - fraccion)).roundToInt()
        val arriba = (centro - colocable.height / 2).coerceIn(0, (altoPx - colocable.height).coerceAtLeast(0))
        val inicioPx = inicio.roundToPx()
        layout(inicioPx + colocable.width, altoPx) { colocable.place(inicioPx, arriba) }
    }

/** Texto sin caja que se lee sobre el mapa claro y oscuro: color del tema y un halo suave del color del panel. */
@Composable
private fun estiloDatos(
    tamano: TextUnit,
    peso: FontWeight = FontWeight.Black,
): TextStyle {
    val halo = SobreMapa.panelOpaco
    return estiloCifras(tamano).copy(
        fontWeight = peso,
        shadow = Shadow(halo, Offset(0f, 1f), blurRadius = 8f),
    )
}

/** Lo que sale junto a la marca de un sector recién cerrado: su parcial, su delta con color y el puesto del grupo. */
@Composable
private fun DatosDeSector(
    parcial: ParcialCrono,
    puesto: PuestoProvisional?,
    medidas: MedidasColumna,
) {
    val recursos = LocalContext.current.resources
    val etiqueta = stringResource(R.string.crono_sector_etiqueta, parcial.numero)
    val cuerpo =
        parcial.diferenciaMs?.let { descripcionDelta(recursos, it) }
            ?: recursos.getString(
                R.string.crono_parcial_con_tiempo,
                etiqueta,
                descripcionTiempo(recursos, parcial.duracionMs),
            )
    val descripcion = recursos.getString(R.string.crono_sector_descripcion, parcial.numero, cuerpo)
    val texto = SobreMapa.texto
    Column(
        modifier =
            Modifier.testTag(ETIQUETA_CRONO_DATOS).clearAndSetSemantics {
                contentDescription = descripcion
                liveRegion = LiveRegionMode.Polite
            },
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                etiqueta,
                style = estiloDatos(medidas.datos, FontWeight.Bold),
                color = texto.copy(alpha = OPACIDAD_SECUNDARIO),
            )
            Text(
                formatearTiempo(parcial.duracionMs),
                style = estiloDatos(medidas.datos),
                color = texto,
                maxLines = 1,
                softWrap = false,
            )
            parcial.diferenciaMs?.let { delta ->
                Text(
                    "${flechaDelta(delta)} ${formatearDelta(delta)}".trim(),
                    style = estiloDatos(medidas.datos),
                    color = colorDeltaTema(delta),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.testTag(ETIQUETA_CRONO_DELTA),
                )
            }
        }
        puesto?.let { PuestoDiscreto(it, medidas.datos) }
    }
}

/** El puesto provisional del grupo en un renglón de texto sin recuadro: «P2 · +1,4». */
@Composable
private fun PuestoDiscreto(
    puesto: PuestoProvisional,
    tamano: TextUnit,
) {
    val pequeno = (tamano.value * ESCALA_PUESTO).sp
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.testTag(ETIQUETA_CRONO_PUESTO),
    ) {
        Text(
            stringResource(R.string.puesto_hud_puesto, puesto.puesto),
            style = estiloDatos(pequeno),
            color = Color(puesto.lider.color),
            maxLines = 1,
            softWrap = false,
        )
        Text(
            formatearDelta(puesto.diferenciaLiderMs),
            style = estiloDatos(pequeno),
            color = colorDeltaTema(puesto.diferenciaLiderMs),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Las marcas de la línea: un corte por cada fin de sector y de microsector del tramo (o del trozo del subtramo). */
internal fun marcasDeLinea(segmento: SegmentoVivo): List<MarcaBarra> =
    marcasDeBarra(segmento.longitudM, segmento.sectoresM, segmento.microsectoresM, segmento.parciales)

/**
 * La línea de progreso: una vía fina con un halo suave (para leerse sobre el mapa claro y el oscuro), el relleno del
 * acento hasta lo recorrido (cada trozo ya cerrado toma el color de su delta con la mejor pasada: verde más rápido,
 * rojo más lento), una marca larga y gruesa por cada fin de sector, otra corta y fina por cada microsector, el aro del
 * fantasma y el punto de tu posición.
 */
@Composable
private fun BarraVertical(
    segmento: SegmentoVivo,
    medidas: MedidasColumna,
) {
    val fraccion = fraccionProgreso(segmento.progresoM, segmento.longitudM)
    val marcas =
        remember(segmento.longitudM, segmento.sectoresM, segmento.microsectoresM, segmento.parciales) {
            marcasDeLinea(segmento).sortedBy { it.fraccion }
        }
    val fantasma =
        segmento.fantasmas
            .firstOrNull { it.tipo == TipoFantasma.RECORD }
            ?.let { fraccionProgreso(it.posicion.distanciaM, segmento.longitudM) }
    val descripcion = stringResource(R.string.crono_barra_descripcion, (fraccion * PORCENTAJE).toInt())
    val colores = LocalColoresRally.current
    val neutro = SobreMapa.texto
    val via = neutro.copy(OPACIDAD_VIA)
    val halo = SobreMapa.panelOpaco.copy(OPACIDAD_HALO)
    val acento = SobreMapa.acento
    val pincel = PincelLinea(via, halo, acento, neutro, colores)
    Canvas(
        Modifier
            .fillMaxHeight()
            .padding(vertical = MARGEN_BARRA)
            .width(ANCHO_ZONA)
            .testTag(ETIQUETA_CRONO_BARRA)
            .clearAndSetSemantics {
                contentDescription = descripcion
                progressBarRangeInfo = ProgressBarRangeInfo(fraccion, 0f..1f)
            },
    ) { dibujarLinea(medidas, pincel, marcas, fraccion, fantasma) }
}

/** Los colores de la línea, ya resueltos del tema. */
private class PincelLinea(
    val via: Color,
    val halo: Color,
    val acento: Color,
    val neutro: Color,
    val colores: ColoresRally,
)

private fun DrawScope.dibujarLinea(
    medidas: MedidasColumna,
    pincel: PincelLinea,
    marcas: List<MarcaBarra>,
    fraccion: Float,
    fantasma: Float?,
) {
    val via = pincel.via
    val halo = pincel.halo
    val acento = pincel.acento
    val neutro = pincel.neutro
    val colores = pincel.colores
    val x = size.width / 2
    val linea = medidas.linea.toPx()
    val fin = Offset(x, 0f)
    val inicio = Offset(x, size.height)

    fun y(f: Float) = size.height * (1f - f)
    drawLine(halo, inicio, fin, linea + 3.dp.toPx(), StrokeCap.Round)
    drawLine(via, inicio, fin, linea, StrokeCap.Round)
    if (fraccion > 0f) drawLine(acento, inicio, Offset(x, y(fraccion)), linea, StrokeCap.Round)
    // Lo ya cerrado, trozo a trozo (entre cortes consecutivos), con el color de su delta.
    var previa = 0f
    marcas.filter { it.fraccion <= fraccion }.forEach { marca ->
        val signo = marca.signo
        if (signo != null && signo != SignoDelta.IGUAL) {
            drawLine(colorSigno(signo, colores, neutro), Offset(x, y(previa)), Offset(x, y(marca.fraccion)), linea)
        }
        previa = marca.fraccion
    }
    marcas.forEach { marca ->
        val sector = marca.tipo == TipoCorte.SECTOR
        val medio = (if (sector) medidas.marca else medidas.microMarca).toPx() / 2
        val grosor = (if (sector) GROSOR_SECTOR else GROSOR_MICRO).toPx()
        val color = marca.signo?.let { colorSigno(it, colores, neutro) } ?: neutro
        val desde = Offset(x - medio, y(marca.fraccion))
        val hasta = Offset(x + medio, y(marca.fraccion))
        drawLine(halo, desde, hasta, grosor + 2.dp.toPx(), StrokeCap.Round)
        drawLine(color, desde, hasta, grosor, StrokeCap.Round)
    }
    fantasma?.let { f ->
        drawCircle(halo, medidas.fantasma.toPx() + 1.5.dp.toPx(), Offset(x, y(f)))
        drawCircle(neutro, medidas.fantasma.toPx(), Offset(x, y(f)), style = Stroke(2.dp.toPx()))
    }
    drawCircle(halo, medidas.posicion.toPx() + 2.dp.toPx(), Offset(x, y(fraccion)))
    drawCircle(acento, medidas.posicion.toPx(), Offset(x, y(fraccion)))
}
