package app.trombito.rallycopilot.ui.mapa

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import androidx.core.content.ContextCompat
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/** Contorno carbón de la mascota: da contraste sobre el mapa claro y el satélite. */
private const val COLOR_CONTORNO_FANTASMA = 0xFF1A1B1F.toInt()

/** Halo claro exterior, fino: separa el contorno carbón del mapa oscuro. */
private const val COLOR_HALO_FANTASMA = 0xFFF1F3F6.toInt()

/** Dorado del RÉCORD y gris azulado de la MEDIA: el color de su flecha y el borde de su bocadillo. */
internal const val COLOR_FANTASMA_RECORD = 0xFFE8B730.toInt()
internal const val COLOR_FANTASMA_MEDIA = 0xFF8FA6C4.toInt()

/** Color de un fantasma de amigo sin color conocido (no debería pasar: lleva el del miembro). */
internal const val COLOR_FANTASMA_AMIGO_SUPLENTE = 0xFFF1F3F6.toInt()

private const val FONDO_GLOBO = 0xF2101114.toInt()
private const val COLOR_TEXTO_GLOBO = 0xFFFFFFFF.toInt()

/** Ancho en pantalla del mini Trombito al dibujarlo (la parte con dibujo de la mascota, sin el margen del vector). */
internal const val ANCHO_TROMBITO_DP = 32f

/** Lo que mide la parte con dibujo de `mascota_rally` dentro de su viewBox de 108: desde (22, 18), 74 × 66. */
private const val CAJA_X = 22f
private const val CAJA_Y = 18f
private const val CAJA_ANCHO = 74f
private const val CAJA_ALTO = 66f
private const val VIEWBOX = 108f

private const val GROSOR_CONTORNO_DP = 1.5f
private const val GROSOR_HALO_DP = 1f
private const val DIRECCIONES_CONTORNO = 16

/** Texto del bocadillo: 16 sp, para leerlo de un vistazo conduciendo (antes 13). */
internal const val TEXTO_GLOBO_SP = 16f

/** Ancho máximo del bocadillo entero (con el avatar): cabe en un móvil de ~390 dp con holgura a los lados. */
internal const val ANCHO_MAXIMO_GLOBO_DP = 250f
private const val RELLENO_X_DP = 10f
private const val RELLENO_Y_DP = 6f
private const val BORDE_GLOBO_DP = 2f
private const val RADIO_GLOBO_DP = 10f
private const val PICO_GLOBO_DP = 8f

/** Las frases más largas (~60 caracteres con la firma del amigo) caben en tres líneas a 16 sp. */
internal const val LINEAS_GLOBO = 3

/** El mini Trombito del bocadillo, como avatar de quien habla: escala sobre su tamaño de marcador de antes. */
private const val ESCALA_AVATAR = 0.8f
private const val SEPARACION_AVATAR_DP = 8f

/** Pesos de luminancia (Rec. 601): la mascota se pasa a grises y se tiñe del color del fantasma. */
private const val LUM_R = 0.299f
private const val LUM_G = 0.587f
private const val LUM_B = 0.114f

/** Nombre de la imagen del bocadillo en el estilo: cambia con el fantasma y el texto. */
internal fun nombreImagenCharla(charla: CharlaEnMapa): String =
    "fantasma-charla-${charla.tipo.name.lowercase()}-${charla.color ?: 0}-${charla.texto.hashCode()}"

/** Color de un fantasma: dorado el RÉCORD, gris azulado la MEDIA y, el AMIGO, el de su miembro ([colorAmigo]). */
internal fun colorDeFantasma(
    tipo: TipoFantasma,
    colorAmigo: Int? = null,
): Int =
    when (tipo) {
        TipoFantasma.RECORD -> COLOR_FANTASMA_RECORD
        TipoFantasma.MEDIA -> COLOR_FANTASMA_MEDIA
        TipoFantasma.AMIGO -> colorAmigo ?: COLOR_FANTASMA_AMIGO_SUPLENTE
    }

