package app.trombito.rallycopilot.ui.mapa

import androidx.compose.runtime.Composable
import app.trombito.rallycopilot.ui.copiloto.CopilotoEnMapa
import app.trombito.rallycopilot.ui.copiloto.DialogoVozCopiloto

/** El diálogo para elegir la voz del copiloto en el primer uso. */
@Composable
internal fun DialogoVozSiToca(copiloto: CopilotoEnMapa) {
    if (!copiloto.estado.pedirVoz) return
    DialogoVozCopiloto(
        onElegir = copiloto.acciones.onElegirVoz,
        onProbar = copiloto.acciones.onProbarVoz,
        onPosponer = copiloto.acciones.onPosponerVoz,
        sharvard = copiloto.vozSharvard,
        onDescargar = copiloto.acciones.onDescargarVoz,
    )
}

/**
 * Menú desplegado desde la columna de botones: solo uno a la vez. [COPILOTO] es el menú de modos del casco (lo pinta
 * el propio botón, [app.trombito.rallycopilot.ui.copiloto.BotonModoCopiloto]) y [CAPAS] el panel de capas.
 */
internal enum class MenuMapa { NINGUNO, CAPAS, COPILOTO }

internal class MenuAbierto(
    val actual: MenuMapa,
    val cambiar: (MenuMapa) -> Unit,
) {
    /** Abre [menu], o lo cierra si ya estaba abierto. */
    fun alternar(menu: MenuMapa) = cambiar(if (actual == menu) MenuMapa.NINGUNO else menu)
}
