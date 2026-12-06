package app.trombito.rallycopilot.ui.navegacion.guiado

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import app.trombito.rallycopilot.ui.theme.SobreMapa

/** Colores del guiado, sobre el mapa y con el tema: carbón y ámbar en oscuro, superficie clara y latón en claro. */
internal object ColoresGuiado {
    val Carbon: Color
        @Composable @ReadOnlyComposable
        get() = SobreMapa.panelOpaco

    val Laton: Color
        @Composable @ReadOnlyComposable
        get() = SobreMapa.acento

    val Texto: Color
        @Composable @ReadOnlyComposable
        get() = SobreMapa.texto
}
