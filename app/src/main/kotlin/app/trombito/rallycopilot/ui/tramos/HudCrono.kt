package app.trombito.rallycopilot.ui.tramos

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.tramos.ParcialCrono
import app.trombito.rallycopilot.domain.tramos.SegmentoVivo
import app.trombito.rallycopilot.domain.tramos.TipoCorte
import app.trombito.rallycopilot.domain.tramos.TipoSegmento
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.maniobras.ParalelogramoShape
import app.trombito.rallycopilot.ui.navegacion.guiado.ColoresGuiado
import app.trombito.rallycopilot.ui.theme.LimitarEscalaHud

const val ETIQUETA_CRONO_HUD = "crono-hud"
const val ETIQUETA_CRONO_TIEMPO = "crono-tiempo"
const val ETIQUETA_CRONO_DELTA = "crono-delta"

/** Delta pequeño secundario contra la pasada media («Ø ▼ −0,4»); solo con media (dos o más pasadas). */
const val ETIQUETA_CRONO_DELTA_MEDIA = "crono-delta-media"
const val ETIQUETA_CRONO_BARRA = "crono-barra"

/** Rótulo del trozo: «Subtramo · 2,4 km» o el nombre del tramo. */
const val ETIQUETA_CRONO_ROTULO = "crono-rotulo"

/** Parcial ya cerrado: `crono-parcial-S1`, `crono-parcial-M2`. */
const val ETIQUETA_CRONO_PARCIAL_PREFIJO = "crono-parcial-"

/** «Fin de tramo en 800 m» / «Meta». */
const val ETIQUETA_CRONO_FIN_TRAMO = "crono-fin-tramo"

/**
 * Metros hasta la meta más próxima por delante en el camino (la que da `TramosEnCamino`); null si no hay o donde no
 * se da. Es el estado, no el valor: lo lee solo el HUD y la raíz de la pantalla no se recompone con él. El HUD lo usa
 * solo si el propio cronómetro no conoce lo que falta (subtramo sin referencia).
 */
val LocalFinDeTramoM = staticCompositionLocalOf<State<Double?>?> { null }

/** Envuelve al parcial recién cortado mientras está destacado. */
const val ETIQUETA_CRONO_DESTACADO = "crono-destacado"

private const val OPACIDAD_FONDO = 0.94f
private const val OPACIDAD_BORDE = 0.7f
private const val OPACIDAD_VIA = 0.18f
private const val OPACIDAD_MICRO = 0.55f
private const val OPACIDAD_ETIQUETA = 0.85f
private const val ESCALA_DESTACADO = 1.12f
private const val PORCENTAJE = 100
private val FONDO_PARCIAL = Color(0xFF22252A)

/** Gris azulado de la media: el mismo que el del coche fantasma de la media en el mapa. */
private val COLOR_MEDIA = Color(0xFF8FA6C4)

/** Medidas del HUD en vertical y en horizontal compacto. */
private class MedidasHud(
    val tiempo: TextUnit,
    val delta: TextUnit,
    val deltaMedia: TextUnit,
    val parcial: TextUnit,
    val barra: Dp,
    val sesgo: Dp,
    val compacto: Boolean,
) {
    val anchoDelta: Dp get() = if (compacto) 76.dp else 104.dp
    val rotulo: TextUnit get() = if (compacto) 12.sp else 14.sp
}

private val NORMAL =
    MedidasHud(
        tiempo = 40.sp,
        delta = 28.sp,
        deltaMedia = 14.sp,
        parcial = 16.sp,
        barra = 10.dp,
        sesgo = 10.dp,
        compacto = false,
    )
private val COMPACTO =
    MedidasHud(
        tiempo = 30.sp,
        delta = 22.sp,
        deltaMedia = 12.sp,
        parcial = 14.sp,
        barra = 8.dp,
        sesgo = 6.dp,
        compacto = true,
    )

internal fun estiloCifras(tamano: TextUnit) =
    TextStyle(
        fontSize = tamano,
        fontWeight = FontWeight.Black,
        fontStyle = FontStyle.Italic,
        fontFeatureSettings = "tnum",
    )

/**
 * HUD de retransmisión de un tramo conocido (con mejor pasada) o de un subtramo en marcha (el mismo panel para los
 * dos; el subtramo lleva el rótulo «Subtramo · x km» y los cortes del tramo de su referencia): cronómetro grande,
 * delta en vivo (verde si va más rápido que la mejor pasada, rojo si más lento), barra de progreso con las marcas de
 * sectores y microsectores y los parciales de sector ya pasados. El parcial recién cortado destaca
 * [DURACION_PARCIAL_DESTACADO_MS]. En apaisado ([compacto]) cronómetro, delta y parciales van en una fila sobre la
 * barra. No pinta nada sin tramo ni subtramo. [reloj] es el reloj de pared (ms epoch) con el que el cronómetro sigue
 * contando entre fijaciones. El escalado de la fuente del sistema se limita a 1,3 ([LimitarEscalaHud]).
 */
