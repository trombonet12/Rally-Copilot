@file:Suppress("TooManyFunctions") // un dibujo por forma de trofeo: medalla, copas, escudo y silueta

package app.trombito.rallycopilot.ui.perfil.vitrina

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import app.trombito.rallycopilot.motor.perfil.NivelMedalla

// Los trofeos se dibujan en un lienzo de 100 × 112 (el de la maqueta aprobada) que se escala al tamaño pedido: sin
// imágenes, nítidos a cualquier tamaño. Los metales y la cinta son los únicos colores fijos de la vitrina.

private const val RELLENO_MINIMO = 0.08f

const val ANCHO_TROFEO = 100f
internal const val ALTO_TROFEO = 112f

/** Relación alto/ancho de un trofeo. */
internal const val PROPORCION_TROFEO = ALTO_TROFEO / ANCHO_TROFEO

/** Un metal: [degradado] de tres paradas (luz, tono, sombra), el tono [oscuro] del contorno y el [brillo] del borde. */
@Immutable
internal class Metal(
    val degradado: List<Color>,
    val oscuro: Color,
    val brillo: Color,
) {
    /** El mismo metal sin color, para los niveles de la escalera que aún no se han alcanzado. */
    fun apagado(): Metal = Metal(degradado.map(::gris), gris(oscuro), gris(brillo))
}

private const val LUMA_ROJO = 0.2126f
private const val LUMA_VERDE = 0.7152f
private const val LUMA_AZUL = 0.0722f

private fun gris(color: Color): Color {
    val luma = LUMA_ROJO * color.red + LUMA_VERDE * color.green + LUMA_AZUL * color.blue
    return Color(luma, luma, luma, color.alpha)
}

private fun metal(
    luz: Long,
    tono: Long,
    sombra: Long,
    oscuro: Long,
    brillo: Long,
) = Metal(listOf(Color(luz), Color(tono), Color(sombra)), Color(oscuro), Color(brillo))

internal object Metales {
    val Bronce = metal(0xFFE0A268, 0xFFC9803D, 0xFF8A4F1E, oscuro = 0xFF5A3110, brillo = 0xFFF6D3AC)
    val Plata = metal(0xFFF2F4F7, 0xFFC3C9D0, 0xFF8E97A3, oscuro = 0xFF444C59, brillo = 0xFFFFFFFF)
    val Oro = metal(0xFFFBE28A, 0xFFF2C230, 0xFFB8860B, oscuro = 0xFF6B4A00, brillo = 0xFFFFF3BF)
    val Laton = metal(0xFFF8E1A6, 0xFFE5AB46, 0xFF8C5A04, oscuro = 0xFF4A2F02, brillo = 0xFFFBE3AE)
    val Cinta = listOf(Color(0xFFFF6A70), Color(0xFFE02A32), Color(0xFF8E1218))
    val CintaBorde = Color(0xFF7A0F14)
    val EstrellaOro = Color(0xFFFFF3BF)

    fun de(nivel: NivelMedalla): Metal =
        when (nivel) {
            NivelMedalla.BRONCE -> Bronce
            NivelMedalla.PLATA -> Plata
            NivelMedalla.ORO -> Oro
        }
}

/** Colores de la silueta sin conseguir: trazo discontinuo, relleno del progreso, disco del candado y su icono. */
@Immutable
internal class ColoresSilueta(
    val trazo: Color,
    val relleno: Color,
    val fondo: Color,
    val icono: Color,
)

private object Formas {
    private fun trazado(datos: String): Path = PathParser().parsePathString(datos).toPath()

