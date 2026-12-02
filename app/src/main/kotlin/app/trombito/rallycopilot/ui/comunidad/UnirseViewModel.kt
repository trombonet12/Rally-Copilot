package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.data.comunidad.ProveedorInvitacionEntrante
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.motor.comunidad.Invitacion
import app.trombito.rallycopilot.motor.comunidad.InvitacionInvalida
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Estado de la confirmación «Unirte a <nombre>». [invitacion] es la leída del QR, del enlace pegado o del enlace
 * abierto desde fuera (null si no hay ninguna pendiente); [mensajeInvalida] explica por qué un texto no sirve (vacío
 * si el motivo no se sabe). [normasAceptadas] decide si se puede confirmar ya o antes hay que pasar por las normas.
 * [aviso] es un texto que la capa de datos deja al recibir de fuera un paquete de grupo (resultado de importarlo o
 * por qué no se pudo).
 */
@Immutable
data class UnirseUiState(
    val invitacion: Invitacion? = null,
    val normasAceptadas: Boolean = false,
    val uniendo: Boolean = false,
    val falloAlUnirse: Boolean = false,
    val mensajeInvalida: String? = null,
    val aviso: String? = null,
) {
    /** Hay una invitación válida esperando y las normas ya están aceptadas: se enseña la confirmación. */
    val confirmando: Boolean get() = invitacion != null && normasAceptadas

    /** Hay una invitación esperando pero faltan las normas: hay que llevar al usuario a ellas. */
    val faltanNormas: Boolean get() = invitacion != null && !normasAceptadas
}

/**
 * Unirse a un grupo desde cualquier sitio: el QR escaneado, el enlace pegado o un enlace abierto desde otra app llegan
 * a [recibir] (o, si los recibió [ProveedorInvitacionEntrante], por su invitación pendiente); la invitación espera a la
 * confirmación del usuario ([confirmar]) y solo entonces se llama a [RepositorioComunidad.unirse]. Se comparte en toda
 * la actividad: la misma instancia sirve a la lista de grupos, al escáner y a los enlaces entrantes. Al entrar emite el
 * id del grupo en [unido].
 */
@HiltViewModel
class UnirseViewModel
    @Inject
    constructor(
        private val repositorio: RepositorioComunidad,
        private val entrante: ProveedorInvitacionEntrante,
    ) : ViewModel() {
        private val local = MutableStateFlow(UnirseUiState())

        val uiState: StateFlow<UnirseUiState> =
            combine(local, repositorio.estado) { actual, comunidad ->
                actual.copy(normasAceptadas = comunidad.normasAceptadas)
            }.stateIn(viewModelScope, SharingStarted.Eagerly, UnirseUiState())

        private val entrados = Channel<String>(Channel.BUFFERED)

        init {
            viewModelScope.launch {
                entrante.invitacion.filterNotNull().collect { invitacion ->
                    local.update {
                        it.copy(invitacion = invitacion, mensajeInvalida = null, falloAlUnirse = false, uniendo = false)
                    }
                    entrante.consumirInvitacion()
                }
            }
            viewModelScope.launch {
                entrante.avisos.filterNotNull().collect { texto ->
                    local.update { it.copy(aviso = texto) }
                    entrante.consumirAviso()
                }
            }
        }

        /** El id del grupo en el que se acaba de entrar, una vez. */
        val unido: Flow<String> = entrados.receiveAsFlow()

        /** Lee lo que llega (texto `rc1.…`, enlace https o `rallycopilot://`). Si no sirve, guarda el porqué. */
        fun recibir(entrada: String) {
            try {
                val invitacion = Invitacion.decodificar(entrada)
                local.update {
                    it.copy(invitacion = invitacion, mensajeInvalida = null, falloAlUnirse = false, uniendo = false)
                }
            } catch (invalida: InvitacionInvalida) {
                local.update { it.copy(invitacion = null, mensajeInvalida = invalida.message.orEmpty()) }
            }
        }

        fun confirmar() {
            val actual = uiState.value
            val invitacion = actual.invitacion
            if (invitacion == null || !actual.normasAceptadas || actual.uniendo) return
            local.update { it.copy(uniendo = true, falloAlUnirse = false) }
            viewModelScope.launch {
                val resultado = intentarComunidad { repositorio.unirse(invitacion) }
                resultado
                    .onSuccess { grupo ->
                        local.update { UnirseUiState() }
                        entrados.send(grupo.id)
                    }.onFailure {
                        local.update { it.copy(uniendo = false, falloAlUnirse = true) }
                    }
            }
        }

        /** Descarta la invitación pendiente (el usuario dijo que no, o se va a las normas sin querer seguir). */
        fun descartar() = local.update { UnirseUiState() }

        /** El usuario ya leyó el aviso de la capa de datos. */
        fun avisoVisto() = local.update { it.copy(aviso = null) }

        /** El usuario ya leyó que el texto no era una invitación. */
        fun invalidaVista() = local.update { it.copy(mensajeInvalida = null) }
    }