/**
 * Bocadillo de un fantasma: cuerpo carbón con borde del color del fantasma, a la izquierda el mini Trombito de quien
 * habla como avatar, el texto blanco en negrita a [TEXTO_GLOBO_SP] (hasta [LINEAS_GLOBO] líneas) y un piquito centrado
 * abajo, hacia el fantasma.
 */
internal fun imagenCharla(
    contexto: Context,
    charla: CharlaEnMapa,
): Bitmap {
    val metricas = contexto.resources.displayMetrics
    val dp = metricas.density
    val pincel =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXTO_GLOBO
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, TEXTO_GLOBO_SP, metricas)
        }
    val avatar = trombitoFantasma(contexto, charla.tipo, charla.color)
    val anchoAvatar = avatar.width * ESCALA_AVATAR
    val altoAvatar = avatar.height * ESCALA_AVATAR
    val separacion = SEPARACION_AVATAR_DP * dp
    val anchoMaximo = ((ANCHO_MAXIMO_GLOBO_DP - 2 * RELLENO_X_DP) * dp - anchoAvatar - separacion).toInt()
    val texto =
        StaticLayout.Builder
            .obtain(charla.texto, 0, charla.texto.length, pincel, anchoMaximo)
            .setMaxLines(LINEAS_GLOBO)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    val anchoTexto = (0 until texto.lineCount).maxOfOrNull { texto.getLineWidth(it) } ?: 0f
    val ancho = anchoAvatar + separacion + anchoTexto + 2 * RELLENO_X_DP * dp
    val contenido = maxOf(texto.height.toFloat(), altoAvatar)
    val alto = contenido + 2 * RELLENO_Y_DP * dp
    val pico = PICO_GLOBO_DP * dp
    val bitmap = Bitmap.createBitmap(ancho.toInt() + 1, (alto + pico).toInt() + 1, Bitmap.Config.ARGB_8888)
    val lienzo = Canvas(bitmap)
    val borde = BORDE_GLOBO_DP * dp
    val cuerpo = RectF(borde / 2, borde / 2, ancho - borde / 2, alto - borde / 2)
    val centro = ancho / 2
    val forma =
        Path().apply {
            addRoundRect(cuerpo, RADIO_GLOBO_DP * dp, RADIO_GLOBO_DP * dp, Path.Direction.CW)
            moveTo(centro - pico, alto - borde / 2)
            lineTo(centro, alto + pico)
            lineTo(centro + pico, alto - borde / 2)
            close()
        }
    val trazo = Paint(Paint.ANTI_ALIAS_FLAG)
    trazo.color = FONDO_GLOBO
    lienzo.drawPath(forma, trazo)
    trazo.style = Paint.Style.STROKE
    trazo.strokeWidth = borde
    trazo.strokeJoin = Paint.Join.ROUND
    trazo.color = colorDeFantasma(charla.tipo, charla.color)
    lienzo.drawPath(forma, trazo)
    val izquierda = RELLENO_X_DP * dp
    lienzo.save()
    lienzo.translate(izquierda, RELLENO_Y_DP * dp + (contenido - altoAvatar) / 2)
    lienzo.scale(ESCALA_AVATAR, ESCALA_AVATAR)
    lienzo.drawBitmap(avatar, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    lienzo.restore()
    lienzo.save()
    lienzo.translate(izquierda + anchoAvatar + separacion, RELLENO_Y_DP * dp + (contenido - texto.height) / 2)
    texto.draw(lienzo)
    lienzo.restore()
    return bitmap
}

/**
 * El mini Trombito de un fantasma, avatar de su bocadillo (ya no es el marcador del mapa): la mascota con casco
 * (`mascota_rally`) pasada a grises y teñida del dorado del RÉCORD, del gris azulado de la MEDIA o del color del
 * miembro ([colorAmigo]) del AMIGO, con contorno carbón y un halo claro fino fuera. Solo se recorta a la parte con
 * dibujo; mide [ANCHO_TROMBITO_DP] dp de ancho.
 */