    val cintaIzquierda = trazado("M30 2H47L63 42H46Z")
    val cintaDerecha = trazado("M70 2H53L37 42H54Z")
    val arcoBrillo = trazado("M24 62A28 28 0 0 1 48 41")
    val peanaPlata = trazado("M28 106Q28 96 38 93H62Q72 96 72 106Z")
    val pieCopa = trazado("M44 93C46 86 46 82 42 76H58C54 82 54 86 56 93Z")
    val copaPlata = trazado("M24 14H76V38C76 60 64 76 50 78C36 76 24 60 24 38Z")
    val interiorPlata = trazado("M30 20H70V38C70 56 60 70 50 72C40 70 30 56 30 38Z")
    val reflejoPlata = trazado("M28 22C28 46 38 62 49 70C38 58 34 42 34 22Z")
    val peanaOroBaja = trazado("M27 108Q27 100 36 98H64Q73 100 73 108Z")
    val peanaOroAlta = trazado("M33 98Q33 91 40 90H60Q67 91 67 98Z")
    val pieOro = trazado("M44 90C46 84 46 80 42 75H58C54 80 54 84 56 90Z")
    val copaOro = trazado("M24 12H76V38C76 60 64 76 50 78C36 76 24 60 24 38Z")
    val interiorOro = trazado("M30 18H70V38C70 56 60 70 50 72C40 70 30 56 30 38Z")
    val reflejoOro = trazado("M28 20C28 46 38 62 49 70C38 58 34 42 34 20Z")
    val asa = trazado("M24 20C4 18 3 46 27 54")
    val asaBrillo = trazado("M23 20C9 19 7 38 21 49")
    val estrella = trazado("M50 -1l1.6 3.6 3.9.4-2.9 2.7.8 3.8L50 8.2l-3.4 1.8.8-3.8-2.9-2.7 3.9-.4z")
    val escudoExterior = trazado("M50 6L88 18V52C88 78 72 96 50 106C28 96 12 78 12 52V18Z")
    val escudoInterior = trazado("M50 14L80 24V52C80 72 67 87 50 96C33 87 20 72 20 52V24Z")
}

private const val DESVANECE_SOMBRA = 0.35f

/**
 * Dibuja un trofeo ocupando todo el ancho del lienzo. [icono] (en un lienzo de 24) se graba en el centro del metal;
 * [colores] pinta las siluetas; con [apagado] los metales salen sin color.
 */
internal fun DrawScope.dibujarTrofeo(
    aspecto: AspectoTrofeo,
    icono: Path?,
    colores: ColoresSilueta,
    apagado: Boolean = false,
) {
    val escala = size.width / ANCHO_TROFEO
    withTransform({ scale(escala, escala, pivot = Offset.Zero) }) {
        clipRect(0f, 0f, ANCHO_TROFEO, ALTO_TROFEO) {
            when (aspecto) {
                is AspectoTrofeo.Metalico -> {
                    val metal = Metales.de(aspecto.nivel).let { if (apagado) it.apagado() else it }
                    when (aspecto.nivel) {
                        NivelMedalla.BRONCE -> medalla(icono, metal)
                        NivelMedalla.PLATA -> copaPlata(icono, metal)
                        NivelMedalla.ORO -> copaOro(icono, metal)
                    }
                }

                is AspectoTrofeo.Escudo -> {
                    val laton = Metales.Laton.let { if (apagado) it.apagado() else it }
                    escudo(icono, aspecto.picante, laton)
                }

                is AspectoTrofeo.Silueta -> {
                    silueta(aspecto, colores)
                }
            }
        }
    }
}

/** La sombra corta bajo el trofeo, sobre la balda: un óvalo suave que se desvanece. */
internal fun DrawScope.dibujarSombraTrofeo() {
    val ancho = size.width
    val alto = size.height
    val tamano = Size(ancho * 0.7f, alto * 0.07f)
    val origen = Offset(ancho * 0.15f, alto * 0.93f)
    drawOval(
        Brush.radialGradient(
            listOf(Color.Black.copy(alpha = DESVANECE_SOMBRA), Color.Transparent),
            center = origen + Offset(tamano.width / 2f, tamano.height / 2f),
            radius = tamano.width / 2f,
        ),
        topLeft = origen,
        size = tamano,
    )
}

private fun caja(
    centro: Offset,
    radio: Float,
) = Rect(centro.x - radio, centro.y - radio, centro.x + radio, centro.y + radio)

private fun gradiente(
    colores: List<Color>,
    caja: Rect,
    invertido: Boolean = false,
): Brush =
    Brush.linearGradient(
        colors = if (invertido) colores.reversed() else colores,
        start = caja.topLeft,
        end = caja.bottomRight,
    )

