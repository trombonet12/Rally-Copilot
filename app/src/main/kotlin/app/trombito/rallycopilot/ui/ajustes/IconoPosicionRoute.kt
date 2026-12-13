package app.trombito.rallycopilot.ui.ajustes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Une Ajustes > Mapa > Icono de posición con su ViewModel, sin lógica. */
@Composable
fun IconoPosicionRoute(
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: IconoPosicionViewModel = hiltViewModel(),
) {
    val estado by viewModel.uiState.collectAsStateWithLifecycle()
    IconoPosicionScreen(
        estado = estado,
        acciones =
            AccionesIconoPosicion(
                onVolver = onVolver,
                onIcono = viewModel::onIcono,
                onPrincipal = viewModel::onPrincipal,
                onAcento = viewModel::onAcento,
                onContorno = viewModel::onContorno,
                onHalo = viewModel::onHalo,
                onTamano = viewModel::onTamano,
                onDorsal = viewModel::onDorsal,
                onRestablecer = viewModel::onRestablecer,
            ),
        modifier = modifier,
    )
}
