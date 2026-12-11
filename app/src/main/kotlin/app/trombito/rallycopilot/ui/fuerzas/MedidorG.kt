package app.trombito.rallycopilot.ui.fuerzas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.fuerzas.FuerzaG
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.theme.Movimiento
import app.trombito.rallycopilot.ui.theme.RojoAcento
import app.trombito.rallycopilot.ui.theme.SobreMapa
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Etiqueta del medidor de fuerzas G del panel de conducción. */
const val ETIQUETA_MEDIDOR_G = "medidor-g"

/** Etiqueta de la bolita del medidor (su centro se desplaza con la fuerza). */
const val ETIQUETA_MEDIDOR_G_BOLITA = "medidor-g-bolita"

/** Etiqueta del medidor ampliado que crece sobre la hoja de conducción. */
const val ETIQUETA_MEDIDOR_G_AMPLIADO = "medidor-g-ampliado"

/** Fuerza (en g) a partir de la cual la bolita pasa al acento rojo. */
internal const val UMBRAL_ACENTO_G = 0.35f

/** Fuerza (en g) con la que la bolita llega al borde del medidor. */
internal const val ESCALA_MAXIMA_G = 1f

/** Mitad de la escala: el anillo interior del medidor. */
internal const val ANILLO_INTERIOR_G = 0.5f

/** Lado del medidor en el panel de conducción: el valor por defecto de `lado`. */
val LADO_MEDIDOR_G = 36.dp

/** Lado del medidor ampliado en vertical: sube desde el panel hasta unos 140 dp por encima de la hoja. */
val LADO_MEDIDOR_G_AMPLIADO = 140.dp

/** Lado del medidor ampliado en apaisado, donde sobra menos alto. */
val LADO_MEDIDOR_G_AMPLIADO_APAISADO = 112.dp

private val RADIO_BOLITA = 4.dp
private val GROSOR_TRAZO = 1.dp
private val HOLGURA_BORDE = 0.5.dp
private val LADO_CON_VALOR = 80.dp
private const val OPACIDAD_TRAZO = 0.55f
private const val OPACIDAD_CRUZ = 0.35f
private const val OPACIDAD_VALOR = 0.85f
private const val BAJO_DEL_VALOR = 0.14f
private const val TAMANO_VALOR_SP = 14

/**
 * La fuerza G de ahora para el medidor del panel, como estado (no valor): cambia ~10 veces por segundo y solo el
 * medidor lo lee, así que la raíz de la pantalla no se recompone con él. null = no se pinta el medidor.
 */
val LocalFuerzaG = staticCompositionLocalOf<State<FuerzaG?>?> { null }

/**
 * Si el medidor del panel está ampliado. Lo crea la pantalla del mapa: el medidor pequeño de la hoja lo conmuta con un
 * toque y el medidor grande ([MedidorGAmpliado]) crece sobre la hoja mientras está a `true`. Sin él (null) el medidor
 * del panel no es pulsable.
 */
@Stable
class EstadoMedidorG {
    var ampliado by mutableStateOf(false)
        private set

    /** Un toque: crece si estaba en su sitio y vuelve a su sitio si estaba ampliado. */
    fun alternar() {
        ampliado = !ampliado
    }

    /** Lo devuelve a su sitio. */
    fun reducir() {
        ampliado = false
    }
}

val LocalEstadoMedidorG = staticCompositionLocalOf<EstadoMedidorG?> { null }

/**
 * El medidor con la fuerza de [LocalFuerzaG]; no pinta nada sin ella (fuera de la conducción o sin datos). Con un
 * [LocalEstadoMedidorG] se puede tocar para ampliarlo (Compose da a todo lo pulsable un área táctil de 48 dp).
 */
@Composable
fun MedidorGEnVivo(modifier: Modifier = Modifier) {
    val fuerza = LocalFuerzaG.current?.value ?: return
    val estado = LocalEstadoMedidorG.current
    val gesto =
        if (estado != null) {
            val texto = if (estado.ampliado) R.string.fuerzas_medidor_reducir else R.string.fuerzas_medidor_ampliar
            Modifier.clickable(onClickLabel = stringResource(texto), role = Role.Button, onClick = estado::alternar)
        } else {
            Modifier
        }
    MedidorG(fuerza, modifier.then(gesto))
}

