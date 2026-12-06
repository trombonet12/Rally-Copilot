package app.trombito.rallycopilot.ui.comunidad

import android.database.sqlite.SQLiteException
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.domain.comunidad.Convocatoria
import app.trombito.rallycopilot.domain.comunidad.EstadoSesion
import app.trombito.rallycopilot.domain.comunidad.Grupo
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.domain.comunidad.SesionVivo
import app.trombito.rallycopilot.domain.navegacion.ControlNavegacion
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.motor.ruta.Polyline6
import app.trombito.rallycopilot.ui.comun.PARADA_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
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

/** Un grupo al que se puede convocar desde el mapa. */
@Immutable
data class GrupoElegible(
    val id: String,
    val nombre: String,
)

/**
 * El botón «Salir juntos» del mapa: los [grupos] a los que se puede convocar (el botón solo existe si hay alguno y no
 * hay ya una salida), el [ultimo] con el que se empieza de un toque y si la ruta guiada en curso se compartiría
 * ([conRutaGuiada]). [ocupado] mientras se convoca.
 */
@Immutable
data class SalirJuntosUi(
    val grupos: List<GrupoElegible> = emptyList(),
    val ultimoId: String? = null,
    val conRutaGuiada: Boolean = false,
    val ocupado: Boolean = false,
    /** No se pudo empezar la salida (se cuenta unos segundos junto al botón). */
    val fallo: Boolean = false,
) {
    val visible: Boolean get() = grupos.isNotEmpty()

    /** El último grupo con el que se salió y, si no se ha salido aún, el primero de la lista. */
    val ultimo: GrupoElegible? get() = grupos.firstOrNull { it.id == ultimoId } ?: grupos.firstOrNull()
}

private data class LocalSesion(
    val descartadas: Set<String> = emptySet(),
    val uniendo: Boolean = false,
    val fallo: Boolean = false,
    val ultimoGrupoId: String? = null,
    val convocando: Boolean = false,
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
        private val navegacion: ControlNavegacion,
        private val ultimoGrupo: AlmacenUltimoGrupo,
    ) : ViewModel() {
        private val local = MutableStateFlow(LocalSesion(ultimoGrupoId = ultimoGrupo.leer()))

        private val gruposVisibles: Flow<List<Grupo>> =
            repositorio.grupos.catch { fallo ->
                if (fallo is SQLiteException || fallo is IOException || fallo is IllegalStateException) {
                    emit(emptyList())
                } else {
                    throw fallo
                }
            }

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
                gruposVisibles,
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

        /**
         * El botón «Salir juntos» del mapa. Sin grupos o con una salida ya en marcha no hay nada que ofrecer (lista
         * vacía). El «último grupo» se recuerda entre arranques ([AlmacenUltimoGrupo]); sin salidas previas (o si ese
         * grupo ya no existe) se ofrece el primero de la lista.
         */
        val salirJuntos: StateFlow<SalirJuntosUi> =
            combine(sesion.estado, gruposVisibles, navegacion.estado, local) { estado, grupos, nav, actual ->
                val elegibles = if (estado is EstadoSesion.Activa) emptyList() else grupos
                SalirJuntosUi(
                    grupos = elegibles.map { GrupoElegible(it.id, it.nombre) },
                    ultimoId = actual.ultimoGrupoId,
                    conRutaGuiada = nav is EstadoNavegacion.Guiando,
                    ocupado = actual.convocando,
                    fallo = actual.fallo,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), SalirJuntosUi())

        /**
         * «Salir juntos» con [grupoId] desde el mapa, también en marcha: si hay una ruta guiada en curso la comparte (y
         * quien convoca es el líder); si no, la salida es libre.
         */
        fun onSalirJuntos(grupoId: String) {
            if (local.value.convocando || sesion.estado.value is EstadoSesion.Activa) return
            local.update { it.copy(convocando = true, fallo = false) }
            viewModelScope.launch {
                val guiado = navegacion.estado.value as? EstadoNavegacion.Guiando
                val polilinea = guiado?.let { Polyline6.codificar(it.ruta.puntos) }
                intentarComunidad { sesion.convocar(grupoId, polilinea) }
                    .onSuccess {
                        ultimoGrupo.guardar(grupoId)
                        local.update { it.copy(convocando = false, ultimoGrupoId = grupoId) }
                    }
                    .onFailure { local.update { it.copy(convocando = false, fallo = true) } }
            }
        }

        /**
         * «Ceder liderazgo» al coche de [autor] (el siguiente de la fila). La pantalla solo lo ofrece al líder y con el
         * coche parado; sin efecto si no se es el líder.
         */
        fun onCeder(autor: String) {
            viewModelScope.launch {
                intentarComunidad { sesion.ceder(autor) }
                    .onSuccess { local.update { it.copy(fallo = false) } }
                    .onFailure { local.update { it.copy(fallo = true) } }
            }
        }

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
