package app.trombito.rallycopilot.ui.fuerzas

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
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

/** Fuerza (en g) a partir de la cual la bolita pasa al acento rojo. */
internal const val UMBRAL_ACENTO_G = 0.35f

/** Fuerza (en g) con la que la bolita llega al borde del medidor. */
internal const val ESCALA_MAXIMA_G = 1f

/** Mitad de la escala: el anillo interior del medidor. */
internal const val ANILLO_INTERIOR_G = 0.5f

/** Lado del medidor en el panel de conducción. */
val LADO_MEDIDOR_G = 36.dp

private val RADIO_BOLITA = 4.dp
private val GROSOR_TRAZO = 1.dp
private val HOLGURA_BORDE = 0.5.dp
private const val OPACIDAD_TRAZO = 0.55f
private const val OPACIDAD_CRUZ = 0.35f

/**
 * La fuerza G de ahora para el medidor del panel, como estado (no valor): cambia ~10 veces por segundo y solo el
 * medidor lo lee, así que la raíz de la pantalla no se recompone con él. null = no se pinta el medidor.
 */
val LocalFuerzaG = staticCompositionLocalOf<State<FuerzaG?>?> { null }

/** El medidor con la fuerza de [LocalFuerzaG]; no pinta nada sin ella (fuera de la conducción o sin datos). */
@Composable
fun MedidorGEnVivo(modifier: Modifier = Modifier) {
    val fuerza = LocalFuerzaG.current?.value ?: return
    MedidorG(fuerza, modifier)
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

/** Distancia (px) del centro al anillo de 1 g: la bolita, con su radio, no sale del círculo. */
private fun Density.recorridoPx(): Float = (LADO_MEDIDOR_G / 2 - RADIO_BOLITA - HOLGURA_BORDE).toPx()

/**
 * Medidor de fuerzas G: un círculo con una cruz, anillos a 0,5 y 1 g y una bolita que se mueve con la fuerza (X =
 * lateral, Y = longitudinal: frenar la sube y acelerar la baja). Pasa al acento rojo desde [UMBRAL_ACENTO_G]. Fondo y
 * trazos siguen el tema ([SobreMapa]). TalkBack lee una descripción breve y no anuncia los cambios.
 */
@Composable
fun MedidorG(
    fuerza: FuerzaG,
    modifier: Modifier = Modifier,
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
    val recorrido = with(LocalDensity.current) { recorridoPx() }
    val descripcion =
        stringResource(R.string.fuerzas_medidor_descripcion, FormatoEs.decimal(moduloG(fuerza).toDouble(), 1))
    Box(
        modifier =
            modifier
                .size(LADO_MEDIDOR_G)
                .testTag(ETIQUETA_MEDIDOR_G)
                .semantics { contentDescription = descripcion },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val radio1g = recorridoPx()
            val grosor = GROSOR_TRAZO.toPx()
            drawCircle(color = fondo)
            drawLine(
                trazo.copy(alpha = OPACIDAD_CRUZ),
                Offset(center.x - radio1g, center.y),
                Offset(center.x + radio1g, center.y),
                strokeWidth = grosor,
            )
            drawLine(
                trazo.copy(alpha = OPACIDAD_CRUZ),
                Offset(center.x, center.y - radio1g),
                Offset(center.x, center.y + radio1g),
                strokeWidth = grosor,
            )
            val anillo = trazo.copy(alpha = OPACIDAD_TRAZO)
            drawCircle(anillo, radio1g * ANILLO_INTERIOR_G / ESCALA_MAXIMA_G, style = Stroke(grosor))
            drawCircle(anillo, radio1g, style = Stroke(grosor))
        }
        Box(
            Modifier
                .offset { IntOffset((x * recorrido).roundToInt(), (y * recorrido).roundToInt()) }
                .size(RADIO_BOLITA * 2)
                .background(color, CircleShape)
                .testTag(ETIQUETA_MEDIDOR_G_BOLITA),
        )
    }
}
