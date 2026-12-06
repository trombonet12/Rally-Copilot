package app.trombito.rallycopilot.ui.tramos

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.tramos.ResultadoCrono

/**
 * Abre el análisis de una pasada (tramo y número de pasada) desde la tarjeta de meta; null donde no hay a dónde
 * navegar. Lo da la ruta del mapa: así no hay que pasarlo por todas las capas de la pantalla.
 */
val LocalAbrirAnalisis = staticCompositionLocalOf<((tramoId: String, pasadaId: Long) -> Unit)?> { null }

/**
 * Lo que la salida manual necesita de fuera: [onDecir] hace que el copiloto diga una palabra de la cuenta atrás y
 * [onSalida] da la salida del cronómetro. Lo da la ruta del mapa.
 */
class AccionesSalidaCrono(
    val onDecir: (String) -> Unit,
    val onSalida: () -> Unit,
)

/** Acciones de la salida manual; null donde no hay conducción a la que dar la salida (sin botón de salida). */
val LocalAccionesSalidaCrono = staticCompositionLocalOf<AccionesSalidaCrono?> { null }

/**
 * Cómo se pinta el panel del tramo cuando hay HUD: [COMPLETO] es el HUD de siempre (cronómetro, delta, media, barra y
 * parciales); [LIBRE] es el mismo HUD compacto y sin parciales ni media, en el hueco del banner de maniobra del modo
 * libre; [GUIADO] es la columna mínima vertical del borde izquierdo que no tapa la maniobra ni la carretera.
 */
enum class EstiloCrono { COMPLETO, LIBRE, GUIADO }

/** El estilo con el que [CronoSuperior] pinta el HUD si no se le dice otro: lo fija el mapa según el modo. */
val LocalEstiloCrono = staticCompositionLocalOf { EstiloCrono.COMPLETO }

/**
 * Lo que el cronómetro pone arriba del mapa, bajo el banner de maniobra, la franja de notas y el banner de alerta: el
 * mismo HUD completo para un tramo conocido (con mejor pasada) y para un subtramo en marcha, la tarjeta de meta unos
 * segundos al cruzarla y la tarjeta del último subtramo cerrado durante [DURACION_TARJETA_SUBTRAMO_MS]; en cualquier
 * otro caso nada (con un tramo nuevo o sin tramo solo hay [CronometroMini] en el panel inferior). Con [compacto]
 * (apaisado) todo es más bajo.
 */
@Composable
fun CronoSuperior(
    crono: CronoEnCurso?,
    modifier: Modifier = Modifier,
    compacto: Boolean = false,
    reloj: () -> Long = System::currentTimeMillis,
    estilo: EstiloCrono = LocalEstiloCrono.current,
) {
    val resultado = crono?.resultado
    when {
        crono == null -> Unit
        resultado != null -> MetaTemporal(resultado, compacto, modifier)
        else -> CronoEnMarcha(crono, modifier, compacto, reloj, estilo)
    }
}

/** El HUD del tramo o subtramo en marcha y la tarjeta del último subtramo cerrado, según el [estilo]. */
@Composable
private fun CronoEnMarcha(
    crono: CronoEnCurso,
    modifier: Modifier,
    compacto: Boolean,
    reloj: () -> Long,
    estilo: EstiloCrono,
) {
    val hud = vistaCrono(crono) == VistaCrono.HUD
    val tarjeta = rememberSubtramoReciente(crono.ultimoSubtramo, reloj)
    if (!hud && tarjeta == null) return
    if (estilo == EstiloCrono.GUIADO) {
        // La columna ocupa el alto del hueco que le dan; la tarjeta del subtramo va junto a ella, arriba.
        Box(modifier) {
            if (hud) ColumnaCrono(crono, Modifier, compacto, reloj)
            if (tarjeta != null) {
                TarjetaSubtramo(tarjeta, compacta = true, modifier = Modifier.padding(start = ANCHO_BARRA_GUIADO))
            }
        }
    } else {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (hud) {
                if (estilo == EstiloCrono.COMPLETO) {
                    HudCrono(crono, Modifier, compacto, reloj)
                } else {
                    HudCrono(crono, Modifier, compacto = true, reloj = reloj, resumido = true)
                }
            }
            if (tarjeta != null) TarjetaSubtramo(tarjeta, compacta = compacto || estilo != EstiloCrono.COMPLETO)
        }
    }
}

/** Lo que se aparta la tarjeta del subtramo del borde para no taparse con la línea de la columna guiada. */
private val ANCHO_BARRA_GUIADO = 28.dp

/**
 * El cronómetro pequeño del panel inferior: solo sin tramo conocido y mientras no haya resultado de meta. Con la
 * salida manual pendiente añade el botón de icono de salida, que abre la [CuentaAtras] (si [LocalAccionesSalidaCrono]
 * la permite); la cuenta atrás se retira sola al acabar o al tocar fuera.
 */
@Composable
fun CronoMiniEnPanel(
    crono: CronoEnCurso?,
    modifier: Modifier = Modifier,
    reloj: () -> Long = System::currentTimeMillis,
    escala: EscalaCronoMini = EscalaCronoMini.NORMAL,
) {
    if (crono != null && crono.resultado == null && vistaCrono(crono) == VistaCrono.MINI) {
        val acciones = LocalAccionesSalidaCrono.current
        var contando by remember { mutableStateOf(false) }
        CronometroMini(
            crono,
            modifier,
            reloj,
            onSalida = acciones?.let { { contando = true } },
            escala = escala,
        )
        if (contando && acciones != null) {
            CuentaAtras(onDecir = acciones.onDecir, onYa = acciones.onSalida, onCerrar = { contando = false })
        }
    }
}

/** La tarjeta de meta, que se retira sola a los [DURACION_TARJETA_META_MS] de aparecer ese resultado. */
@Composable
private fun MetaTemporal(
    resultado: ResultadoCrono,
    compacta: Boolean,
    modifier: Modifier,
) {
    var visible by remember(resultado) { mutableStateOf(true) }
    val alVerAnalisis = accionVerAnalisis(LocalAbrirAnalisis.current, resultado)
    LaunchedEffect(resultado) {
        esperarEnPrincipal(DURACION_TARJETA_META_MS)
        visible = false
    }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
    ) {
        TarjetaMeta(resultado, compacta = compacta, onVerAnalisis = alVerAnalisis)
    }
}

/** El botón «Ver análisis» solo si hay a dónde navegar y la pasada ya está guardada (tiene tramo y número). */
private fun accionVerAnalisis(
    abrir: ((tramoId: String, pasadaId: Long) -> Unit)?,
    resultado: ResultadoCrono,
): (() -> Unit)? {
    val tramoId = resultado.tramoId
    val pasadaId = resultado.pasadaId
    if (abrir == null || tramoId == null || pasadaId == null) return null
    return { abrir(tramoId, pasadaId) }
}
