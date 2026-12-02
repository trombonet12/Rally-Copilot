package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.domain.comunidad.Grupo
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.ui.comun.PARADA_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** El diálogo abierto sobre la lista de grupos. */
enum class DialogoGrupos { NINGUNO, CREAR, UNIRSE }

/**
 * Estado de la lista de grupos. Mientras [cargando] no se sabe nada; sin [normasAceptadas] la pantalla invita a leer
 * las normas; con ellas, [yo] es el piloto de este móvil y [grupos] sus grupos (puede no haber ninguno).
 */
@Immutable
data class GruposUiState(
    val cargando: Boolean = true,
    val normasAceptadas: Boolean = false,
    val yo: Miembro? = null,
    val grupos: List<Grupo> = emptyList(),
    val dialogo: DialogoGrupos = DialogoGrupos.NINGUNO,
    val creando: Boolean = false,
    val falloAlCrear: Boolean = false,
)

/** Lista de grupos y «Crear grupo». Unirse lo resuelve [UnirseViewModel]. Al crear emite el id en [creado]. */
@HiltViewModel
class GruposViewModel
    @Inject
    constructor(
        private val repositorio: RepositorioComunidad,
    ) : ViewModel() {
        private val local = MutableStateFlow(LocalGrupos())

        val uiState: StateFlow<GruposUiState> =
            combine(repositorio.estado, repositorio.grupos, local) { comunidad, grupos, actual ->
                GruposUiState(
                    cargando = false,
                    normasAceptadas = comunidad.normasAceptadas,
                    yo = comunidad.yo,
                    grupos = grupos,
                    dialogo = actual.dialogo,
                    creando = actual.creando,
                    falloAlCrear = actual.fallo,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), GruposUiState())

        private val nuevos = Channel<String>(Channel.BUFFERED)

        /** El id del grupo recién creado, una vez, para abrirlo. */
        val creado: Flow<String> = nuevos.receiveAsFlow()

        fun onAbrirCrear() = local.update { LocalGrupos(dialogo = DialogoGrupos.CREAR) }

        fun onAbrirUnirse() = local.update { LocalGrupos(dialogo = DialogoGrupos.UNIRSE) }

        /** Cierra el diálogo abierto (cancelar, o ya hecho lo que pedía) y olvida su fallo. */
        fun onCerrarDialogo() = local.update { LocalGrupos() }

        fun onCrear(nombre: String) {
            val limpio = nombre.trim()
            if (limpio.isEmpty() || local.value.creando) return
            local.update { LocalGrupos(dialogo = DialogoGrupos.CREAR, creando = true) }
            viewModelScope.launch {
                intentarComunidad { repositorio.crearGrupo(limpio) }
                    .onSuccess { grupo ->
                        local.update { LocalGrupos() }
                        nuevos.send(grupo.id)
                    }.onFailure {
                        local.update { LocalGrupos(dialogo = DialogoGrupos.CREAR, fallo = true) }
                    }
            }
        }

        private data class LocalGrupos(
            val dialogo: DialogoGrupos = DialogoGrupos.NINGUNO,
            val creando: Boolean = false,
            val fallo: Boolean = false,
        )
    }
