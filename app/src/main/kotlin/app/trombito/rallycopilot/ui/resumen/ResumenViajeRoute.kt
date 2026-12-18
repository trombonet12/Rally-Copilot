package app.trombito.rallycopilot.ui.resumen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.trombito.rallycopilot.ui.comunidad.GrupoViajeViewModel
import app.trombito.rallycopilot.ui.comunidad.seccionGrupoViaje
import app.trombito.rallycopilot.ui.fuerzas.EstiloViajeViewModel

/**
 * Conecta el resumen de un viaje con su ViewModel y el mapa real; [grupo] aporta tu puesto en el grupo. Con
 * [onRepeticion] la cabecera lleva el botón «Repetición».
 */
@Suppress("LongParameterList") // los tres ViewModels llegan inyectables para las pruebas
@Composable
fun ResumenViajeRoute(
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    onRepeticion: (() -> Unit)? = null,
    viewModel: ResumenViajeViewModel = hiltViewModel(),
    grupo: GrupoViajeViewModel = hiltViewModel(),
    estiloViewModel: EstiloViajeViewModel = hiltViewModel(),
) {
    val estado by viewModel.uiState.collectAsStateWithLifecycle()
    val clasificacion by grupo.uiState.collectAsStateWithLifecycle()
    val estiloViaje by estiloViewModel.estilo.collectAsStateWithLifecycle()
    ResumenViajeScreen(
        estado = estado,
        onVolver = onVolver,
        mapa = MapaResumenReal,
        modifier = modifier,
        seccionGrupo = { seccionGrupoViaje(clasificacion) },
        estiloViaje = estiloViaje,
        onRepeticion = onRepeticion,
    )
}
