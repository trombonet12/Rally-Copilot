@file:Suppress("TooManyFunctions") // rosa, su geometría y sus rótulos van juntos: lo comparten Resumen y Perfil

package app.trombito.rallycopilot.ui.comun

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.fuerzas.MAXIMO_PICOS_G
import app.trombito.rallycopilot.motor.fuerzas.PicoG
import app.trombito.rallycopilot.motor.fuerzas.TipoPicoG
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.LocalTemaOscuro
import app.trombito.rallycopilot.ui.theme.RojoAcento
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import app.trombito.rallycopilot.motor.fuerzas.RosaG as RosaMotor

const val ETIQUETA_ROSA_G = "rosa-g"
const val ETIQUETA_ROSA_G_FRENANDO = "rosa-g-frenando"
const val ETIQUETA_ROSA_G_ACELERANDO = "rosa-g-acelerando"
const val ETIQUETA_ROSA_G_CURVA_IZQ = "rosa-g-curva-izq"
const val ETIQUETA_ROSA_G_CURVA_DCHA = "rosa-g-curva-dcha"

/** Borde exterior de la rosa (g): con picos de 0,2–0,45 g a escala de 1 g todo quedaría pegado al centro. */
internal const val BORDE_ROSA_G = 0.6

/** Borde de la rosa (g) cuando un pico pasa de [BORDE_ROSA_G]. */
internal const val BORDE_ROSA_AMPLIO_G = 1.0

private const val G_ANILLO_BAJO = 0.3
private const val GRADOS_SECTOR = 45f
private const val HUECO_SECTOR_GRADOS = 3f
private const val ARRIBA_GRADOS = -90f
private const val ALFA_CELDA_VACIA = 0.55f
private const val ALFA_ANILLOS = 0.35f
private const val PUNTO_MEDIO_CALOR = 0.5f
private const val SEPARACION_PICOS = 1.8f
private const val INTENTOS_SEPARAR = 8
private val MARGEN_CON_ETIQUETAS = 46.dp
private val MARGEN_CON_PICOS = 14.dp
private val MARGEN_BASE = 4.dp
private val RADIO_PICO = 11.dp
private val GROSOR_ANILLO = 1.dp
private val GROSOR_PICO = 2.dp
private val ANCHO_ETIQUETA_LATERAL = 44.dp
private val CRUZ_CENTRO = 5.dp
private val GROSOR_CRUZ = 1.2.dp
private val SEPARACION_ROTULO = 2.dp

/** Qué hace el coche en una dirección de la rosa: frenar, acelerar o girar a un lado. */
internal enum class Maniobra { FRENANDO, ACELERANDO, CURVA_IZQUIERDA, CURVA_DERECHA }

/**
 * Las maniobras de un sector de la rosa del motor, que está en G sentida: en una curva a la izquierda la fuerza empuja
 * hacia la derecha: el sector [RosaMotor.DERECHA] es «curva a izquierdas» y [RosaMotor.IZQUIERDA], «a derechas».
 */
internal fun maniobrasDeSector(dir: Int): List<Maniobra> =
    when (dir) {
        RosaMotor.FRENADA -> listOf(Maniobra.FRENANDO)
        RosaMotor.FRENADA_DERECHA -> listOf(Maniobra.FRENANDO, Maniobra.CURVA_IZQUIERDA)
        RosaMotor.DERECHA -> listOf(Maniobra.CURVA_IZQUIERDA)
        RosaMotor.ACELERACION_DERECHA -> listOf(Maniobra.ACELERANDO, Maniobra.CURVA_IZQUIERDA)
        RosaMotor.ACELERACION -> listOf(Maniobra.ACELERANDO)
        RosaMotor.ACELERACION_IZQUIERDA -> listOf(Maniobra.ACELERANDO, Maniobra.CURVA_DERECHA)
        RosaMotor.IZQUIERDA -> listOf(Maniobra.CURVA_DERECHA)
        RosaMotor.FRENADA_IZQUIERDA -> listOf(Maniobra.FRENANDO, Maniobra.CURVA_DERECHA)
        else -> emptyList()
    }

