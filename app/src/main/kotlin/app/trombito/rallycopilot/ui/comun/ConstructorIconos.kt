package app.trombito.rallycopilot.ui.comun

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private const val LADO_VECTOR = 24f

/** Grosor del trazo de la interfaz (el de los trofeos); lo que se lee conduciendo usa 2,5. Rejilla de 24, margen 2. */
internal const val GROSOR_INTERFAZ = 2f

/**
 * Pincel de un icono de trazo (sistema de iconos 2.5): una sola tinta (negra; se tiñe al pintarla), extremos y uniones
 * redondos, contorno por defecto. El relleno solo se usa en puntas, siluetas y puntos.
 */
internal class TrazosIcono(
    private val constructor: ImageVector.Builder,
    private val grosor: Float,
) {
    /** Contorno: el caso normal. Varios subtrazados pueden ir en un mismo texto. */
    fun linea(
        trazado: String,
        alfa: Float = 1f,
    ) {
        constructor.addPath(
            pathData = addPathNodes(trazado),
            stroke = SolidColor(Color.Black),
            strokeAlpha = alfa,
            strokeLineWidth = grosor,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }

    /** Solo relleno: puntos y siluetas pequeñas. */
    fun macizo(trazado: String) {
        constructor.addPath(pathData = addPathNodes(trazado), fill = SolidColor(Color.Black))
    }

    /** Contorno y relleno a la vez: estado activado (el favorito). */
    fun lleno(trazado: String) {
        constructor.addPath(
            pathData = addPathNodes(trazado),
            fill = SolidColor(Color.Black),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = grosor,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
}

/** Icono de 24 × 24 dp hecho de trazos propios; [grosor] por familia (2 interfaz, 2,5 lo que se lee conduciendo). */
internal fun iconoTrazo(
    nombre: String,
    grosor: Float = GROSOR_INTERFAZ,
    bloque: TrazosIcono.() -> Unit,
): ImageVector {
    val constructor =
        ImageVector.Builder(
            name = nombre,
            defaultWidth = LADO_VECTOR.dp,
            defaultHeight = LADO_VECTOR.dp,
            viewportWidth = LADO_VECTOR,
            viewportHeight = LADO_VECTOR,
        )
    TrazosIcono(constructor, grosor).bloque()
    return constructor.build()
}