@Composable
fun HudCrono(
    crono: CronoEnCurso,
    modifier: Modifier = Modifier,
    compacto: Boolean = false,
    reloj: () -> Long = System::currentTimeMillis,
) {
    val segmento = crono.segmento ?: return
    val medidas = if (compacto) COMPACTO else NORMAL
    // El subtramo cuenta desde su propio inicio, no desde la salida de la conducción.
    val base =
        remember(crono, segmento.tipo, segmento.transcurridoMs) {
            if (segmento.tipo == TipoSegmento.SUBTRAMO) {
                crono.copy(transcurridoMs = segmento.transcurridoMs, resultado = null, enMarcha = true)
            } else {
                crono
            }
        }
    val transcurrido = rememberTranscurridoMs(base, reloj, PERIODO_HUD_MS)
    LimitarEscalaHud { ContenidoHud(segmento, !base.enMarcha, transcurrido, modifier, medidas) }
}

@Composable
private fun ContenidoHud(
    segmento: SegmentoVivo,
    listo: Boolean,
    transcurrido: () -> Long,
    modifier: Modifier,
    medidas: MedidasHud,
) {
    val compacto = medidas.compacto
    val destacado = rememberParcialDestacado(segmento.ultimaMarca)
    val forma = ParalelogramoShape(medidas.sesgo)
    val parciales: @Composable () -> Unit = {
        Parciales(
            parciales = segmento.parciales.filter { it.tipo == TipoCorte.SECTOR },
            destacado = destacado,
            medidas = medidas,
        )
    }
    val distancia = FormatoEs.distancia(segmento.progresoM)
    val rotulo =
        when {
            segmento.tipo == TipoSegmento.SUBTRAMO -> stringResource(R.string.subtramo_hud_titulo, distancia)
            else -> segmento.nombre?.let { rotuloCompacto(it, compacto) }
        }
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .testTag(ETIQUETA_CRONO_HUD)
                .background(ColoresGuiado.Carbon.copy(OPACIDAD_FONDO), forma)
                .border(2.dp, ColoresGuiado.Laton.copy(OPACIDAD_BORDE), forma)
                .padding(horizontal = medidas.sesgo + 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        RotuloYFin(rotulo, segmento.restanteM ?: LocalFinDeTramoM.current?.value, medidas.rotulo, compacto)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TiempoYDelta(
                transcurrido,
                segmento.deltaMs,
                segmento.deltaMediaMs,
                medidas,
                if (compacto) Modifier else Modifier.weight(1f),
                listo = listo,
                distanciaSubtramo = if (segmento.tipo == TipoSegmento.SUBTRAMO) distancia else null,
            )
            if (compacto) Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { parciales() }
        }
        BarraTramo(segmento, medidas)
        if (!compacto) parciales()
    }
}

/**
 * Cronómetro grande y delta en vivo, con una sola descripción para TalkBack (sin región viva: cambia sin parar). El
 * tiempo llega como función: solo [TiempoVivo] y la descripción semántica lo leen, así el HUD no se recompone con cada
 * décima.
 */
@Composable
@Suppress("LongParameterList") // estado ya resuelto por el llamador
private fun TiempoYDelta(
    transcurridoMs: () -> Long,
    deltaMs: Long?,
    deltaMediaMs: Long?,
    medidas: MedidasHud,
    modifier: Modifier,
    listo: Boolean = false,
    distanciaSubtramo: String? = null,
) {
    val recursos = LocalContext.current.resources
    val alfa = if (listo) rememberAlfaListo() else 1f
    Row(
        modifier =
            modifier.clearAndSetSemantics {
                contentDescription =
                    descripcionCronometro(recursos, transcurridoMs(), deltaMs, listo, distanciaSubtramo, deltaMediaMs)
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (medidas.compacto) Arrangement.spacedBy(10.dp) else Arrangement.SpaceBetween,
    ) {
        TiempoVivo(transcurridoMs, listo, medidas.tiempo, Modifier.alpha(alfa).testTag(ETIQUETA_CRONO_TIEMPO))
        DeltasHud(deltaMs, deltaMediaMs, medidas)
    }
}

/**
 * El delta principal (contra el récord) y, con media, el pequeño contra la media «Ø»: debajo del principal en vertical
 * y a su izquierda en horizontal compacto (donde sobra ancho y falta alto).
 */
@Composable
private fun DeltasHud(
    deltaMs: Long?,
    deltaMediaMs: Long?,
    medidas: MedidasHud,
) {
    val principal: @Composable () -> Unit = {
        PildoraDelta(deltaMs, medidas.delta, medidas.anchoDelta, medidas.sesgo / 2)
    }
    if (deltaMediaMs == null) {
        principal()
        return
    }
    val media: @Composable () -> Unit = { PildoraDeltaMedia(deltaMediaMs, medidas.deltaMedia, medidas.sesgo / 2) }
    if (medidas.compacto) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            media()
            principal()
        }
    } else {
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            principal()
            media()
        }
    }
}