/** Las maniobras de un pico según su tipo (una curva a la izquierda es una [Maniobra.CURVA_IZQUIERDA]). */
internal fun maniobrasDePico(tipo: TipoPicoG): List<Maniobra> =
    when (tipo) {
        TipoPicoG.FRENADA -> listOf(Maniobra.FRENANDO)
        TipoPicoG.ACELERACION -> listOf(Maniobra.ACELERANDO)
        TipoPicoG.CURVA_IZQUIERDA -> listOf(Maniobra.CURVA_IZQUIERDA)
        TipoPicoG.CURVA_DERECHA -> listOf(Maniobra.CURVA_DERECHA)
        TipoPicoG.FRENADA_EN_CURVA_IZQUIERDA -> listOf(Maniobra.FRENANDO, Maniobra.CURVA_IZQUIERDA)
        TipoPicoG.FRENADA_EN_CURVA_DERECHA -> listOf(Maniobra.FRENANDO, Maniobra.CURVA_DERECHA)
    }

/** La frase de la maniobra de un sector («frenando en curva a derechas»); [dir] fuera de 0..7 no tiene. */
@StringRes
internal fun textoManiobraDeSector(dir: Int): Int? =
    when (dir) {
        RosaMotor.FRENADA -> R.string.rosa_man_frenando
        RosaMotor.FRENADA_DERECHA -> R.string.rosa_man_frenando_curva_izq
        RosaMotor.DERECHA -> R.string.rosa_man_curva_izq
        RosaMotor.ACELERACION_DERECHA -> R.string.rosa_man_acelerando_curva_izq
        RosaMotor.ACELERACION -> R.string.rosa_man_acelerando
        RosaMotor.ACELERACION_IZQUIERDA -> R.string.rosa_man_acelerando_curva_dcha
        RosaMotor.IZQUIERDA -> R.string.rosa_man_curva_dcha
        RosaMotor.FRENADA_IZQUIERDA -> R.string.rosa_man_frenando_curva_dcha
        else -> null
    }

/** El nombre de un tipo de pico («frenada en curva a izquierdas»). */
@StringRes
internal fun textoTipoPico(tipo: TipoPicoG): Int =
    when (tipo) {
        TipoPicoG.FRENADA -> R.string.rosa_tipo_frenada
        TipoPicoG.ACELERACION -> R.string.rosa_tipo_aceleracion
        TipoPicoG.CURVA_IZQUIERDA -> R.string.rosa_tipo_curva_izq
        TipoPicoG.CURVA_DERECHA -> R.string.rosa_tipo_curva_dcha
        TipoPicoG.FRENADA_EN_CURVA_IZQUIERDA -> R.string.rosa_tipo_frenada_curva_izq
        TipoPicoG.FRENADA_EN_CURVA_DERECHA -> R.string.rosa_tipo_frenada_curva_dcha
    }

/** El sector del motor (0..7, G sentida) en el que cae un pico según su tipo. */
internal fun sectorDePico(tipo: TipoPicoG): Int =
    when (tipo) {
        TipoPicoG.FRENADA -> RosaMotor.FRENADA
        TipoPicoG.FRENADA_EN_CURVA_IZQUIERDA -> RosaMotor.FRENADA_DERECHA
        TipoPicoG.CURVA_IZQUIERDA -> RosaMotor.DERECHA
        TipoPicoG.ACELERACION -> RosaMotor.ACELERACION
        TipoPicoG.CURVA_DERECHA -> RosaMotor.IZQUIERDA
        TipoPicoG.FRENADA_EN_CURVA_DERECHA -> RosaMotor.FRENADA_IZQUIERDA
    }

/**
 * Dónde se pinta un sector del motor (0..7). La rosa del motor está en G sentida (en una curva a la izquierda la fuerza
 * empuja a la derecha) pero la UI dibuja en el marco de la maniobra: frenando arriba, acelerando abajo, curva a la
 * izquierda a la izquierda y a la derecha a la derecha. Es el espejo lateral; el eje longitudinal no cambia.
 */
internal fun sectorDibujado(dir: Int): Int = (RosaMotor.DIRECCIONES - dir) % RosaMotor.DIRECCIONES

/** Dónde se pinta un pico (sector 0..7 en el marco de la maniobra): una curva a la izquierda, a la izquierda. */
internal fun sectorDibujadoDePico(tipo: TipoPicoG): Int = sectorDibujado(sectorDePico(tipo))

/**
 * Centro de cada pico (en px, relativo al centro de la rosa de [radio]) en su sector y a su g sobre el [borde]; el
 * centro no pasa de `radio - radioPico` para que el círculo no se salga. Un pico que taparía a otro anterior (más
 * mayor) se aparta a lo largo del aro: el primero se queda donde está.
 */
