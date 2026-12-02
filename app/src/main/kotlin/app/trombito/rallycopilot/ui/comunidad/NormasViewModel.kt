package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.motor.comunidad.Identidad
import app.trombito.rallycopilot.motor.comunidad.PaletaMiembros
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Los dos pasos de la pantalla única: leer las normas y elegir seudónimo y color. */
enum class PasoNormas { NORMAS, IDENTIDAD }

/** Estado de [NormasScreen]. [seudonimo] es el texto tal como se escribe (aún sin sanear). */
@Immutable
data class NormasUiState(
    val paso: PasoNormas = PasoNormas.NORMAS,
    val seudonimo: String = "",
    val color: Int = PaletaMiembros.colores.first(),
    val guardando: Boolean = false,
    val fallo: Boolean = false,
) {
    /** Se puede empezar: hay algún carácter visible y no se está guardando. */
    val puedeEmpezar: Boolean get() = seudonimo.isNotBlank() && !guardando

    /** El seudónimo como saldrá en el grupo (saneado y cortado a 20). */
    val seudonimoFinal: String get() = Identidad.sanearSeudonimo(seudonimo)
}

/**
 * Normas de la comunidad: al aceptarlas se pasa a elegir seudónimo y color, y solo al confirmar se llama a
 * [RepositorioComunidad.aceptarNormas] (hasta entonces no se guarda ni sale nada del móvil). Al terminar emite en
 * [listo].
 */
@HiltViewModel
class NormasViewModel
    @Inject
    constructor(
        private val repositorio: RepositorioComunidad,
    ) : ViewModel() {
        private val estado = MutableStateFlow(NormasUiState())
        val uiState: StateFlow<NormasUiState> = estado.asStateFlow()

        private val terminados = Channel<Unit>(Channel.BUFFERED)

        /** Avisa una vez de que las normas están aceptadas y la identidad creada. */
        val listo: Flow<Unit> = terminados.receiveAsFlow()

        fun onAceptarNormas() = estado.update { it.copy(paso = PasoNormas.IDENTIDAD, fallo = false) }

        /** Vuelve de la identidad a las normas; false si ya estaba en las normas (que salga la pantalla). */
        fun onAtras(): Boolean {
            if (estado.value.paso == PasoNormas.NORMAS) return false
            estado.update { it.copy(paso = PasoNormas.NORMAS, fallo = false) }
            return true
        }

        fun onSeudonimo(texto: String) = estado.update { it.copy(seudonimo = texto.take(Identidad.MAX_SEUDONIMO)) }

        fun onColor(color: Int) {
            if (PaletaMiembros.contiene(color)) estado.update { it.copy(color = color) }
        }

        fun onEmpezar() {
            val actual = estado.value
            if (!actual.puedeEmpezar) return
            estado.update { it.copy(guardando = true, fallo = false) }
            viewModelScope.launch {
                val resultado = intentarComunidad { repositorio.aceptarNormas(actual.seudonimoFinal, actual.color) }
                if (resultado.isSuccess) {
                    estado.update { it.copy(guardando = false) }
                    terminados.send(Unit)
                } else {
                    estado.update { it.copy(guardando = false, fallo = true) }
                }
            }
        }
    }
