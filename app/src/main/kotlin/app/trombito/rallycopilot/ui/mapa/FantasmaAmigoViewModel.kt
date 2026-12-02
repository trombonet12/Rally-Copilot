package app.trombito.rallycopilot.ui.mapa

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.domain.comunidad.ProveedorFantasmaAmigo
import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.ui.comun.PARADA_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * El fantasma del amigo para el mapa (H46): el del líder del grupo (o el rival fijado) en la celda de la rejilla que se
 * recorre; null si no hay celda en curso, grupo o rival con curva. El mapa lo suma a los fantasmas del tramo con
 * [fantasmasConAmigo].
 */
@HiltViewModel
class FantasmaAmigoViewModel
    @Inject
    constructor(
        proveedor: ProveedorFantasmaAmigo,
    ) : ViewModel() {
        val fantasma: StateFlow<FantasmaEnCurso?> =
            proveedor.amigo
                .map { it?.fantasma }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), null)
    }

/** Los fantasmas del tramo ([delTramo]) más el del [amigo] (si lo hay), que se dibuja el último. */
internal fun fantasmasConAmigo(
    delTramo: List<FantasmaEnCurso>,
    amigo: FantasmaEnCurso?,
): List<FantasmaEnCurso> = if (amigo == null) delTramo else delTramo + amigo
