package app.trombito.rallycopilot.ui.comunidad

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.trombito.rallycopilot.domain.comunidad.CeldasCubiertas
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.domain.comunidad.RivalesFijados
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
 * que cubre el tramo. Sin rejilla descargada avisa de ello; sin grupos o sin tiempos, no hay nada que enseñar. Desde
 * ella se fija el rival contra el que correr en cada celda ([onCorrerContra], H46).
 */
@HiltViewModel
class GrupoTramoViewModel
    @Inject
    constructor(
        guardado: SavedStateHandle,
        repositorio: RepositorioComunidad,
        celdas: CeldasCubiertas,
        private val rivales: RivalesFijados,
    ) : ViewModel() {
        private val tramoId = guardado.toRoute<RutaTramo>().tramoId

        val uiState: StateFlow<ClasificacionUiState> =
            clasificacionDe(repositorio, rivales.fijados) { celdas.deTramo(tramoId) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), ClasificacionUiState())

        /** Fija a [autor] como rival en la celda [celdaId] del grupo [grupoId]; con null se vuelve al líder. */
        fun onCorrerContra(
            celdaId: String,
            grupoId: String,
            autor: String?,
        ) = rivales.fijar(celdaId, grupoId, autor)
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