/**
 * El medidor ampliado: crece hacia arriba (desde abajo al centro) sobre la hoja de conducción cuando el medidor del
 * panel se toca, y otro toque en él lo devuelve a su sitio. Lo coloca la zona de abajo del mapa sobre la hoja, sin
 * tapar el banner ni el carrete de notas de arriba. [lado] es su diámetro.
 */
@Composable
fun MedidorGAmpliado(
    modifier: Modifier = Modifier,
    lado: Dp = LADO_MEDIDOR_G_AMPLIADO,
) {
    val estado = LocalEstadoMedidorG.current ?: return
    val fuerza = LocalFuerzaG.current?.value
    val origen = TransformOrigin(0.5f, 1f)
    val inicial = LADO_MEDIDOR_G / lado
    val crece = tween<Float>(Movimiento.MEDIA, easing = FastOutSlowInEasing)
    val mengua = tween<Float>(Movimiento.CORTA, easing = FastOutSlowInEasing)
    AnimatedVisibility(
        visible = estado.ampliado && fuerza != null,
        modifier = modifier,
        enter = fadeIn(tween(Movimiento.MEDIA)) + scaleIn(crece, initialScale = inicial, transformOrigin = origen),
        exit = fadeOut(tween(Movimiento.CORTA)) + scaleOut(mengua, targetScale = inicial, transformOrigin = origen),
    ) {
        val etiqueta = stringResource(R.string.fuerzas_medidor_reducir)
        MedidorG(
            fuerza = fuerza ?: FuerzaG(longitudinalG = 0f, lateralG = 0f, instanteMs = 0L),
            modifier = Modifier.clickable(onClickLabel = etiqueta, role = Role.Button, onClick = estado::reducir),
            lado = lado,
            etiqueta = ETIQUETA_MEDIDOR_G_AMPLIADO,
        )
    }
}

/**
 * Dónde va la bolita en el medidor, con el centro en (0, 0) y el borde en módulo 1: X es la fuerza lateral (positiva
 * a la derecha) e Y la longitudinal con el sentido de pantalla (Y positiva baja). Al frenar (longitudinal negativa)
 * la bolita sube y al acelerar baja, como en los juegos; más de [ESCALA_MAXIMA_G] se queda en el borde.
 */
internal fun posicionBolita(fuerza: FuerzaG): Offset {
    val x = fuerza.lateralG.finitaOCero() / ESCALA_MAXIMA_G
    val y = fuerza.longitudinalG.finitaOCero() / ESCALA_MAXIMA_G
    val modulo = hypot(x, y)
    return if (modulo > 1f) Offset(x / modulo, y / modulo) else Offset(x, y)
}

/** Módulo de la fuerza (en g) sobre el plano de la carretera. */
internal fun moduloG(fuerza: FuerzaG): Float = hypot(fuerza.lateralG.finitaOCero(), fuerza.longitudinalG.finitaOCero())

/** La fuerza llega al acento rojo: [UMBRAL_ACENTO_G] o más. */
internal fun enAcento(fuerza: FuerzaG): Boolean = moduloG(fuerza) >= UMBRAL_ACENTO_G

private fun Float.finitaOCero(): Float = if (isFinite()) this else 0f

/** La bolita y el resto de trazos crecen con el medidor: el de 36 dp es la referencia. */
private fun escalaDe(lado: Dp): Float = lado.value / LADO_MEDIDOR_G.value

/** Distancia (px) del centro al anillo de 1 g: la bolita, con su radio, no sale del círculo. */
private fun Density.recorridoPx(
    lado: Dp,
    radioBolita: Dp,
): Float = (lado / 2 - radioBolita - HOLGURA_BORDE).toPx()