internal fun posicionesPicos(
    picos: List<PicoG>,
    borde: Double,
    radio: Float,
    radioPico: Float,
): List<Offset> {
    val colocados = ArrayList<Offset>()
    val tope = (radio - radioPico).coerceAtLeast(0f)
    picos.forEach { pico ->
        val radianes = Math.toRadians((sectorDibujadoDePico(pico.tipo) * GRADOS_SECTOR).toDouble())
        val r = (pico.g / borde * radio).toFloat().coerceIn(0f, tope)
        val base = Offset(r * sin(radianes).toFloat(), -r * cos(radianes).toFloat())
        val tangente = Offset(cos(radianes).toFloat(), sin(radianes).toFloat())
        var posicion = base
        var intento = 0
        while (colocados.any { (it - posicion).getDistance() < 2f * radioPico } && intento < INTENTOS_SEPARAR) {
            intento++
            val paso = (intento + 1) / 2 * radioPico * SEPARACION_PICOS
            posicion = base + tangente * (if (intento % 2 == 1) paso else -paso)
        }
        colocados += posicion
    }
    return colocados
}

/** El borde exterior (g) de la rosa: 0,6 g, o 1 g si algún pico lo pasa. */
internal fun bordeRosaG(picos: List<PicoG>): Double =
    if (picos.any { it.g > BORDE_ROSA_G }) BORDE_ROSA_AMPLIO_G else BORDE_ROSA_G

/**
 * Lo caliente (0..1) de cada una de las 32 celdas (`dir * 4 + nivel`): la raíz de su parte del tiempo de la celda más
 * cargada, para que las celdas con poco tiempo no se pierdan. 0 es una celda sin tiempo.
 */
internal fun calorDeCeldas(rosa: RosaMotor?): List<Float> {
    val maximo = rosa?.segundos?.maxOrNull() ?: 0.0
    return List(RosaMotor.CELDAS) { i ->
        val segundos = rosa?.segundos?.get(i) ?: 0.0
        if (maximo <= 0.0 || segundos <= 0.0) 0f else sqrt(segundos / maximo).toFloat()
    }
}

/** Color de calor de una celda: del fondo de tarjeta al latón y al rojo en la más caliente. Un solo tono. */
internal fun colorCalor(
    calor: Float,
    oscuro: Boolean,
): Color {
    val frio = if (oscuro) Color(0xFF2C2F35) else Color(0xFFE3E2DD)
    val tibio = if (oscuro) Color(0xFFE5AB46) else Color(0xFFC98A1A)
    val caliente = if (oscuro) Color(0xFFE02A32) else Color(0xFFB3151B)
    val c = calor.coerceIn(0f, 1f)
    return if (c < PUNTO_MEDIO_CALOR) {
        lerp(frio, tibio, c / PUNTO_MEDIO_CALOR)
    } else {
        lerp(tibio, caliente, (c - PUNTO_MEDIO_CALOR) / PUNTO_MEDIO_CALOR)
    }
}

/** «0,43» (coma decimal) para las g de la rosa, los picos y sus anillos. */
internal fun formatearG(
    g: Double,
    decimales: Int = 2,
): String = FormatoEs.decimal(g, decimales)

/**
 * Rosa de calor de las fuerzas G de un viaje (o de varios): 8 sectores × 4 anillos con el tiempo de cada celda, anillos
 * de 0,3 y 0,6 g y, con [conPicos], los mayores picos numerados donde cayeron. Se dibuja en el marco de la maniobra, no
 * de la fuerza: frenando arriba, acelerando abajo, curva a la izquierda a la izquierda y a la derecha a la derecha (los
 * datos del motor están en G sentida y se espejan al pintar; el medidor en vivo sí muestra la fuerza). [conEtiquetas]
 * pone «Frenando», «Acelerando» y las curvas. Sin [rosa] (viaje antiguo) solo se ve la cuadrícula vacía. El orden de
 * [picos] es su numeración (1 = el primero).
 */
