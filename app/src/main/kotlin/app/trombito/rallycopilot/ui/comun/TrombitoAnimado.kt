package app.trombito.rallycopilot.ui.comun

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R

/** Etiqueta del Trombito cuando se pinta por capas y se mueve. */
const val ETIQUETA_TROMBITO_ANIMADO = "trombito_animado"

/** Etiqueta del Trombito cuando se pinta quieto (animaciones del sistema desactivadas). */
const val ETIQUETA_TROMBITO_ESTATICO = "trombito_estatico"

private val LADO_MASCOTA = 96.dp

// Todas las capas comparten el lienzo de 108 de los vectores: los pivotes se dan en esas unidades.
private const val LIENZO = 108f

// Saludando: la manopla flotante gira sobre su muñeca (93, 56) tres veces y descansa (grados sobre la pose quieta).
private const val DURACION_SALUDO_MS = 3000
private const val PIVOTE_MANO_X = 93f / LIENZO
private const val PIVOTE_MANO_Y = 56f / LIENZO
private val GUION_MANO =
    listOf(0 to 0f, 300 to -12f, 600 to 8f, 900 to -12f, 1200 to 8f, 1500 to -12f, 1900 to 0f, DURACION_SALUDO_MS to 0f)

// Bandera: los dos mástiles cruzados se balancean en oposición sobre la base (54, 70).
private const val DURACION_BANDERA_MS = 750
private const val BALANCEO_GRADOS = 4f
private const val PIVOTE_BANDERA_X = 54f / LIENZO
private const val PIVOTE_BANDERA_Y = 70f / LIENZO

// Dormido: respira (escala leve desde los pies) y las «z» suben y se desvanecen.
private const val DURACION_RESPIRO_MS = 1700
private const val ESCALA_RESPIRO = 1.035f
private const val PIVOTE_RESPIRO_Y = 0.85f
private const val DURACION_ZETAS_MS = 2800
private const val SUBIDA_ZETAS = 0.08f
private const val ENTRADA_ZETAS = 5f

/**
 * Trombito en la [pose] dada, cuadrado de [lado], con un bucle suave y discreto: el que saluda mueve la manopla, el de
 * la bandera la ondea y el dormido respira con «z» que suben. Pinta por capas (`mascota_*_cuerpo`, `_mano`…); con
 * [animar] en false (por defecto, si el sistema tiene las animaciones desactivadas) pinta la pose entera quieta.
 * Es decorativo: TalkBack lo salta. No usarlo sobre el mapa en marcha.
 */
@Composable
fun TrombitoAnimado(
    pose: PoseMascota,
    modifier: Modifier = Modifier,
    lado: Dp = LADO_MASCOTA,
    animar: Boolean = !rememberReducirMovimiento(),
) {
    if (!animar) {
        Image(
            painter = painterResource(pose.recurso),
            contentDescription = null,
            modifier = modifier.testTag(ETIQUETA_TROMBITO_ESTATICO).size(lado).clearAndSetSemantics {},
        )
        return
    }
    Box(modifier.testTag(ETIQUETA_TROMBITO_ANIMADO).size(lado).clearAndSetSemantics {}) {
        when (pose) {
            PoseMascota.SALUDANDO -> CapasSaludando()
            PoseMascota.BANDERA -> CapasBandera()
            PoseMascota.DORMIDO -> CapasDormido()
        }
    }
}

@Composable
private fun CapasSaludando() {
    val giro =
        rememberInfiniteTransition(label = "saludo").animateFloat(
            initialValue = 0f,
            targetValue = 0f,
            animationSpec =
                infiniteRepeatable(
                    keyframes {
                        durationMillis = DURACION_SALUDO_MS
                        for ((ms, grados) in GUION_MANO) grados at ms
                    },
                ),
            label = "mano",
        )
    Capa(R.drawable.mascota_saludando_cuerpo)
    Capa(R.drawable.mascota_saludando_mano) {
        transformOrigin = TransformOrigin(PIVOTE_MANO_X, PIVOTE_MANO_Y)
        rotationZ = giro.value
    }
}

@Composable
private fun CapasBandera() {
    val balanceo =
        rememberInfiniteTransition(label = "bandera").animateFloat(
            initialValue = -BALANCEO_GRADOS,
            targetValue = BALANCEO_GRADOS,
            animationSpec = vaiven(DURACION_BANDERA_MS),
            label = "balanceo",
        )
    val origen = TransformOrigin(PIVOTE_BANDERA_X, PIVOTE_BANDERA_Y)
    Capa(R.drawable.mascota_bandera_izquierda) {
        transformOrigin = origen
        rotationZ = balanceo.value
    }
    Capa(R.drawable.mascota_bandera_derecha) {
        transformOrigin = origen
        rotationZ = -balanceo.value
    }
    Capa(R.drawable.mascota_bandera_cuerpo)
}

@Composable
private fun CapasDormido() {
    val transicion = rememberInfiniteTransition(label = "dormido")
    val respiro = transicion.respiro()
    val zetas = transicion.progresoZetas()
    Capa(R.drawable.mascota_dormido_cuerpo) {
        transformOrigin = TransformOrigin(0.5f, PIVOTE_RESPIRO_Y)
        scaleX = respiro.value
        scaleY = respiro.value
    }
    Capa(R.drawable.mascota_dormido_zetas) {
        // Aparecen rápido, suben y se apagan al llegar arriba.
        val p = zetas.value
        translationY = -size.height * SUBIDA_ZETAS * p
        alpha = minOf(p * ENTRADA_ZETAS, 1f) * (1f - p)
    }
}

@Composable
private fun InfiniteTransition.respiro(): State<Float> =
    animateFloat(
        initialValue = 1f,
        targetValue = ESCALA_RESPIRO,
        animationSpec = vaiven(DURACION_RESPIRO_MS),
        label = "respiro",
    )

@Composable
private fun InfiniteTransition.progresoZetas(): State<Float> =
    animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(DURACION_ZETAS_MS, easing = LinearEasing)),
        label = "zetas",
    )

private fun vaiven(ms: Int) = infiniteRepeatable<Float>(tween(ms, easing = FastOutSlowInEasing), RepeatMode.Reverse)

/** Una capa del vector, a todo el lienzo; [transformar] se lee al dibujar, sin recomponer. */
@Composable
private fun Capa(
    @DrawableRes recurso: Int,
    transformar: GraphicsLayerScope.() -> Unit = {},
) {
    Image(
        painter = painterResource(recurso),
        contentDescription = null,
        modifier = Modifier.fillMaxSize().graphicsLayer(block = transformar),
    )
}
