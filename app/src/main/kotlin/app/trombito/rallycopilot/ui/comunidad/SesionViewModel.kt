package app.trombito.rallycopilot.ui.comunidad

import android.database.sqlite.SQLiteException
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.domain.comunidad.Convocatoria
import app.trombito.rallycopilot.domain.comunidad.EstadoSesion
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.domain.comunidad.SesionVivo
import app.trombito.rallycopilot.ui.comun.PARADA_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

/** Una convocatoria pendiente con el nombre del grupo que la ha lanzado. */
@Immutable
data class ConvocatoriaUi(
    val convocatoria: Convocatoria,
    val grupoNombre: String,
)

/**
 * Lo que toda la app necesita saber de la salida en vivo, sin las posiciones (que cambian cada pocos segundos y no
 * deben recomponer la raíz): con qué grupo se comparte posición ([grupoNombre], null sin salida), la convocatoria que
 * se ofrece y si se está uniendo o ha fallado algo.
 */
@Immutable
data class SesionGlobalUi(
    val grupoNombre: String? = null,
    val convocatoria: ConvocatoriaUi? = null,
    val uniendo: Boolean = false,
    val fallo: Boolean = false,
)

private data class LocalSesion(
    val descartadas: Set<String> = emptySet(),
    val uniendo: Boolean = false,
    val fallo: Boolean = false,
)

/**
 * La salida en vivo de un grupo («Salir juntos»), para el mapa y para la raíz de la app: el estado de la sesión, la
 * convocatoria entrante (solo si aún no estoy en una salida) y las acciones de unirse, terminar y reordenar la fila.
 * Nada de red ni de Room aquí: todo pasa por [SesionVivo] y [RepositorioComunidad].
 */
@HiltViewModel
class SesionViewModel
    @Inject
    constructor(
        private val sesion: SesionVivo,
        repositorio: RepositorioComunidad,
    ) : ViewModel() {
        private val local = MutableStateFlow(LocalSesion())

        /** La sesión activa con todos sus coches; null si no hay salida en marcha. */
        val activa: StateFlow<EstadoSesion.Activa?> =
            sesion.estado
                .map { it as? EstadoSesion.Activa }
                .stateIn(
                    viewModelScope,
                    SharingStarted.WhileSubscribed(PARADA_MS),
                    sesion.estado.value as? EstadoSesion.Activa,
                )

        val global: StateFlow<SesionGlobalUi> =
            combine(
                sesion.estado,
                sesion.convocatorias,
                repositorio.grupos.catch { fallo ->
                    if (fallo is SQLiteException || fallo is IOException || fallo is IllegalStateException) {
                        emit(emptyList())
                    } else {
                        throw fallo
                    }
                },
                local,
            ) { estado, convocatorias, grupos, actual ->
                val viva = estado as? EstadoSesion.Activa
                val ofrecida =
                    if (viva != null) {
                        null
                    } else {
                        convocatorias
                            .filter { it.sesionId !in actual.descartadas }
                            .firstNotNullOfOrNull { c ->
                                grupos.firstOrNull { it.id == c.grupoId }?.let { ConvocatoriaUi(c, it.nombre) }
                            }
                    }
                SesionGlobalUi(
                    grupoNombre = viva?.grupo?.nombre,
                    convocatoria = ofrecida,
                    uniendo = actual.uniendo,
                    fallo = actual.fallo,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), SesionGlobalUi())

        /** Me uno a la salida ofrecida con un toque. */
        fun onUnirse() {
            val ofrecida = global.value.convocatoria?.convocatoria ?: return
            if (local.value.uniendo) return
            local.update { it.copy(uniendo = true, fallo = false) }
            viewModelScope.launch {
                intentarComunidad { sesion.unirse(ofrecida) }
                    .onSuccess {
                        local.update { it.copy(uniendo = false, descartadas = it.descartadas + ofrecida.sesionId) }
                    }.onFailure { local.update { it.copy(uniendo = false, fallo = true) } }
            }
        }

        /** «Ahora no»: esta convocatoria no se vuelve a ofrecer. */
        fun onAhoraNo() {
            val ofrecida = global.value.convocatoria?.convocatoria ?: return
            local.update { it.copy(descartadas = it.descartadas + ofrecida.sesionId, fallo = false) }
        }

        fun onTerminar() {
            viewModelScope.launch {
                intentarComunidad { sesion.terminar() }
                    .onSuccess { local.update { it.copy(fallo = false) } }
                    .onFailure { local.update { it.copy(fallo = true) } }
            }
        }

        /** Nuevo orden de la fila (autores de delante hacia atrás). La pantalla solo lo permite con el coche parado. */
        fun onReordenar(autoresEnOrden: List<String>) {
            viewModelScope.launch {
                intentarComunidad { sesion.reordenar(autoresEnOrden) }
                    .onSuccess { local.update { it.copy(fallo = false) } }
                    .onFailure { local.update { it.copy(fallo = true) } }
            }
        }

        /** El aviso de fallo ya se vio. */
        fun onFalloVisto() = local.update { it.copy(fallo = false) }
    }