@Composable
@Suppress("LongParameterList") // firma fija, usada por Resumen y Perfil
fun RosaG(
    rosa: RosaMotor?,
    picos: List<PicoG>,
    tamano: Dp,
    conPicos: Boolean,
    conEtiquetas: Boolean,
    modifier: Modifier = Modifier,
) {
    val esquema = MaterialTheme.colorScheme
    val visibles = if (conPicos) picos.take(MAXIMO_PICOS_G) else emptyList()
    val borde = bordeRosaG(visibles)
    val margen =
        when {
            conEtiquetas -> MARGEN_CON_ETIQUETAS
            conPicos -> MARGEN_CON_PICOS
            else -> MARGEN_BASE
        }
    val descripcion = descripcionRosaG(rosa, visibles)
    val pintura =
        PinturaRosa(
            colores =
                ColoresRosa(
                    oscuro = LocalTemaOscuro.current,
                    vacia = esquema.surfaceVariant.copy(alpha = ALFA_CELDA_VACIA),
                    anillos = esquema.onSurface.copy(alpha = ALFA_ANILLOS),
                    cruz = esquema.outline,
                    fondoPico = esquema.surface,
                    relleno = esquema.primary,
                    textoRelleno = esquema.onPrimary,
                ),
            borde = borde,
            calor = calorDeCeldas(rosa),
            anillos = rotulosDeAnillos(borde, conTexto = conPicos),
            picos = visibles,
            medidor = rememberTextMeasurer(),
            estiloAnillo = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = esquema.onSurfaceVariant),
            estiloPico = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Black),
        )
    Box(
        modifier
            .size(tamano)
            .testTag(ETIQUETA_ROSA_G)
            .clearAndSetSemantics { contentDescription = descripcion },
    ) {
        Canvas(Modifier.size(tamano)) { pintura.dibujar(this, margen.toPx()) }
        if (conEtiquetas) EtiquetasDeManiobra()
    }
}

private data class ColoresRosa(
    val oscuro: Boolean,
    val vacia: Color,
    val anillos: Color,
    val cruz: Color,
    val fondoPico: Color,
    val relleno: Color,
    val textoRelleno: Color,
)

/** Todo lo que hace falta para pintar la rosa en un [DrawScope]: datos, colores y estilos de texto. */
private data class PinturaRosa(
    val colores: ColoresRosa,
    val borde: Double,
    val calor: List<Float>,
    val anillos: List<RotuloAnillo>,
    val picos: List<PicoG>,
    val medidor: TextMeasurer,
    val estiloAnillo: TextStyle,
    val estiloPico: TextStyle,
) {
    fun dibujar(
        escena: DrawScope,
        margenPx: Float,
    ) {
        val centro = Offset(escena.size.width / 2f, escena.size.height / 2f)
        val radio = escena.size.minDimension / 2f - margenPx
        with(escena) {
            sectores(centro, radio)
            aros(centro, radio)
            cruz(centro)
            marcadores(centro, radio)
        }
    }

    private fun radioDe(
        g: Double,
        radio: Float,
    ): Float = (g / borde * radio).toFloat().coerceIn(0f, radio)

    private fun DrawScope.sectores(
        centro: Offset,
        radio: Float,
    ) {
        val limites = listOf(RosaMotor.G_MIN) + RosaMotor.LIMITES_NIVEL + borde
        val barrido = GRADOS_SECTOR - HUECO_SECTOR_GRADOS
        for (dir in 0 until RosaMotor.DIRECCIONES) {
            val inicio = ARRIBA_GRADOS + sectorDibujado(dir) * GRADOS_SECTOR - barrido / 2f
            for (nivel in 0 until RosaMotor.NIVELES) {
                val r1 = radioDe(limites[nivel], radio)
                val r2 = radioDe(limites[nivel + 1], radio)
                val medio = (r1 + r2) / 2f
                val v = calor[dir * RosaMotor.NIVELES + nivel]
                drawArc(
                    color = if (v > 0f) colorCalor(v, colores.oscuro) else colores.vacia,
                    startAngle = inicio,
                    sweepAngle = barrido,
                    useCenter = false,
                    topLeft = Offset(centro.x - medio, centro.y - medio),
                    size = Size(medio * 2f, medio * 2f),
                    style = Stroke(width = (r2 - r1 - GROSOR_ANILLO.toPx()).coerceAtLeast(1f)),
                )
            }
        }
    }

    private fun DrawScope.aros(
        centro: Offset,
        radio: Float,
    ) {
        for (anillo in anillos) {
            val r = radioDe(anillo.g, radio)
            drawCircle(colores.anillos, r, centro, style = Stroke(GROSOR_ANILLO.toPx()))
            if (anillo.texto != null) {
                val medida = medidor.measure(anillo.texto, estiloAnillo)
                val d = r * COS_45
                drawText(
                    textLayoutResult = medida,
                    topLeft = Offset(centro.x - d - medida.size.width - SEPARACION_ROTULO.toPx(), centro.y + d),
                )
            }
        }
    }

    private fun DrawScope.cruz(centro: Offset) {
        val cruz = CRUZ_CENTRO.toPx()
        val grosor = GROSOR_CRUZ.toPx()
        drawLine(colores.cruz, Offset(centro.x - cruz, centro.y), Offset(centro.x + cruz, centro.y), grosor)
        drawLine(colores.cruz, Offset(centro.x, centro.y - cruz), Offset(centro.x, centro.y + cruz), grosor)
    }

    private fun DrawScope.marcadores(
        centro: Offset,
        radio: Float,
    ) {
        val posiciones = posicionesPicos(picos, borde, radio, RADIO_PICO.toPx())
        // De atrás adelante: el pico 1 queda encima si dos se tocan.
        for (i in picos.indices.reversed()) {
            val posicion = centro + posiciones[i]
            val primero = i == 0
            drawCircle(colores.fondoPico, RADIO_PICO.toPx() + GROSOR_PICO.toPx(), posicion)
            drawCircle(if (primero) RojoAcento else colores.relleno, RADIO_PICO.toPx(), posicion)
            val numero =
                medidor.measure(
                    (i + 1).toString(),
                    estiloPico.copy(color = if (primero) Color.White else colores.textoRelleno),
                )
            drawText(
                textLayoutResult = numero,
                topLeft = posicion - Offset(numero.size.width / 2f, numero.size.height / 2f),
            )
        }
    }
}

