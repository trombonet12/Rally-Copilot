package app.trombito.rallycopilot.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import app.trombito.rallycopilot.domain.ajustes.TamanoTextoConduccion

/**
 * El tamaño del texto de conducción elegido en Ajustes. Lo provee `MainActivity` con el valor guardado; el cartel de
 * maniobra ([factorCartel]) y las notas del carrete ([factorNotas]) lo leen. Sin proveedor (tests, galería de
 * depuración) vale el predeterminado.
 */
val LocalTamanoTextoConduccion = staticCompositionLocalOf { TamanoTextoConduccion.PREDETERMINADO }

/**
 * Cuánto crece el cartel de la próxima maniobra (cifra, frase, calle e icono) respecto al de la 2.5: ×1 en
 * [TamanoTextoConduccion.NORMAL], ×1,4 por defecto y ×1,65 en el máximo. La ficha «Luego» y el modo apaisado crecen
 * una fracción (ver `BannerManiobra`): van justos de ancho.
 */
fun TamanoTextoConduccion.factorCartel(): Float =
    when (this) {
        TamanoTextoConduccion.NORMAL -> 1f
        TamanoTextoConduccion.GRANDE -> FACTOR_CARTEL_GRANDE
        TamanoTextoConduccion.MUY_GRANDE -> FACTOR_CARTEL_MUY_GRANDE
    }

/**
 * Cuánto crecen las notas del carrete respecto a la 2.5: ×1, ×1,17 por defecto y ×1,35. La letra de la nota la limita
 * además el ancho de la tarjeta (se elige para la peor nota posible), así que el tope sube pero la letra solo crece si
 * cabe.
 */
fun TamanoTextoConduccion.factorNotas(): Float =
    when (this) {
        TamanoTextoConduccion.NORMAL -> 1f
        TamanoTextoConduccion.GRANDE -> FACTOR_NOTAS_GRANDE
        TamanoTextoConduccion.MUY_GRANDE -> FACTOR_NOTAS_MUY_GRANDE
    }

private const val FACTOR_CARTEL_GRANDE = 1.4f
private const val FACTOR_CARTEL_MUY_GRANDE = 1.65f
private const val FACTOR_NOTAS_GRANDE = 1.17f
private const val FACTOR_NOTAS_MUY_GRANDE = 1.35f
