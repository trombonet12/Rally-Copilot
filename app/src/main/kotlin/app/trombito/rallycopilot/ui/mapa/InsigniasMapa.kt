package app.trombito.rallycopilot.ui.mapa

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import app.trombito.rallycopilot.domain.marca.PaletaMarca

/*
 * Contenedores de los marcadores del mapa (iconografía 2.5): una forma por familia, para que se lean de un vistazo.
 * Son bitmaps con colores fijos (el mapa no sigue el tema de la app): claro, oscuro y satélite se ven por el borde de
 * contraste de cada forma. Todos los iconos van con trazo de 2,5 sobre la rejilla de 24.
 *
 *  - Radar: placa cuadrada de 32 dp, radio 8, ámbar relleno y dibujo carbón de 22 dp.
 *  - Incidencia: rombo de 38 dp de punta a punta, carbón con borde ámbar (rojo relleno con borde blanco si es grave;
 *    borde discontinuo si está programada) y dibujo blanco de 19 dp.
 *  - Aviso de vía: disco de 28 dp, carbón con borde crema (ámbar si es de «cuidado») y dibujo blanco de 19 dp.
 */

/** Lado de la placa del radar y su esquina redondeada. */
internal const val LADO_PLACA_RADAR_DP = 32f
internal const val RADIO_PLACA_RADAR_DP = 8f
internal const val DIBUJO_PLACA_RADAR_DP = 22f
private const val BORDE_PLACA_RADAR_DP = 1.5f

/** El rombo es un cuadrado de [LADO_ROMBO_DP] girado 45 grados (38 dp de punta a punta); el bitmap deja margen. */
internal const val LADO_ROMBO_DP = 27f
internal const val LADO_BITMAP_ROMBO_DP = 40f
internal const val DIBUJO_ROMBO_DP = 19f
private const val RADIO_ROMBO_DP = 5f
private const val BORDE_ROMBO_DP = 2.5f
private const val BORDE_ROMBO_GRAVE_DP = 2f
private const val RAYA_PROGRAMADA_DP = 4f
private const val HUECO_PROGRAMADA_DP = 3f
private const val ROTACION_ROMBO_GRADOS = 45f

/** El disco del aviso de vía. */
internal const val LADO_DISCO_AVISO_DP = 28f
internal const val DIBUJO_DISCO_AVISO_DP = 19f
private const val BORDE_DISCO_AVISO_DP = 1.75f

/** Carbón translúcido del fondo del rombo y del disco. */
private const val FONDO_INSIGNIA = 0xF00E0F12.toInt()

/** Crema del borde del aviso de vía corriente. */
internal const val COLOR_BORDE_AVISO = 0xFFF2EDE0.toInt()

/** Placa cuadrada ámbar con el [icono] del radar en carbón. */
internal fun placaRadar(
    contexto: Context,
    @DrawableRes icono: Int,
): Bitmap {
    val dp = contexto.resources.displayMetrics.density
    val lado = (LADO_PLACA_RADAR_DP * dp).toInt()
    val bitmap = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
    val lienzo = Canvas(bitmap)
    val borde = BORDE_PLACA_RADAR_DP * dp
    val rect = RectF(borde / 2, borde / 2, lado - borde / 2, lado - borde / 2)
    val radio = RADIO_PLACA_RADAR_DP * dp
    val pincel = Paint(Paint.ANTI_ALIAS_FLAG)
    pincel.color = PaletaMarca.AVISO
    lienzo.drawRoundRect(rect, radio, radio, pincel)
    pincel.style = Paint.Style.STROKE
    pincel.strokeWidth = borde
    pincel.color = PaletaMarca.CARBON
    lienzo.drawRoundRect(rect, radio, radio, pincel)
    dibujarIcono(contexto, lienzo, icono, lado / 2f, DIBUJO_PLACA_RADAR_DP * dp, PaletaMarca.CARBON)
    return bitmap
}

