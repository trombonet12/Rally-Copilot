package app.trombito.rallycopilot.ui.ajustes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Conecta Ajustes > Zonas privadas con su ViewModel. */
@Composable
fun ZonasPrivadasRoute(
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ZonasPrivadasViewModel = hiltViewModel(),
) {
    val estado by viewModel.uiState.collectAsStateWithLifecycle()
    ZonasPrivadasScreen(
        estado = estado,
        onVolver = onVolver,
        onGuardar = viewModel::onGuardar,
        onBorrar = viewModel::onBorrar,
        modifier = modifier,
    )
}