private fun DrawScope.rellenar(
    forma: Path,
    metal: Metal,
    invertido: Boolean = false,
) = drawPath(forma, gradiente(metal.degradado, forma.getBounds(), invertido))

private fun DrawScope.contornear(
    forma: Path,
    color: Color,
    grosor: Float = 1f,
    alfa: Float = 1f,
) = drawPath(forma, color, alpha = alfa, style = Stroke(grosor, join = StrokeJoin.Round))

@Suppress("LongParameterList") // caja, radio, metal y los tres ajustes del trazo
private fun DrawScope.rectangulo(
    caja: Rect,
    radio: Float,
    metal: Metal,
    invertido: Boolean = false,
    grosor: Float = 1f,
    alfaContorno: Float = 1f,
) {
    drawRoundRect(gradiente(metal.degradado, caja, invertido), caja.topLeft, caja.size, CornerRadius(radio))
    val contorno = Stroke(grosor)
    drawRoundRect(metal.oscuro, caja.topLeft, caja.size, CornerRadius(radio), alpha = alfaContorno, style = contorno)
}

private fun DrawScope.destello(
    centroX: Float,
    centroY: Float,
    radioX: Float,
    radioY: Float,
    grados: Float,
) {
    val origen = Offset(centroX - radioX, centroY - radioY)
    rotate(grados, pivot = Offset(centroX, centroY)) {
        drawOval(
            Brush.radialGradient(
                0f to Color.White.copy(alpha = 0.9f),
                0.5f to Color.White.copy(alpha = 0.18f),
                1f to Color.Transparent,
                center = Offset(origen.x + 0.35f * 2f * radioX, origen.y + 0.3f * 2f * radioY),
                radius = 0.7f * 2f * radioX,
            ),
            topLeft = origen,
            size = Size(2f * radioX, 2f * radioY),
        )
    }
}

private fun DrawScope.reflejoVertical(
    forma: Path,
    alfa: Float,
) {
    val caja = forma.getBounds()
    drawPath(
        forma,
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.75f), Color.Transparent),
            startY = caja.top,
            endY = caja.bottom,
        ),
        alpha = alfa,
    )
}

private fun DrawScope.linea(
    desde: Offset,
    hasta: Offset,
    color: Color,
    alfa: Float,
    grosor: Float = 1f,
) = drawLine(color, desde, hasta, strokeWidth = grosor, cap = StrokeCap.Round, alpha = alfa)