private const val COS_45 = 0.70710678f

private class RotuloAnillo(
    val g: Double,
    val texto: String?,
)

/** Los anillos de referencia: 0,3 y 0,6 g, y 1 g si el borde está ampliado; con su rótulo solo si [conTexto]. */
@Composable
private fun rotulosDeAnillos(
    borde: Double,
    conTexto: Boolean,
): List<RotuloAnillo> {
    val gs = listOfNotNull(G_ANILLO_BAJO, BORDE_ROSA_G, BORDE_ROSA_AMPLIO_G.takeIf { borde >= it })
    return gs.map { g ->
        RotuloAnillo(g, if (conTexto) stringResource(R.string.estilo_valor_g, formatearG(g, 1)) else null)
    }
}

/** Rótulos de maniobra en los 4 ejes, como se conduce: «Curva izq.» a la izquierda y «Curva dcha.» a la derecha. */
@Composable
private fun BoxScope.EtiquetasDeManiobra() {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        text = stringResource(R.string.rosa_etiqueta_frenando),
        style = EtiquetaIcono,
        color = color,
        modifier = Modifier.align(Alignment.TopCenter).testTag(ETIQUETA_ROSA_G_FRENANDO),
    )
    Text(
        text = stringResource(R.string.rosa_etiqueta_acelerando),
        style = EtiquetaIcono,
        color = color,
        modifier = Modifier.align(Alignment.BottomCenter).testTag(ETIQUETA_ROSA_G_ACELERANDO),
    )
    Text(
        text = stringResource(R.string.rosa_etiqueta_curva_izq),
        style = EtiquetaIcono,
        color = color,
        textAlign = TextAlign.Start,
        modifier =
            Modifier
                .align(Alignment.CenterStart)
                .widthIn(max = ANCHO_ETIQUETA_LATERAL)
                .testTag(ETIQUETA_ROSA_G_CURVA_IZQ),
    )
    Text(
        text = stringResource(R.string.rosa_etiqueta_curva_dcha),
        style = EtiquetaIcono,
        color = color,
        textAlign = TextAlign.End,
        modifier =
            Modifier
                .align(Alignment.CenterEnd)
                .widthIn(max = ANCHO_ETIQUETA_LATERAL)
                .testTag(ETIQUETA_ROSA_G_CURVA_DCHA),
    )
}

/** Lo que lee TalkBack: hacia dónde fue la fuerza la mayor parte del tiempo y, con picos, el mayor. */
@Composable
private fun descripcionRosaG(
    rosa: RosaMotor?,
    picos: List<PicoG>,
): String {
    val dominante = rosa?.dominante()
    val maniobra = dominante?.let { textoManiobraDeSector(it) }?.let { stringResource(it) }
    val base =
        if (maniobra == null) {
            stringResource(R.string.rosa_descripcion_vacia)
        } else {
            stringResource(R.string.rosa_descripcion_dominante, maniobra)
        }
    val mayor = picos.firstOrNull() ?: return base
    val tipo = stringResource(textoTipoPico(mayor.tipo))
    val cuenta = stringResource(R.string.rosa_descripcion_picos, formatearG(mayor.g), tipo)
    return "$base $cuenta"
}