internal fun trombitoFantasma(
    contexto: Context,
    tipo: TipoFantasma,
    colorAmigo: Int? = null,
): Bitmap {
    val dp = contexto.resources.displayMetrics.density
    val escala = ANCHO_TROMBITO_DP * dp / CAJA_ANCHO
    val contorno = GROSOR_CONTORNO_DP * dp
    val halo = GROSOR_HALO_DP * dp
    val margen = ceil(contorno + halo).toInt() + 1
    val bitmap =
        Bitmap.createBitmap(
            ceil(CAJA_ANCHO * escala).toInt() + 2 * margen,
            ceil(CAJA_ALTO * escala).toInt() + 2 * margen,
            Bitmap.Config.ARGB_8888,
        )
    val lienzo = Canvas(bitmap)
    val dibujo = ContextCompat.getDrawable(contexto, R.drawable.mascota_rally)?.mutate() ?: return bitmap
    val lado = (VIEWBOX * escala).toInt()
    dibujo.setBounds(0, 0, lado, lado)
    val origenX = margen - CAJA_X * escala
    val origenY = margen - CAJA_Y * escala
    val pintar = { dx: Float, dy: Float ->
        lienzo.save()
        lienzo.translate(origenX + dx, origenY + dy)
        dibujo.draw(lienzo)
        lienzo.restore()
    }
    for ((color, radio) in listOf(COLOR_HALO_FANTASMA to contorno + halo, COLOR_CONTORNO_FANTASMA to contorno)) {
        dibujo.setTint(color)
        for (i in 0 until DIRECCIONES_CONTORNO) {
            val angulo = 2.0 * PI * i / DIRECCIONES_CONTORNO
            pintar((radio * cos(angulo)).toFloat(), (radio * sin(angulo)).toFloat())
        }
    }
    dibujo.setTintList(null)
    dibujo.colorFilter = filtroTinte(tipo, colorAmigo)
    pintar(0f, 0f)
    return bitmap
}

/** Filtro de color: grises (luminancia) por el tinte del fantasma, para que la mascota conserve su detalle. */
private fun filtroTinte(
    tipo: TipoFantasma,
    colorAmigo: Int?,
): ColorMatrixColorFilter {
    val tinte = tinteDe(tipo, colorAmigo)
    val sesgo = if (tipo == TipoFantasma.MEDIA) SESGO_GRIS else 0f
    val pesos = listOf(LUM_R, LUM_G, LUM_B)
    // Matriz 4×5 por filas (R, G, B, A): cada color de salida es la luminancia por su tinte, más el sesgo.
    val matriz = FloatArray(MATRIZ_TAMANO)
    tinte.forEachIndexed { fila, k ->
        pesos.forEachIndexed { columna, peso -> matriz[fila * COLUMNAS_MATRIZ + columna] = k * peso }
        matriz[fila * COLUMNAS_MATRIZ + COLUMNAS_MATRIZ - 1] = sesgo
    }
    matriz[MATRIZ_TAMANO - 2] = 1f
    return ColorMatrixColorFilter(ColorMatrix(matriz))
}

/**
 * Factores (R, G, B) por los que se multiplica la luminancia: fijos para el récord y la media, del miembro en el amigo.
 */
internal fun tinteDe(
    tipo: TipoFantasma,
    colorAmigo: Int?,
): List<Float> =
    when (tipo) {
        TipoFantasma.RECORD -> {
            listOf(1.25f, 1.0f, 0.35f)
        }

        TipoFantasma.MEDIA -> {
            listOf(0.9f, 1.0f, 1.12f)
        }

        TipoFantasma.AMIGO -> {
            val color = colorAmigo ?: COLOR_FANTASMA_AMIGO_SUPLENTE
            listOf(color shr 16 and 0xFF, color shr 8 and 0xFF, color and 0xFF)
                .map { canal -> BASE_TINTE_AMIGO + AMPLITUD_TINTE_AMIGO * canal / MAX_CANAL }
        }
    }

/** El tinte del amigo parte de un mínimo (los colores oscuros no apagan la mascota) y sube con cada canal del color. */
private const val BASE_TINTE_AMIGO = 0.35f
private const val AMPLITUD_TINTE_AMIGO = 1.0f
private const val MAX_CANAL = 255f

private const val SESGO_GRIS = 10f
private const val COLUMNAS_MATRIZ = 5
private const val MATRIZ_TAMANO = 20
