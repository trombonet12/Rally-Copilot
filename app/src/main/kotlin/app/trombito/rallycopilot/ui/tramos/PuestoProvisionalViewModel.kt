package app.trombito.rallycopilot.ui.tramos

import androidx.lifecycle.ViewModel
import app.trombito.rallycopilot.domain.comunidad.ProveedorPuestoProvisional
import app.trombito.rallycopilot.domain.comunidad.PuestoProvisional
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** Expone el puesto provisional del grupo en la celda en curso (H41) para la píldora del HUD del cronómetro. */
@HiltViewModel
class PuestoProvisionalViewModel
    @Inject
    constructor(
        proveedor: ProveedorPuestoProvisional,
    ) : ViewModel() {
        val puesto: StateFlow<PuestoProvisional?> = proveedor.puesto
    }