/**
 * Medidor de fuerzas G: un círculo de [lado] con una cruz, anillos a 0,5 y 1 g y una bolita que se mueve con la
 * fuerza (X = lateral, Y = longitudinal: frenar la sube y acelerar la baja). Pasa al acento rojo desde
 * [UMBRAL_ACENTO_G]. Fondo y trazos siguen el tema ([SobreMapa]). Desde [LADO_CON_VALOR] enseña también el valor en g.
 * TalkBack lee una descripción breve y no anuncia los cambios. [etiqueta] es la de pruebas del círculo; la bolita lleva
 * la misma con «-bolita».
 */
@Composable
fun MedidorG(
    fuerza: FuerzaG,
    modifier: Modifier = Modifier,
    lado: Dp = LADO_MEDIDOR_G,
    etiqueta: String = ETIQUETA_MEDIDOR_G,
) {
    val destino = posicionBolita(fuerza)
    val x by animateFloatAsState(destino.x, tween(Movimiento.CORTA, easing = LinearOutSlowInEasing), label = "g-x")
    val y by animateFloatAsState(destino.y, tween(Movimiento.CORTA, easing = LinearOutSlowInEasing), label = "g-y")
    val normal = SobreMapa.acento
    val color by animateColorAsState(
        targetValue = if (enAcento(fuerza)) RojoAcento else normal,
        animationSpec = tween(Movimiento.CORTA),
        label = "g-color",
    )
    val fondo = SobreMapa.panelOpaco
    val trazo = SobreMapa.textoSecundario
    val escala = escalaDe(lado)
    val radioBolita = RADIO_BOLITA * escala
    val grosorTrazo = GROSOR_TRAZO * escala.coerceAtMost(MAX_ESCALA_TRAZO)
    val recorrido = with(LocalDensity.current) { recorridoPx(lado, radioBolita) }
    val descripcion =
        stringResource(R.string.fuerzas_medidor_descripcion, FormatoEs.decimal(moduloG(fuerza).toDouble(), 1))
    Box(
        modifier =
            modifier
                .size(lado)
                .testTag(etiqueta)
                .semantics { contentDescription = descripcion },
        contentAlignment = Alignment.Center,
    ) {
        FondoMedidorG(recorrido, grosorTrazo, fondo, trazo)
        if (lado >= LADO_CON_VALOR) {
            Text(
                text = stringResource(R.string.fuerzas_medidor_valor, FormatoEs.decimal(moduloG(fuerza).toDouble(), 1)),
                color = trazo.copy(alpha = OPACIDAD_VALOR),
                fontSize = TAMANO_VALOR_SP.sp,
                fontWeight = FontWeight.SemiBold,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = lado * BAJO_DEL_VALOR)
                        .clearAndSetSemantics {},
            )
        }
        Box(
            Modifier
                .offset { IntOffset((x * recorrido).roundToInt(), (y * recorrido).roundToInt()) }
                .size(radioBolita * 2)
                .background(color, CircleShape)
                .testTag("$etiqueta-bolita"),
        )
    }
}

/** El círculo, la cruz y los dos anillos (0,5 y 1 g); [radio1g] es la distancia en px del centro al anillo de 1 g. */
@Composable
private fun FondoMedidorG(
    radio1g: Float,
    grosorTrazo: Dp,
    fondo: Color,
    trazo: Color,
) {
    Canvas(Modifier.fillMaxSize()) {
        val grosor = grosorTrazo.toPx()
        val cruz = trazo.copy(alpha = OPACIDAD_CRUZ)
        drawCircle(color = fondo)
        drawLine(cruz, Offset(center.x - radio1g, center.y), Offset(center.x + radio1g, center.y), strokeWidth = grosor)
        drawLine(cruz, Offset(center.x, center.y - radio1g), Offset(center.x, center.y + radio1g), strokeWidth = grosor)
        val anillo = trazo.copy(alpha = OPACIDAD_TRAZO)
        drawCircle(anillo, radio1g * ANILLO_INTERIOR_G / ESCALA_MAXIMA_G, style = Stroke(grosor))
        drawCircle(anillo, radio1g, style = Stroke(grosor))
    }
}

/** Los trazos no engordan sin límite al ampliar: como mucho el doble de grosor. */
private const val MAX_ESCALA_TRAZO = 2f
