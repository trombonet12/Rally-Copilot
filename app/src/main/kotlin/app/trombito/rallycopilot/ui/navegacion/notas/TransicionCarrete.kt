package app.trombito.rallycopilot.ui.navegacion.notas

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Duración total del cambio de nota (ms): corta, para que no distraiga conduciendo. */
internal const val DURACION_CAMBIO_NOTA_MS = 380

private const val FIN_SALIDA = 0.25f
private const val FIN_MOVIMIENTO = 0.55f
private const val INICIO_TEXTO = 0.5f
private const val FIN_TEXTO = 0.8f
private const val INICIO_ENTRADA = 0.6f
private val DESPLAZAMIENTO_SALIDA = 16.dp
private val DESPLAZAMIENTO_ENTRADA = 24.dp

/** `false` si el sistema pide quitar las animaciones (escala de animación a 0): el cambio de nota es inmediato. */
@Composable
internal fun rememberAnimarNotas(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
}

/** Tramo de la animación [0, 1] entre [desde] y [hasta], recortado. */
private fun tramo(
    p: Float,
    desde: Float,
    hasta: Float,
): Float = ((p - desde) / (hasta - desde)).coerceIn(0f, 1f)

/**
 * Las dos tarjetas del carrete. Si cambia la nota actual y la nueva es la que era la siguiente, se anima en unos
 * [DURACION_CAMBIO_NOTA_MS] ms: la actual se desvanece, la siguiente (compacta) se amplía y se desplaza a la izquierda
 * hasta la caja principal, ahí aparece su texto con un fundido y, por último, entra la nueva siguiente desde la derecha
 * (sin siguiente, la principal ocupa todo el ancho). Con [animar] `false` el cambio es directo. Si llega otro cambio
 * mientras anima, se salta al estado final y se anima el nuevo: no se pierde ninguna nota.
 */
@Composable
internal fun Carrete(
    estado: NotasUiState,
    compacta: Boolean,
    animar: Boolean = rememberAnimarNotas(),
) {
    val clave = estado.visibles.first().elemento
    val ahora by rememberUpdatedState(estado)
    val progreso = remember { Animatable(1f) }
    var anterior by remember { mutableStateOf(estado) }
    var partida by remember { mutableStateOf<NotasUiState?>(null) }
    LaunchedEffect(clave) {
        val previo = anterior
        anterior = ahora
        val avanza =
            animar && previo.visibles.first().elemento != clave && previo.visibles.getOrNull(1)?.elemento == clave
        if (avanza) {
            partida = previo
            progreso.snapTo(0f)
            progreso.animateTo(1f, tween(DURACION_CAMBIO_NOTA_MS, easing = LinearEasing))
        } else {
            progreso.snapTo(1f)
        }
        partida = null
    }
    val inicio = partida
    val animando by remember { derivedStateOf { progreso.value < 1f } }
    if (inicio != null && animando && inicio.visibles.getOrNull(1)?.elemento == clave) {
        EscenaDeCambio(inicio, estado, progreso, compacta)
    } else {
        CarreteEstable(estado, compacta)
    }
}

/**
 * El carrete en reposo: la actual (76 %) y la siguiente (24 %) en una fila; sin siguiente, la actual a todo el
 * ancho.
 */
@Composable
private fun CarreteEstable(
    estado: NotasUiState,
    compacta: Boolean,
) {
    val actual = estado.visibles.first()
    val siguiente = estado.visibles.getOrNull(1)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SEPARACION_TARJETAS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (siguiente == null) {
            TarjetaActual(actual, estado.simplificadas, compacta, Modifier.weight(1f), estado.grupos[actual.elemento])
        } else {
            TarjetaActual(
                actual,
                estado.simplificadas,
                compacta,
                Modifier.weight(PESO_ACTUAL),
                estado.grupos[actual.elemento],
            )
            TarjetaSiguiente(
                siguiente,
                estado.simplificadas,
                compacta,
                Modifier.weight(PESO_SIGUIENTE),
                estado.grupos[siguiente.elemento],
            )
        }
    }
}

