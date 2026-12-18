package app.trombito.rallycopilot.ui.mapa

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.ui.theme.Espacio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Los tres sitios en los que se queda la hoja de conducción al soltarla. */
internal enum class Anclaje { PLEGADA, MEDIA, COMPLETA }

/** Un [anclaje] y los píxeles que la hoja sube por encima de su altura plegada ([px]). */
internal class PuntoAnclaje(
    val anclaje: Anclaje,
    val px: Float,
)

private const val DURACION_HOJA_MS = 260
private const val MINIMO_MEDIA = 0.03f
private const val MAXIMO_MEDIA = 0.85f

/** La media nunca pasa de esta fracción de lo que puede subir: lo que no quepa se desplaza dentro de la hoja. */
private const val TOPE_MEDIA = 0.55f
private const val FRACCION_COMPACTA = 0.62f
private const val MARGEN_ANCLA_PX = 1f
private const val PROYECCION_S = 0.12f
private val VELOCIDAD_FUERTE = 2_500.dp

/**
 * Cuánto ha subido la hoja de conducción sobre su altura plegada, con los anclajes entre los que se suelta: plegada
 * (0), media (lo que mide su contenido, como mucho el 55 % de lo que puede subir) y completa (hasta debajo de
 * la píldora de velocidad). El valor [extraPx] lo mueve el dedo ([arrastrar]) o una animación ([irA]); lo demás lo
 * escribe la medida de la hoja.
 */
internal class EstadoHoja(
    private val alcance: CoroutineScope,
) {
    /** Píxeles que la hoja sube por encima de la altura plegada (su barrita y su fila). */
    var extraPx by mutableFloatStateOf(0f)
        private set

    /** Lo máximo que puede subir (lo escribe la medida de la hoja). */
    var maxExtraPx by mutableFloatStateOf(0f)
        internal set

    /** Lo que mide el contenido de debajo de la fila (lo escribe la medida de la hoja). */
    var contenidoPx by mutableFloatStateOf(0f)
        internal set

    /** Dónde se quedó o a dónde va la hoja. */
    var destino by mutableStateOf(Anclaje.PLEGADA)
        private set

    private var animacion: Job? = null

    /** La hoja ha subido algo: ya hay que pintar su contenido. */
    val subida: Boolean by derivedStateOf { extraPx > 0f }

    /** La hoja tapa tanto mapa que la columna de botones y los avisos de encima ya no caben: se esconden. */
    val compacta: Boolean by derivedStateOf { maxExtraPx > 0f && extraPx > FRACCION_COMPACTA * maxExtraPx }

    /** Los anclajes de ahora, de abajo arriba: sin la media si el contenido casi llena la pantalla. */
    fun anclas(): List<PuntoAnclaje> {
        val max = maxExtraPx
        if (max <= 0f) return listOf(PuntoAnclaje(Anclaje.PLEGADA, 0f))
        val media = minOf(contenidoPx, TOPE_MEDIA * max)
        val conMedia = media > MINIMO_MEDIA * max && media < MAXIMO_MEDIA * max
        return buildList {
            add(PuntoAnclaje(Anclaje.PLEGADA, 0f))
            if (conMedia) add(PuntoAnclaje(Anclaje.MEDIA, media))
            add(PuntoAnclaje(Anclaje.COMPLETA, max))
        }
    }

    /** A dónde va la hoja al tocar la barrita: la media si el contenido cabe en ella y, si no, la completa. */
    fun anclaAlAbrir(): Anclaje = anclas().firstOrNull { it.anclaje == Anclaje.MEDIA }?.anclaje ?: Anclaje.COMPLETA

    /** El dedo mueve la hoja [dyPx] píxeles (positivo = hacia abajo); devuelve lo que se ha movido de verdad. */
    fun arrastrar(dyPx: Float): Float {
        animacion?.cancel()
        val antes = extraPx
        extraPx = (antes - dyPx).coerceIn(0f, maxExtraPx.coerceAtLeast(0f))
        return antes - extraPx
    }

    /** Frena la animación en curso (el dedo vuelve a tocar la hoja). */
    fun detener() {
        animacion?.cancel()
    }

    /** La hoja está entre dos anclajes (hay un gesto a medias que soltar). */
    fun entreAnclajes(): Boolean = anclas().none { abs(it.px - extraPx) <= MARGEN_ANCLA_PX }

    /**
     * Suelta la hoja con la velocidad del dedo ([velocidadPx] px/s, positiva hacia abajo): un lanzamiento muy fuerte
     * va al extremo y, si no, al anclaje más cercano a donde llegaría la hoja con ese impulso. Devuelve el anclaje.
     */
    fun soltar(
        velocidadPx: Float,
        fuertePx: Float,
    ): Anclaje {
        val anclas = anclas()
        val proyectada = extraPx - velocidadPx * PROYECCION_S
        val elegido =
            when {
                velocidadPx < -fuertePx -> anclas.last()
                velocidadPx > fuertePx -> anclas.first()
                else -> anclas.minBy { abs(it.px - proyectada) }
            }
        irA(elegido.anclaje)
        return elegido.anclaje
    }

    /** Anima la hoja hasta [anclaje]. */
    fun irA(anclaje: Anclaje) {
        destino = anclaje
        val objetivo = anclas().firstOrNull { it.anclaje == anclaje }?.px ?: 0f
        animacion?.cancel()
        animacion =
            alcance.launch {
                animate(
                    initialValue = extraPx,
                    targetValue = objetivo,
                    animationSpec = tween(DURACION_HOJA_MS, easing = FastOutSlowInEasing),
                ) { valor, _ -> extraPx = valor }
            }
    }
}