/**
 * El delta contra la pasada media, pequeño: «Ø» en el gris azulado de la media y el valor con su flecha en verde o rojo
 * (▼ más rápido que la media, ▲ más lento).
 */
@Composable
internal fun PildoraDeltaMedia(
    deltaMs: Long,
    tamano: TextUnit,
    sesgo: Dp,
) {
    val color = colorDelta(deltaMs)
    val forma = ParalelogramoShape(sesgo)
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .border(1.dp, COLOR_MEDIA.copy(OPACIDAD_BORDE), forma)
                .padding(horizontal = 8.dp, vertical = 1.dp)
                .testTag(ETIQUETA_CRONO_DELTA_MEDIA),
    ) {
        Text(
            text = stringResource(R.string.crono_media_simbolo),
            style = estiloCifras(tamano),
            color = COLOR_MEDIA,
            maxLines = 1,
            softWrap = false,
        )
        Text(
            text = "${flechaDelta(deltaMs)} ${formatearDelta(deltaMs)}".trim(),
            style = estiloCifras(tamano),
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** La cifra del cronómetro: lee el tiempo aquí, en su propio ámbito, y es lo único que se recompone con él. */
@Composable
private fun TiempoVivo(
    transcurridoMs: () -> Long,
    listo: Boolean,
    tamano: TextUnit,
    modifier: Modifier,
) {
    Text(
        text = if (listo) stringResource(R.string.crono_listo) else formatearTiempo(transcurridoMs()),
        style = estiloCifras(tamano),
        color = ColoresGuiado.Texto,
        maxLines = 1,
        softWrap = false,
        modifier = modifier,
    )
}

/**
 * El delta como texto con signo y flecha (▼ a favor, ▲ en contra), en verde o rojo sin relleno; solo un borde fino del
 * mismo color. Sin delta, un guion neutro.
 */
@Composable
internal fun PildoraDelta(
    deltaMs: Long?,
    tamano: TextUnit,
    anchoMinimo: Dp,
    sesgo: Dp,
    etiqueta: String = ETIQUETA_CRONO_DELTA,
) {
    val color = if (deltaMs == null) ColoresGuiado.Texto.copy(alpha = OPACIDAD_ETIQUETA) else colorDelta(deltaMs)
    val forma = ParalelogramoShape(sesgo)
    val texto =
        if (deltaMs == null) {
            stringResource(R.string.crono_sin_delta)
        } else {
            "${flechaDelta(deltaMs)} ${formatearDelta(deltaMs)}".trim()
        }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .defaultMinSize(minWidth = anchoMinimo)
                .border(1.dp, color.copy(OPACIDAD_BORDE), forma)
                .padding(horizontal = 12.dp, vertical = 2.dp)
                .testTag(etiqueta),
    ) {
        Text(
            text = texto,
            style = estiloCifras(tamano),
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** El parcial recién cortado, durante [DURACION_PARCIAL_DESTACADO_MS]; el que ya había al montar no se destaca. */
@Composable
private fun rememberParcialDestacado(ultima: ParcialCrono?): ParcialCrono? {
    val inicial = remember { ultima }
    var destacado by remember { mutableStateOf<ParcialCrono?>(null) }
    LaunchedEffect(ultima) {
        if (ultima != null && ultima != inicial) {
            destacado = ultima
            esperarEnPrincipal(DURACION_PARCIAL_DESTACADO_MS)
            destacado = null
        }
    }
    return destacado
}

/** Parciales de sector ya pasados (S1 −0,3 · S2 +1,2…); un microsector recién cortado va al final unos segundos. */
@Composable
private fun Parciales(
    parciales: List<ParcialCrono>,
    destacado: ParcialCrono?,
    medidas: MedidasHud,
) {
    val extra = destacado?.takeIf { it.tipo == TipoCorte.MICROSECTOR }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        (parciales + listOfNotNull(extra)).forEach { parcial ->
            ChipParcial(parcial, parcial == destacado, medidas)
        }
    }
}

@Composable
private fun ChipParcial(
    parcial: ParcialCrono,
    destacado: Boolean,
    medidas: MedidasHud,
) {
    val recursos = LocalContext.current.resources
    val sector = parcial.tipo == TipoCorte.SECTOR
    val etiqueta =
        stringResource(if (sector) R.string.crono_sector_etiqueta else R.string.crono_micro_etiqueta, parcial.numero)
    val color = colorParcial(parcial.diferenciaMs)
    val valor = parcial.diferenciaMs?.let(::formatearDelta) ?: formatearTiempo(parcial.duracionMs, conDecimas = false)
    val cuerpo =
        parcial.diferenciaMs?.let { descripcionDelta(recursos, it) }
            ?: recursos.getString(
                R.string.crono_parcial_con_tiempo,
                etiqueta,
                descripcionTiempo(recursos, parcial.duracionMs),
            )
    val descripcion =
        recursos.getString(
            if (sector) R.string.crono_sector_descripcion else R.string.crono_micro_descripcion,
            parcial.numero,
            cuerpo,
        )
    val escala by animateFloatAsState(if (destacado) ESCALA_DESTACADO else 1f, label = "parcial")
    val forma = RoundedCornerShape(6.dp)
    val nodo =
        Modifier
            .graphicsLayer {
                scaleX = escala
                scaleY = escala
            }.background(if (destacado) color else FONDO_PARCIAL, forma)
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .testTag(ETIQUETA_CRONO_PARCIAL_PREFIJO + etiqueta)
            .clearAndSetSemantics {
                contentDescription = descripcion
                if (destacado) liveRegion = LiveRegionMode.Polite
            }
    val contenido: @Composable () -> Unit = {
        Row(
            modifier = nodo,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = etiqueta,
                style = estiloCifras(medidas.parcial).copy(fontWeight = FontWeight.Bold),
                color = if (destacado) ColoresGuiado.Carbon else ColoresGuiado.Texto.copy(alpha = OPACIDAD_ETIQUETA),
            )
            Text(
                text = valor,
                style = estiloCifras(medidas.parcial),
                color = if (destacado) ColoresGuiado.Carbon else color,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
    if (destacado) Box(Modifier.testTag(ETIQUETA_CRONO_DESTACADO)) { contenido() } else contenido()
}

/**
 * Barra de progreso del tramo: relleno de latón hasta lo recorrido, un corte alto por cada fin de sector y un punto por
 * cada fin de microsector. Los ya pasados toman el color de su diferencia con la mejor pasada.
 */
@Composable
private fun BarraTramo(
    segmento: SegmentoVivo,
    medidas: MedidasHud,
) {
    val fraccion = fraccionProgreso(segmento.progresoM, segmento.longitudM)
    val marcas =
        remember(segmento.longitudM, segmento.sectoresM, segmento.microsectoresM, segmento.parciales) {
            marcasDeBarra(segmento.longitudM, segmento.sectoresM, segmento.microsectoresM, segmento.parciales)
        }
    val descripcion = stringResource(R.string.crono_barra_descripcion, (fraccion * PORCENTAJE).toInt())
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(medidas.barra + 6.dp)
            .testTag(ETIQUETA_CRONO_BARRA)
            .clearAndSetSemantics {
                contentDescription = descripcion
                progressBarRangeInfo = ProgressBarRangeInfo(fraccion, 0f..1f)
            },
    ) {
        val alto = medidas.barra.toPx()
        val arriba = (size.height - alto) / 2
        val radio = CornerRadius(alto / 2)
        drawRoundRect(Color.White.copy(OPACIDAD_VIA), Offset(0f, arriba), Size(size.width, alto), radio)
        drawRoundRect(ColoresGuiado.Laton, Offset(0f, arriba), Size(size.width * fraccion, alto), radio)
        marcas.forEach { marca ->
            val x = size.width * marca.fraccion
            val color = marca.signo?.let { colorSigno(it) }
            if (marca.tipo == TipoCorte.SECTOR) {
                drawRect(color ?: Color.White, Offset(x - 1.5.dp.toPx(), 0f), Size(3.dp.toPx(), size.height))
            } else {
                drawCircle(color ?: Color.White.copy(OPACIDAD_MICRO), 2.5.dp.toPx(), Offset(x, size.height / 2))
            }
        }
    }
}