/**
 * Rombo de incidencia con el [icono] en blanco. [grave]: relleno rojo y borde blanco; [programada]: borde discontinuo.
 */
internal fun romboIncidencia(
    contexto: Context,
    @DrawableRes icono: Int,
    grave: Boolean,
    programada: Boolean,
): Bitmap {
    val dp = contexto.resources.displayMetrics.density
    val lado = (LADO_BITMAP_ROMBO_DP * dp).toInt()
    val centro = lado / 2f
    val bitmap = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
    val lienzo = Canvas(bitmap)
    val medio = LADO_ROMBO_DP * dp / 2
    val rect = RectF(centro - medio, centro - medio, centro + medio, centro + medio)
    val radio = RADIO_ROMBO_DP * dp
    val pincel = Paint(Paint.ANTI_ALIAS_FLAG)
    lienzo.save()
    lienzo.rotate(ROTACION_ROMBO_GRADOS, centro, centro)
    pincel.color = if (grave) PaletaMarca.ROJO_ACENTO else FONDO_INSIGNIA
    lienzo.drawRoundRect(rect, radio, radio, pincel)
    pincel.style = Paint.Style.STROKE
    pincel.strokeWidth = (if (grave) BORDE_ROMBO_GRAVE_DP else BORDE_ROMBO_DP) * dp
    pincel.color = if (grave) Color.WHITE else PaletaMarca.AVISO
    if (programada) {
        pincel.pathEffect = DashPathEffect(floatArrayOf(RAYA_PROGRAMADA_DP * dp, HUECO_PROGRAMADA_DP * dp), 0f)
    }
    lienzo.drawRoundRect(rect, radio, radio, pincel)
    lienzo.restore()
    dibujarIcono(contexto, lienzo, icono, centro, DIBUJO_ROMBO_DP * dp, Color.WHITE)
    return bitmap
}

/** Disco carbón de un aviso de vía con borde crema ([cuidado]: ámbar) y el [icono] en blanco. */
internal fun insigniaAviso(
    contexto: Context,
    @DrawableRes icono: Int,
    cuidado: Boolean,
): Bitmap {
    val dp = contexto.resources.displayMetrics.density
    val lado = (LADO_DISCO_AVISO_DP * dp).toInt()
    val bitmap = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
    val lienzo = Canvas(bitmap)
    val borde = BORDE_DISCO_AVISO_DP * dp
    val centro = lado / 2f
    val radio = centro - borde / 2
    val pincel = Paint(Paint.ANTI_ALIAS_FLAG)
    pincel.color = FONDO_INSIGNIA
    lienzo.drawCircle(centro, centro, radio, pincel)
    pincel.style = Paint.Style.STROKE
    pincel.strokeWidth = borde
    pincel.color = if (cuidado) PaletaMarca.AVISO else COLOR_BORDE_AVISO
    lienzo.drawCircle(centro, centro, radio, pincel)
    dibujarIcono(contexto, lienzo, icono, centro, DIBUJO_DISCO_AVISO_DP * dp, Color.WHITE)
    return bitmap
}

/** Dibuja el [icono] vectorial de [ladoPx] píxeles centrado en ([centro], [centro]) y teñido de [color]. */
@Suppress("LongParameterList") // contexto, lienzo, icono, centro, lado y color: los datos de un solo trazo
private fun dibujarIcono(
    contexto: Context,
    lienzo: Canvas,
    @DrawableRes icono: Int,
    centro: Float,
    ladoPx: Float,
    color: Int,
) {
    ContextCompat.getDrawable(contexto, icono)?.mutate()?.let { dibujo ->
        val medio = (ladoPx / 2).toInt()
        val c = centro.toInt()
        dibujo.setBounds(c - medio, c - medio, c + medio, c + medio)
        dibujo.setTint(color)
        dibujo.draw(lienzo)
    }
}
