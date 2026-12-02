package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Conecta la lista de grupos con su ViewModel. [unirse] es el de toda la actividad (el mismo que atiende al escáner y
 * a los enlaces abiertos desde fuera); [onVerNormas], [onEscanear] y [onAbrirGrupo] son los destinos.
 */
@Composable
@Suppress("LongParameterList") // tres destinos, el ViewModel compartido de unirse y el propio
fun GruposRoute(
    unirse: UnirseViewModel,
    onVolver: () -> Unit,
    onVerNormas: () -> Unit,
    onEscanear: () -> Unit,
    onAbrirGrupo: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GruposViewModel = hiltViewModel(),
) {
    val estado by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.creado.collect(onAbrirGrupo) }
    GruposScreen(
        estado = estado,
        acciones =
            AccionesGrupos(
                onVolver = onVolver,
                onVerNormas = onVerNormas,
                onAbrirGrupo = onAbrirGrupo,
                onCrear = viewModel::onCrear,
                onAbrirCrear = viewModel::onAbrirCrear,
                onAbrirUnirse = viewModel::onAbrirUnirse,
                onCerrarDialogo = viewModel::onCerrarDialogo,
                onEscanear = {
                    viewModel.onCerrarDialogo()
                    onEscanear()
                },
                onEditarIdentidad = viewModel::onAbrirIdentidad,
                identidad =
                    AccionesIdentidad(
                        onSeudonimo = viewModel::onSeudonimo,
                        onColor = viewModel::onColor,
                        onGuardar = viewModel::onGuardarIdentidad,
                        onCancelar = viewModel::onCerrarDialogo,
                    ),
                onPegarEnlace = { texto ->
                    viewModel.onCerrarDialogo()
                    unirse.recibir(texto)
                },
            ),
        modifier = modifier,
    )
}
