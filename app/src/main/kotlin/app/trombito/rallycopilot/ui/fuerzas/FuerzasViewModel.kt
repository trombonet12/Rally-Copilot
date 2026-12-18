package app.trombito.rallycopilot.ui.fuerzas

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.trombito.rallycopilot.domain.fuerzas.EstiloConduccion
import app.trombito.rallycopilot.domain.fuerzas.FuerzaG
import app.trombito.rallycopilot.domain.fuerzas.FuerzasEnVivo
import app.trombito.rallycopilot.domain.fuerzas.RepositorioEstilo
import app.trombito.rallycopilot.ui.RutaResumenViaje
import app.trombito.rallycopilot.ui.comun.PARADA_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Expone la fuerza G de ahora para el medidor del panel de conducción (null sin conducción o sin datos). */
@HiltViewModel
class FuerzasViewModel
    @Inject
    constructor(
        fuerzas: FuerzasEnVivo,
    ) : ViewModel() {
        val actual: StateFlow<FuerzaG?> = fuerzas.actual
    }

/** Expone el estilo de conducción de todos los viajes para la sección del perfil (null mientras no hay datos). */
@HiltViewModel
class EstiloTotalViewModel
    @Inject
    constructor(
        repositorio: RepositorioEstilo,
    ) : ViewModel() {
        val estilo: StateFlow<EstiloConduccion?> =
            repositorio.total().stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), null)
    }

/** Expone el estilo de conducción del viaje cuyo resumen se abre (null mientras no hay datos de ese viaje). */
@HiltViewModel
class EstiloViajeViewModel
    @Inject
    constructor(
        guardado: SavedStateHandle,
        repositorio: RepositorioEstilo,
    ) : ViewModel() {
        val estilo: StateFlow<EstiloConduccion?> =
            repositorio
                .delViaje(guardado.toRoute<RutaResumenViaje>().recorridoId)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), null)
    }