private const val ID_CABECERA = "hoja-cabecera"
private const val ID_EXTRAS = "hoja-extras"

/**
 * El cuerpo de la hoja de conducción que sube: [cabecera] (barrita y fila del panel) arriba y [extras] (acciones y
 * salida en vivo) debajo, que se van descubriendo según sube el borde de la hoja, que siempre queda pegada abajo. Se
 * arrastra con el dedo (también desde el contenido desplazable de debajo) y se suelta en un anclaje. [onAbrir] dice si
 * la hoja se queda subida (true) o plegada (false). [extras] es null mientras no hay que pintarlos.
 */
@Composable
internal fun HojaElastica(
    estado: EstadoHoja,
    onAbrir: (Boolean) -> Unit,
    cabecera: @Composable () -> Unit,
    extras: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val densidad = LocalDensity.current
    val inferiorPx = with(densidad) { Espacio.s.roundToPx() + WindowInsets.navigationBars.getBottom(densidad) }
    val fuertePx = with(densidad) { VELOCIDAD_FUERTE.toPx() }
    val soltar: (Float) -> Unit = { v -> onAbrir(estado.soltar(v, fuertePx) != Anclaje.PLEGADA) }
    val conexion = remember(estado) { ConexionHoja(estado) }
    conexion.alSoltar = soltar
    val arrastre = rememberDraggableState { dy -> estado.arrastrar(dy) }
    Layout(
        content = {
            Column(Modifier.layoutId(ID_CABECERA)) { cabecera() }
            if (extras != null) Column(Modifier.layoutId(ID_EXTRAS)) { extras() }
        },
        modifier =
            modifier
                .nestedScroll(conexion)
                .draggable(
                    state = arrastre,
                    orientation = Orientation.Vertical,
                    onDragStarted = { estado.detener() },
                    onDragStopped = { velocidad -> soltar(velocidad) },
                ),
    ) { medibles, restricciones ->
        val ancho = restricciones.maxWidth
        val libres = Constraints(minWidth = ancho, maxWidth = ancho)
        val cab = medibles.first { it.layoutId == ID_CABECERA }.measure(libres)
        val maxExtra = maxExtraDe(restricciones, cab.height, inferiorPx)
        estado.maxExtraPx = maxExtra.toFloat()
        val ext = medibles.firstOrNull { it.layoutId == ID_EXTRAS }?.measure(libres.copy(maxHeight = maxExtra))
        estado.contenidoPx = ext?.height?.toFloat() ?: 0f
        val visible = estado.extraPx.coerceIn(0f, maxExtra.toFloat()).roundToInt()
        layout(ancho, cab.height + visible + inferiorPx) {
            cab.placeRelative(0, 0)
            ext?.placeRelative(0, cab.height)
        }
    }
}

