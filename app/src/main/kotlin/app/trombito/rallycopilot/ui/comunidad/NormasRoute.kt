package app.trombito.rallycopilot.ui.comunidad

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Conecta las normas con su ViewModel. El atrás del sistema y la flecha de la barra vuelven de la identidad a las
 * normas y, desde las normas, salen de la pantalla ([onVolver]); al terminar la identidad también se sale.
 */
@Composable
fun NormasRoute(
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NormasViewModel = hiltViewModel(),
) {
    val estado by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.listo.collect { onVolver() } }
    val atras = { if (!viewModel.onAtras()) onVolver() }
    BackHandler(onBack = atras)
    NormasScreen(
        estado = estado,
        acciones =
            AccionesNormas(
                onVolver = atras,
                onAceptarNormas = viewModel::onAceptarNormas,
                onSeudonimo = viewModel::onSeudonimo,
                onColor = viewModel::onColor,
                onEmpezar = viewModel::onEmpezar,
            ),
        modifier = modifier,
    )
}
