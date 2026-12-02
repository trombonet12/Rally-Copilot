package app.trombito.rallycopilot.ui.comunidad

import androidx.lifecycle.ViewModel
import app.trombito.rallycopilot.domain.comunidad.EstadoRadio
import app.trombito.rallycopilot.domain.comunidad.RadioGrupo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * La radio del grupo para el mapa (H47): el botón de hablar mientras se mantiene pulsado y el aviso de quién habla.
 * Solo reenvía a [RadioGrupo]; la grabación, el envío y la prioridad del copiloto son de la capa de datos.
 */
@HiltViewModel
class RadioViewModel
    @Inject
    constructor(
        private val radio: RadioGrupo,
    ) : ViewModel() {
        val estado: StateFlow<EstadoRadio> = radio.estado

        init {
            // Idempotente: ya lo arranca la aplicación, esto cubre el arranque tardío (pruebas, procesos recreados).
            radio.arrancar()
        }

        /** Botón pulsado: empieza a grabar. */
        fun onPulsar() = radio.empezarAGrabar()

        /** Botón soltado (o tocado de nuevo con TalkBack): envía la nota. */
        fun onSoltar() = radio.terminarDeGrabar()
    }
