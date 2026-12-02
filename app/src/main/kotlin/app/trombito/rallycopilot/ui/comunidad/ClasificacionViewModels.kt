package app.trombito.rallycopilot.ui.comunidad

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.ui.RutaResumenViaje
import app.trombito.rallycopilot.ui.RutaTramo
import app.trombito.rallycopilot.ui.comun.PARADA_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * La pestaña «Grupo» de la ficha de un tramo: la clasificación, en cada uno de mis grupos, de las celdas de la rejilla
 * que cubre el tramo. Sin rejilla descargada avisa de ello; sin grupos o sin tiempos, no hay nada que enseñar.
 */
@HiltViewModel
class GrupoTramoViewModel
    @Inject
    constructor(
        guardado: SavedStateHandle,
        repositorio: RepositorioComunidad,
        celdas: CeldasCubiertas,
    ) : ViewModel() {
        private val tramoId = guardado.toRoute<RutaTramo>().tramoId

        val uiState: StateFlow<ClasificacionUiState> =
            clasificacionDe(repositorio) { celdas.deTramo(tramoId) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), ClasificacionUiState())
    }

/**
 * Tu puesto en el grupo en el resumen de un viaje: la clasificación de las celdas que el viaje recorrió entera, de la
 * que sale tu puesto y cuánto te saca el líder en cada una.
 */
@HiltViewModel
class GrupoViajeViewModel
    @Inject
    constructor(
        guardado: SavedStateHandle,
        repositorio: RepositorioComunidad,
        celdas: CeldasCubiertas,
    ) : ViewModel() {
        private val recorridoId = guardado.toRoute<RutaResumenViaje>().recorridoId

        val uiState: StateFlow<ClasificacionUiState> =
            clasificacionDe(repositorio) { celdas.deViaje(recorridoId) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), ClasificacionUiState())
    }
