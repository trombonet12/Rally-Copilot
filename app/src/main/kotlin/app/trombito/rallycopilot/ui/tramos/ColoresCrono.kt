package app.trombito.rallycopilot.ui.tramos

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import app.trombito.rallycopilot.ui.navegacion.guiado.ColoresGuiado
import app.trombito.rallycopilot.ui.theme.LocalColoresRally

/** [colorDelta] con los colores del tema aplicado (claro u oscuro) y el texto del panel como neutro. */
@Composable
@ReadOnlyComposable
internal fun colorDeltaTema(ms: Long?): Color = colorDelta(ms, LocalColoresRally.current, ColoresGuiado.Texto)

/** [colorParcial] con los colores del tema aplicado. */
@Composable
@ReadOnlyComposable
internal fun colorParcialTema(diferenciaMs: Long?): Color =
    colorParcial(diferenciaMs, LocalColoresRally.current, ColoresGuiado.Texto)
