package app.trombito.rallycopilot.ui.resumen

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.ui.comun.Maniobra

private const val LADO = 24f
private const val GROSOR = 2.4f

private fun relleno(
    nombre: String,
    trazado: String,
): ImageVector =
    ImageVector
        .Builder(nombre, LADO.dp, LADO.dp, LADO, LADO)
        .addPath(pathData = addPathNodes(trazado), fill = SolidColor(Color.Black))
        .build()

private fun trazo(
    nombre: String,
    trazado: String,
): ImageVector =
    ImageVector
        .Builder(nombre, LADO.dp, LADO.dp, LADO, LADO)
        .addPath(
            pathData = addPathNodes(trazado),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = GROSOR,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()

/** Iconos de maniobra del análisis de fuerzas G: dos barras para frenar, un play para acelerar, flechas para girar. */
internal object IconosFuerzas {
    val Frenada: ImageVector by lazy { relleno("Frenada", "M6,5 H10 V19 H6Z M14,5 H18 V19 H14Z") }

    val Aceleracion: ImageVector by lazy { relleno("Aceleracion", "M8,5 V19 L19,12Z") }

    val CurvaIzquierda: ImageVector by lazy {
        trazo("CurvaIzquierda", "M18,20 V12 Q18,7 13,7 H6 M10,3 L6,7 L10,11")
    }

    val CurvaDerecha: ImageVector by lazy {
        trazo("CurvaDerecha", "M6,20 V12 Q6,7 11,7 H18 M14,3 L18,7 L14,11")
    }

    fun de(maniobra: Maniobra): ImageVector =
        when (maniobra) {
            Maniobra.FRENANDO -> Frenada
            Maniobra.ACELERANDO -> Aceleracion
            Maniobra.CURVA_IZQUIERDA -> CurvaIzquierda
            Maniobra.CURVA_DERECHA -> CurvaDerecha
        }
}
