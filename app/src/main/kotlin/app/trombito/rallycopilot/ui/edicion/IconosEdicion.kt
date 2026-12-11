package app.trombito.rallycopilot.ui.edicion

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.ui.comun.Iconos

// Iconos de Material (Apache 2.0) como vectores propios, igual que `Iconos`: el editor de notas los usa para fusionar y
// dividir. Van aparte para no mezclarlos con el catálogo común.

private const val LADO = 24f

private fun iconoEdicion(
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

private val IconoFusionar: ImageVector by lazy {
    iconoEdicion(
        "Fusionar",
        "M17 20.41L18.41 19 15 15.59 13.59 17 17 20.41zM7.5 8H11v5.59L5.59 19 7 20.41l6-6V8h3.5L12 3.5 7.5 8z",
    )
}

private val IconoDividir: ImageVector by lazy {
    iconoEdicion(
        "Dividir",
        "M14 4l2.29 2.29-2.88 2.88 1.42 1.42 2.88-2.88L20 10V4zm-4 0H4v6l2.29-2.29 4.71 4.7V20h2v-8.41l-5.29-5.3z",
    )
}

/** Dos caminos que se unen en uno: «Fusionar con la siguiente». */
val Iconos.Fusionar: ImageVector get() = IconoFusionar

/** Un camino que se parte en dos: «Dividir». */
val Iconos.Dividir: ImageVector get() = IconoDividir