/** El icono grabado: una capa de luz desplazada y otra del tono oscuro encima, como en relieve. */
private fun DrawScope.grabar(
    icono: Path?,
    centroX: Float,
    centroY: Float,
    lado: Float,
    metal: Metal,
) {
    if (icono == null) return
    val escala = lado / LADO_ICONO
    val capas = listOf(Triple(0.9f, metal.brillo, 2.2f), Triple(0f, metal.oscuro, 2.4f))
    capas.forEach { (desplazamiento, color, grosor) ->
        withTransform({
            translate(centroX - lado / 2f + desplazamiento, centroY - lado / 2f + desplazamiento)
            scale(escala, escala, pivot = Offset.Zero)
        }) {
            val alfa = if (desplazamiento > 0f) 0.8f else 1f
            drawPath(icono, color, alpha = alfa, style = Stroke(grosor, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private const val LADO_ICONO = 24f

private fun DrawScope.medalla(
    icono: Path?,
    metal: Metal,
) {
    listOf(Formas.cintaIzquierda, Formas.cintaDerecha).forEach { cinta ->
        drawPath(cinta, gradiente(Metales.Cinta, cinta.getBounds()))
        contornear(cinta, Metales.CintaBorde)
    }
    linea(Offset(36f, 2f), Offset(52f, 42f), Color.White, 0.28f, 2f)
    linea(Offset(64f, 2f), Offset(48f, 42f), Color.White, 0.2f, 2f)
    rectangulo(Rect(43f, 34f, 57f, 44f), 4f, metal)
    val centro = Offset(50f, 70f)
    drawCircle(gradiente(metal.degradado, caja(centro, 31f)), 31f, centro)
    drawCircle(metal.oscuro, 31f, centro, style = Stroke(1.2f))
    drawCircle(
        metal.oscuro,
        28.5f,
        centro,
        alpha = 0.45f,
        style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.6f, 2.2f))),
    )
    drawCircle(gradiente(metal.degradado, caja(centro, 22.5f), invertido = true), 22.5f, centro)
    drawCircle(metal.brillo, 22.5f, centro, alpha = 0.7f, style = Stroke(1f))
    withTransform({ translate(0.6f, 0.6f) }) {
        drawCircle(metal.oscuro, 22.5f, centro, alpha = 0.6f, style = Stroke(1.2f))
    }
    drawPath(Formas.arcoBrillo, Color.White, alpha = 0.75f, style = Stroke(3f, cap = StrokeCap.Round))
    destello(42f, 58f, 13f, 7f, -32f)
    grabar(icono, 50f, 70f, 24f, metal)
}

private fun DrawScope.copaPlata(
    icono: Path?,
    metal: Metal,
) {
    rellenar(Formas.peanaPlata, metal)
    contornear(Formas.peanaPlata, metal.oscuro)
    rectangulo(Rect(26f, 102f, 74f, 107f), 2f, metal, invertido = true, alfaContorno = 0.7f)
    rellenar(Formas.pieCopa, metal)
    contornear(Formas.pieCopa, metal.oscuro)
    rellenar(Formas.copaPlata, metal)
    contornear(Formas.copaPlata, metal.oscuro, 1.2f)
    rellenar(Formas.interiorPlata, metal, invertido = true)
    contornear(Formas.interiorPlata, metal.brillo, alfa = 0.8f)
    rectangulo(Rect(19f, 8f, 81f, 17f), 4.5f, metal)
    linea(Offset(24f, 12f), Offset(76f, 12f), Color.White, 0.8f, 1.5f)
    reflejoVertical(Formas.reflejoPlata, 0.7f)
    destello(62f, 30f, 6f, 3f, 35f)
    linea(Offset(42f, 95f), Offset(58f, 95f), Color.White, 0.7f)
    grabar(icono, 50f, 44f, 26f, metal)
}

private fun DrawScope.asaDeCopa(
    espejo: Boolean,
    metal: Metal,
) {
    withTransform({
        if (espejo) {
            translate(ANCHO_TROFEO, 0f)
            scale(-1f, 1f, pivot = Offset.Zero)
        }
    }) {
        drawPath(Formas.asa, metal.oscuro, style = Stroke(7.5f, cap = StrokeCap.Round))
        val relleno = gradiente(metal.degradado, Formas.asa.getBounds())
        drawPath(Formas.asa, relleno, style = Stroke(5f, cap = StrokeCap.Round))
        drawPath(Formas.asaBrillo, Color.White, alpha = 0.5f, style = Stroke(1.3f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.hojaDeLaurel(
    centroX: Float,
    centroY: Float,
    grados: Float,
    metal: Metal,
) {
    val origen = Offset(centroX - 6.2f, centroY - 2.6f)
    val tamano = Size(12.4f, 5.2f)
    rotate(grados, pivot = Offset(centroX, centroY)) {
        drawOval(gradiente(metal.degradado, Rect(origen, tamano)), origen, tamano)
        drawOval(metal.oscuro, origen, tamano, style = Stroke(0.7f))
    }
}

private fun DrawScope.copaOro(
    icono: Path?,
    metal: Metal,
) {
    asaDeCopa(espejo = false, metal)
    asaDeCopa(espejo = true, metal)
    rellenar(Formas.peanaOroBaja, metal)
    contornear(Formas.peanaOroBaja, metal.oscuro)
    rellenar(Formas.peanaOroAlta, metal, invertido = true)
    contornear(Formas.peanaOroAlta, metal.oscuro)
    rectangulo(Rect(39f, 92f, 61f, 97f), 1.5f, metal, grosor = 0.8f)
    rellenar(Formas.pieOro, metal)
    contornear(Formas.pieOro, metal.oscuro)
    repeat(LAURELES) { i ->
        val y = 96f - i * 6.4f
        val x = 30f - i * 1.2f
        val grados = -35f - i * 8f
        hojaDeLaurel(x, y, grados, metal)
        hojaDeLaurel(ANCHO_TROFEO - x, y, 180f - grados, metal)
    }
    rellenar(Formas.copaOro, metal)
    contornear(Formas.copaOro, metal.oscuro, 1.2f)
    rellenar(Formas.interiorOro, metal, invertido = true)
    contornear(Formas.interiorOro, metal.brillo, alfa = 0.85f)
    rectangulo(Rect(19f, 6f, 81f, 15f), 4.5f, metal)
    linea(Offset(24f, 10f), Offset(76f, 10f), Color.White, 0.85f, 1.5f)
    reflejoVertical(Formas.reflejoOro, 0.75f)
    destello(62f, 28f, 6f, 3f, 35f)
    grabar(icono, 50f, 42f, 26f, metal)
    withTransform({ translate(0f, -2f) }) {
        drawPath(Formas.estrella, Metales.EstrellaOro)
        contornear(Formas.estrella, metal.oscuro, 0.6f)
    }
}

private const val LAURELES = 5

private fun DrawScope.escudo(
    icono: Path?,
    picante: Boolean,
    metal: Metal,
) {
    rellenar(Formas.escudoExterior, metal)
    contornear(Formas.escudoExterior, metal.oscuro, 1.3f)
    rellenar(Formas.escudoInterior, metal, invertido = true)
    contornear(Formas.escudoInterior, metal.brillo, alfa = 0.8f)
    if (picante) {
        clipPath(Formas.escudoInterior) {
            drawRect(gradiente(Metales.Cinta, Rect(0f, 22f, 100f, 36f)), Offset(0f, 22f), Size(100f, 14f))
            drawRect(Color.White, Offset(0f, 22f), Size(100f, 2f), alpha = 0.45f)
            drawRect(Color.Black, Offset(0f, 35f), Size(100f, 1.5f), alpha = 0.25f)
        }
    }
    linea(Offset(18f, 24f), Offset(50f, 8f), Color.White, 0.65f, 2.4f)
    destello(38f, 50f, 12f, 7f, -30f)
    grabar(icono, 50f, if (picante) 62f else 58f, 28f, metal)
}

private val CANDADO: Path by lazy { TrazosTrofeo.trazado("lock") }

private fun DrawScope.silueta(
    aspecto: AspectoTrofeo.Silueta,
    colores: ColoresSilueta,
) {
    val punteado = Stroke(2f, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f)))
    val centro = Offset(50f, 70f)
    // El relleno sube por la caja real de la forma (no por todo el lienzo) y, si hay algo de progreso, se ve un mínimo.
    val arriba = if (aspecto.escudo) 6f else 2f
    val abajo = if (aspecto.escudo) 106f else 101f
    val avance = aspecto.progreso.coerceIn(0f, 1f).let { if (it > 0f) maxOf(it, RELLENO_MINIMO) else 0f }
    val corte = abajo - (abajo - arriba) * avance
    clipRect(0f, corte, ANCHO_TROFEO, ALTO_TROFEO) {
        if (aspecto.escudo) {
            drawPath(Formas.escudoExterior, colores.relleno)
        } else {
            drawPath(Formas.cintaIzquierda, colores.relleno)
            drawPath(Formas.cintaDerecha, colores.relleno)
            drawCircle(colores.relleno, 31f, centro)
        }
    }
    if (aspecto.escudo) {
        drawPath(Formas.escudoExterior, colores.trazo, style = punteado)
    } else {
        drawPath(Formas.cintaIzquierda, colores.trazo, style = punteado)
        drawPath(Formas.cintaDerecha, colores.trazo, style = punteado)
        drawCircle(colores.trazo, 31f, centro, style = punteado)
    }
    if (aspecto.candado) candado(if (aspecto.escudo) Offset(50f, 58f) else centro, colores)
}

private fun DrawScope.candado(
    centro: Offset,
    colores: ColoresSilueta,
) {
    drawCircle(colores.fondo, 17f, centro)
    drawCircle(colores.trazo, 17f, centro, style = Stroke(1.5f))
    withTransform({
        translate(centro.x - 9f, centro.y - 9f)
        scale(0.75f, 0.75f, pivot = Offset.Zero)
    }) {
        drawPath(CANDADO, colores.icono, style = Stroke(2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