/** Lo que puede subir la hoja: lo que queda hasta el tope de la zona tras la cabecera y el margen de abajo. */
private fun maxExtraDe(
    restricciones: Constraints,
    cabecera: Int,
    inferior: Int,
): Int =
    if (restricciones.hasBoundedHeight) {
        (restricciones.maxHeight - cabecera - inferior).coerceAtLeast(0)
    } else {
        0
    }

/**
 * Pasa a la hoja el desplazamiento del contenido de debajo: un dedo hacia arriba la sube antes de que el contenido se
 * mueva y un dedo hacia abajo la baja cuando el contenido ya está arriba del todo; al soltar se asienta en un anclaje.
 */
private class ConexionHoja(
    private val estado: EstadoHoja,
) : NestedScrollConnection {
    var alSoltar: (Float) -> Unit = {}

    override fun onPreScroll(
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (available.y >= 0f || estado.extraPx >= estado.maxExtraPx) return Offset.Zero
        return Offset(0f, -estado.arrastrar(available.y))
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (available.y <= 0f || estado.extraPx <= 0f) return Offset.Zero
        return Offset(0f, -estado.arrastrar(available.y))
    }

    override suspend fun onPreFling(available: Velocity): Velocity = asentar(available)

    override suspend fun onPostFling(
        consumed: Velocity,
        available: Velocity,
    ): Velocity = asentar(available)

    private fun asentar(available: Velocity): Velocity {
        if (!estado.entreAnclajes()) return Velocity.Zero
        alSoltar(available.y)
        return available
    }
}

private const val ID_AVISOS = "zona-avisos"
private const val ID_PILDORA = "zona-pildora"
private const val ID_COLUMNA = "zona-columna"
private const val ID_HOJA = "zona-hoja"
private const val ID_MEDIDOR = "zona-medidor"

/**
 * Lo que se pinta en la zona de abajo del mapa. [medidor] es el medidor G ampliado (mide 0 mientras no lo está): crece
 * sobre la hoja, centrado, y le sube el alto a la zona si hace falta para que se pueda tocar.
 */
internal class PiezasZonaInferior(
    val avisos: @Composable () -> Unit,
    val pildora: @Composable () -> Unit,
    val columna: (@Composable () -> Unit)?,
    val hoja: @Composable () -> Unit,
    val medidor: (@Composable () -> Unit)? = null,
)

/**
 * La zona de abajo del mapa con una hoja de conducción que puede crecer hacia arriba: la hoja pegada abajo, sobre
 * ella la píldora de velocidad (a la izquierda) y, si hay, la columna de botones (a la derecha), y encima los avisos.
 * La hoja puede llegar hasta debajo de la píldora, que siempre queda a la vista; la columna y los avisos se esconden
 * cuando no caben. [pildoraModifier] va en el contenedor de la píldora (la pantalla mide con él el alto de la zona).
 * El medidor G ampliado, si lo hay, se coloca centrado justo sobre la hoja.
 *
 * [topeColumnaPx] da el borde de abajo (px, en la ventana) de lo que se pinta arriba del mapa (banner, carrete de
 * notas, alertas); la columna de botones solo se coloca si, subida la hoja, queda entera por debajo de ese borde: si
 * no, se esconde antes que tapar las notas. 0 = sin medir (la columna siempre cabe).
 */
