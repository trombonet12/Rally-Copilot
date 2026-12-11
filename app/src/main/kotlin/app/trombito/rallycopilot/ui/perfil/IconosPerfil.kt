package app.trombito.rallycopilot.ui.perfil

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private const val LADO = 24f

private fun icono(
    nombre: String,
    trazado: String,
): ImageVector =
    ImageVector
        .Builder(
            name = nombre,
            defaultWidth = LADO.dp,
            defaultHeight = LADO.dp,
            viewportWidth = LADO,
            viewportHeight = LADO,
        ).addPath(pathData = addPathNodes(trazado), fill = SolidColor(Color.Black))
        .build()

/** Iconos propios de las franjas del mapa de calor: el sol saliendo y poniéndose sobre el horizonte. */
internal object IconosPerfil {
    /** Medio sol sobre el horizonte con una flecha hacia arriba. */
    val Amanecer: ImageVector by lazy {
        icono("Amanecer", "M6 17a6 6 0 0 1 12 0zM2 19h20v2H2zM12 3l4 4h-3v3h-2V7H8z")
    }

    /** Medio sol sobre el horizonte con una flecha hacia abajo. */
    val Atardecer: ImageVector by lazy {
        icono("Atardecer", "M6 17a6 6 0 0 1 12 0zM2 19h20v2H2zM12 10l4-4h-3V3h-2v3H8z")
    }
}
