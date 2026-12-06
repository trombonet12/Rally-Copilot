package app.trombito.rallycopilot.ui.maniobras

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.res.vectorResource
import app.trombito.rallycopilot.ui.theme.LocalTemaOscuro
import app.trombito.rallycopilot.ui.theme.SobreMapa

/** Colores con los que están dibujados los vectores `ic_man_a_*` (pensados para carbón con ámbar). */
private val HALO_ORIGINAL = Color(0xFF0E0F12)
private val PRINCIPAL_ORIGINAL = Color(0xFFE5AB46)
private val SECUNDARIO_ORIGINAL = Color(0xFF8A8F98)
private val ANILLO_ORIGINAL = Color(0xFFFFFFFF)

/**
 * Los cuatro papeles de color de un icono de maniobra de estilo chevron: [halo] (el borde que separa la flecha del
 * fondo), [principal] (la flecha, ámbar en oscuro y latón en claro), [secundario] (la carretera que sigue recta) y
 * [anillo] (el anillo y los marcadores de una rotonda).
 */
internal data class PaletaIconoManiobra(
    val halo: Color,
    val principal: Color,
    val secundario: Color,
    val anillo: Color,
) {
    /** Con la paleta original no hay nada que recolorear. */
    val esOriginal: Boolean
        get() = this == ORIGINAL

    /** El color con el que se pinta [original] (los colores que no son de ningún papel se quedan como están). */
    fun traducir(original: Color): Color =
        when (original) {
            HALO_ORIGINAL -> halo
            PRINCIPAL_ORIGINAL -> principal
            SECUNDARIO_ORIGINAL -> secundario
            ANILLO_ORIGINAL -> anillo
            else -> original
        }

    companion object {
        val ORIGINAL = PaletaIconoManiobra(HALO_ORIGINAL, PRINCIPAL_ORIGINAL, SECUNDARIO_ORIGINAL, ANILLO_ORIGINAL)
    }
}

/**
 * Paleta del tema para los iconos sobre el panel del banner. Oscuro = la original (carbón y ámbar, sin cambios);
 * claro = halo del color del panel, flecha en latón oscuro, carretera en gris de texto secundario y anillo en el
 * color de texto.
 */
@Composable
internal fun paletaIconoManiobra(): PaletaIconoManiobra {
    val oscuro = LocalTemaOscuro.current
    val panel = SobreMapa.panelOpaco
    val acento = SobreMapa.acento
    val secundario = SobreMapa.textoSecundario
    val texto = SobreMapa.texto
    return if (oscuro) {
        PaletaIconoManiobra.ORIGINAL
    } else {
        PaletaIconoManiobra(halo = panel, principal = acento, secundario = secundario, anillo = texto)
    }
}

/** El vector de [recurso] con los colores traducidos a [paleta]; con la paleta original, el vector tal cual. */
@Composable
internal fun vectorManiobra(
    recurso: Int,
    paleta: PaletaIconoManiobra,
): ImageVector {
    val original = ImageVector.vectorResource(recurso)
    return remember(original, paleta) { if (paleta.esOriginal) original else original.recolorear(paleta) }
}

/** Copia del vector con cada trazo y relleno sólido pasado por [paleta]. */
internal fun ImageVector.recolorear(paleta: PaletaIconoManiobra): ImageVector {
    val constructor =
        ImageVector.Builder(
            name = name,
            defaultWidth = defaultWidth,
            defaultHeight = defaultHeight,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            tintColor = tintColor,
            tintBlendMode = tintBlendMode,
            autoMirror = autoMirror,
        )
    root.forEach { constructor.agregar(it, paleta) }
    return constructor.build()
}

private fun ImageVector.Builder.agregar(
    nodo: VectorNode,
    paleta: PaletaIconoManiobra,
) {
    when (nodo) {
        is VectorPath -> {
            addPath(
                pathData = nodo.pathData,
                pathFillType = nodo.pathFillType,
                name = nodo.name,
                fill = nodo.fill?.traducir(paleta),
                fillAlpha = nodo.fillAlpha,
                stroke = nodo.stroke?.traducir(paleta),
                strokeAlpha = nodo.strokeAlpha,
                strokeLineWidth = nodo.strokeLineWidth,
                strokeLineCap = nodo.strokeLineCap,
                strokeLineJoin = nodo.strokeLineJoin,
                strokeLineMiter = nodo.strokeLineMiter,
                trimPathStart = nodo.trimPathStart,
                trimPathEnd = nodo.trimPathEnd,
                trimPathOffset = nodo.trimPathOffset,
            )
        }

        is VectorGroup -> {
            addGroup(
                name = nodo.name,
                rotate = nodo.rotation,
                pivotX = nodo.pivotX,
                pivotY = nodo.pivotY,
                scaleX = nodo.scaleX,
                scaleY = nodo.scaleY,
                translationX = nodo.translationX,
                translationY = nodo.translationY,
                clipPathData = nodo.clipPathData,
            )
            nodo.forEach { agregar(it, paleta) }
            clearGroup()
        }
    }
}

private fun Brush.traducir(paleta: PaletaIconoManiobra): Brush =
    if (this is SolidColor) SolidColor(paleta.traducir(value)) else this

/** Color del número de salida de la rotonda (ámbar en oscuro, latón en claro) y del halo que lo separa del anillo. */
@Composable
internal fun colorNumeroRotonda(): Color = paletaIconoManiobra().principal

@Composable
internal fun haloNumeroRotonda(): Color = paletaIconoManiobra().halo