@Composable
internal fun ZonaInferiorElastica(
    piezas: PiezasZonaInferior,
    modifier: Modifier = Modifier,
    pildoraModifier: Modifier = Modifier,
    topeColumnaPx: () -> Int = { 0 },
) {
    // Borde de abajo de la zona en la ventana: no depende de su alto (va pegada abajo), así que no oscila al esconder.
    var fondoPx by remember { mutableIntStateOf(0) }
    Layout(
        content = {
            Column(Modifier.layoutId(ID_AVISOS), verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
                piezas.avisos()
            }
            Box(Modifier.layoutId(ID_PILDORA).then(pildoraModifier)) { piezas.pildora() }
            piezas.columna?.let { columna -> Box(Modifier.layoutId(ID_COLUMNA)) { columna() } }
            Box(Modifier.layoutId(ID_HOJA)) { piezas.hoja() }
            piezas.medidor?.let { medidor -> Box(Modifier.layoutId(ID_MEDIDOR)) { medidor() } }
        },
        modifier =
            modifier.onGloballyPositioned { fondoPx = (it.positionInRoot().y + it.size.height).roundToInt() },
    ) { medibles, restricciones ->
        val s = Espacio.s.roundToPx()
        val ancho = restricciones.maxWidth
        val altoMax = if (restricciones.hasBoundedHeight) restricciones.maxHeight else Int.MAX_VALUE / 2
        val sueltas = Constraints(maxWidth = (ancho - 2 * s).coerceAtLeast(0))
        val columnaMedida = medibles.firstOrNull { it.layoutId == ID_COLUMNA }?.measure(sueltas)
        val anchoPildora = (sueltas.maxWidth - (columnaMedida?.let { it.width + s } ?: 0)).coerceAtLeast(0)
        val pildora = medibles.first { it.layoutId == ID_PILDORA }.measure(Constraints(maxWidth = anchoPildora))
        val avisos = medibles.first { it.layoutId == ID_AVISOS }.measure(sueltas)
        val huecoAvisos = if (avisos.height > 0) s else 0
        val topeHoja = (altoMax - pildora.height - s).coerceAtLeast(0)
        val hoja =
            medibles
                .first { it.layoutId == ID_HOJA }
                .measure(Constraints(minWidth = ancho, maxWidth = ancho, maxHeight = topeHoja))
        // La columna se queda si, sobre el borde de la hoja, no sube por encima de lo que hay arriba del mapa.
        val tope = topeColumnaPx()
        val columna =
            columnaMedida?.takeIf { fondoPx <= 0 || tope <= 0 || fondoPx - hoja.height - s - it.height >= tope + s }
        val bloque = maxOf(pildora.height, columna?.height ?: 0)
        val medidor = medibles.firstOrNull { it.layoutId == ID_MEDIDOR }?.measure(Constraints(maxWidth = ancho))
        val altoMedidor = medidor?.height?.takeIf { it > 0 }?.let { it + s } ?: 0
        val apilado = avisos.height + huecoAvisos + bloque + s + hoja.height
        val alto = minOf(altoMax, maxOf(apilado, hoja.height + altoMedidor))
        layout(ancho, alto) {
            val yHoja = alto - hoja.height
            hoja.placeRelative(0, yHoja)
            val base = yHoja - s
            pildora.placeRelative(s, base - pildora.height)
            columna?.placeRelative(ancho - s - columna.width, base - columna.height)
            avisos.placeRelative(s, base - bloque - huecoAvisos - avisos.height)
            // Lo último que se coloca va encima: el medidor ampliado tapa lo que haya bajo él, no al revés.
            medidor?.let { it.placeRelative((ancho - it.width) / 2, (yHoja - s - it.height).coerceAtLeast(0)) }
        }
    }
}
