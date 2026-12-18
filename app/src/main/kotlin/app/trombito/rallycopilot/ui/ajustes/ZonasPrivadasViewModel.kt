package app.trombito.rallycopilot.ui.ajustes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.domain.ajustes.RepositorioAjustesConduccion
import app.trombito.rallycopilot.domain.repeticion.RepositorioZonasPrivadas
import app.trombito.rallycopilot.domain.repeticion.ZonaPrivadaGuardada
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.security.SecureRandom
import javax.inject.Inject

/** Un punto que la app ya conoce y se ofrece como zona; no se activa hasta que el usuario guarda la zona. */
enum class TipoSugerencia(
    val idZona: String,
) {
    CASA(ID_ZONA_CASA),
    TRABAJO(ID_ZONA_TRABAJO),
}

data class SugerenciaZona(
    val tipo: TipoSugerencia,
    val punto: PuntoGeo,
)

/** Las zonas guardadas y las sugerencias que aún no son zona. */
data class ZonasPrivadasUiState(
    val zonas: List<ZonaPrivadaGuardada> = emptyList(),
    val sugerencias: List<SugerenciaZona> = emptyList(),
)

/**
 * Presentación de Ajustes > Zonas privadas: la lista de zonas, las sugerencias de casa y trabajo (solo si están
 * fijadas y todavía no son zona) y guardar o borrar. Todo local, sin Room.
 */
@HiltViewModel
class ZonasPrivadasViewModel
    @Inject
    constructor(
        private val zonas: RepositorioZonasPrivadas,
        ajustes: RepositorioAjustesConduccion,
    ) : ViewModel() {
        /** La semilla del desfase secreto de cada zona: criptográficamente aleatoria, es un secreto de privacidad. */
        private val semilla = SecureRandom()

        val uiState: StateFlow<ZonasPrivadasUiState> =
            combine(zonas.zonas, ajustes.ajustes) { guardadas, conduccion ->
                val ocupadas = guardadas.map { it.id }.toSet()
                val sugeridas =
                    listOfNotNull(
                        conduccion.casa?.let { SugerenciaZona(TipoSugerencia.CASA, it) },
                        conduccion.trabajo?.let { SugerenciaZona(TipoSugerencia.TRABAJO, it) },
                    ).filter { it.tipo.idZona !in ocupadas }
                ZonasPrivadasUiState(guardadas, sugeridas)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ZonasPrivadasUiState())

        /** Valida y guarda el [borrador]; devuelve el error (y no guarda nada) o null si quedó guardada. */
        fun onGuardar(borrador: BorradorZona): ErrorZona? {
            val existente = uiState.value.zonas.firstOrNull { it.id == borrador.id }
            return when (val resultado = validarZona(borrador, semilla.nextLong(), existente)) {
                is ResultadoZona.Invalida -> {
                    resultado.error
                }

                is ResultadoZona.Valida -> {
                    viewModelScope.launch { zonas.guardar(resultado.zona) }
                    null
                }
            }
        }

        fun onBorrar(id: String) {
            viewModelScope.launch { zonas.borrar(id) }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