/**
 * El fotograma intermedio del cambio. Todo se mueve en las fases de diseño y dibujo (sin recomponer): la tarjeta de la
 * actual que se va, la siguiente compacta que viaja y se ensancha hasta la caja principal, la tarjeta completa de la
 * nueva actual (a su ancho final, con el texto ya medido) que aparece al llegar, y la nueva siguiente que entra.
 */
@Composable
@Suppress("LongMethod") // las cuatro capas de un cambio de nota, cada una con su movimiento
private fun EscenaDeCambio(
    previo: NotasUiState,
    estado: NotasUiState,
    progreso: Animatable<Float, *>,
    compacta: Boolean,
) {
    val alto = altoTarjetasCarrete(compacta)
    val nuevaSiguiente = estado.visibles.getOrNull(1)
    BoxWithConstraints(Modifier.fillMaxWidth().height(alto)) {
        val anchoPrincipalAntes = (maxWidth - SEPARACION_TARJETAS) * PESO_ACTUAL
        val anchoSiguiente = (maxWidth - SEPARACION_TARJETAS) * PESO_SIGUIENTE
        val anchoPrincipalDespues = if (nuevaSiguiente != null) anchoPrincipalAntes else maxWidth
        val desdeX = (anchoPrincipalAntes + SEPARACION_TARJETAS)
        val salida = with(LocalDensity.current) { DESPLAZAMIENTO_SALIDA.toPx() }
        val entrada = with(LocalDensity.current) { DESPLAZAMIENTO_ENTRADA.toPx() }
        // 1. La actual que se va.
        TarjetaActual(
            visible = previo.visibles.first(),
            simplificadas = previo.simplificadas,
            compacta = compacta,
            grupo = previo.grupos[previo.visibles.first().elemento],
            modifier =
                Modifier.width(anchoPrincipalAntes).graphicsLayer {
                    val s = tramo(progreso.value, 0f, FIN_SALIDA)
                    alpha = 1f - s
                    translationX = -salida * s
                },
        )
        // 2. La siguiente compacta, que se amplía y se desplaza a la izquierda.
        val anchoFinalPx = with(LocalDensity.current) { anchoPrincipalDespues.roundToPx() }
        val anchoInicioPx = with(LocalDensity.current) { anchoSiguiente.roundToPx() }
        val xInicioPx = with(LocalDensity.current) { desdeX.roundToPx() }
        TarjetaSiguiente(
            visible = previo.visibles[1],
            simplificadas = previo.simplificadas,
            compacta = compacta,
            grupo = previo.grupos[previo.visibles[1].elemento],
            modifier =
                Modifier
                    .layout { medible, restricciones ->
                        val q = FastOutSlowInEasing.transform(tramo(progreso.value, 0f, FIN_MOVIMIENTO))
                        val ancho = anchoInicioPx + ((anchoFinalPx - anchoInicioPx) * q).roundToInt()
                        val x = (xInicioPx * (1f - q)).roundToInt()
                        val colocable = medible.measure(Constraints.fixed(ancho, restricciones.maxHeight))
                        layout(restricciones.maxWidth, colocable.height) { colocable.place(x, 0) }
                    }.graphicsLayer { alpha = 1f - tramo(progreso.value, INICIO_TEXTO, FIN_TEXTO) },
        )
        // 3. La nueva actual, completa, con su texto en un fundido rápido al llegar a la caja principal.
        TarjetaActual(
            visible = estado.visibles.first(),
            simplificadas = estado.simplificadas,
            compacta = compacta,
            grupo = estado.grupos[estado.visibles.first().elemento],
            modifier =
                Modifier.width(anchoPrincipalDespues).graphicsLayer {
                    alpha = tramo(progreso.value, INICIO_TEXTO, FIN_TEXTO)
                },
        )
        // 4. La nueva siguiente, que entra desde la derecha y de la nada.
        if (nuevaSiguiente != null) {
            TarjetaSiguiente(
                visible = nuevaSiguiente,
                simplificadas = estado.simplificadas,
                compacta = compacta,
                grupo = estado.grupos[nuevaSiguiente.elemento],
                modifier =
                    Modifier
                        .offset(x = desdeX)
                        .width(anchoSiguiente)
                        .graphicsLayer {
                            val e = tramo(progreso.value, INICIO_ENTRADA, 1f)
                            alpha = e
                            translationX = entrada * (1f - e)
                        },
            )
        }
    }
}
