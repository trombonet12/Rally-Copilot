package app.trombito.rallycopilot.ui.mapa

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.domain.ajustes.RepositorioAjustesConduccion
import app.trombito.rallycopilot.domain.notas.ProveedorNotas
import app.trombito.rallycopilot.motor.voz.HojaFiltrada
import app.trombito.rallycopilot.ui.comun.PARADA_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Las curvas y avisos de la hoja vigente cercanos a la posición, para pintarlos en el mapa (libre y guiado). Solo
 * emite cuando cambia el conjunto visible (se pasa una nota, entra otra en la ventana), no con cada fijación. Parte de
 * la hoja sin los avisos que el piloto ha desactivado (cruces, puentes, rotondas, resaltos, rasantes): lo que se ve
 * en el mapa es lo que se dice y lo que sale en el carrete.
 */
@HiltViewModel
class NotasMapaViewModel
    @Inject
    constructor(
        proveedor: ProveedorNotas,
        ajustes: RepositorioAjustesConduccion,
    ) : ViewModel() {
        private val hojaFiltrada = HojaFiltrada()

        val notasMapa: StateFlow<NotasEnMapa> =
            combine(proveedor.notas, ajustes.ajustes) { notas, preferencias ->
                notas?.let { it.copy(hoja = hojaFiltrada.de(it.hoja, preferencias.filtroIndicaciones)) }
            }.map { notasEnMapa(it) }
                .distinctUntilChanged()
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), NotasEnMapa())
    }
