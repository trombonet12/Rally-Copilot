package app.trombito.rallycopilot.ui.comunidad

import android.database.sqlite.SQLiteException
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.domain.comunidad.Grupo
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.motor.comunidad.Identidad
import app.trombito.rallycopilot.motor.comunidad.PaletaMiembros
import app.trombito.rallycopilot.ui.comun.PARADA_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

/** El diálogo abierto sobre la lista de grupos. */
enum class DialogoGrupos { NINGUNO, CREAR, UNIRSE, IDENTIDAD }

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
    val seudonimoEdicion: String = "",
    val colorEdicion: Int = PaletaMiembros.colores.first(),
    val guardandoIdentidad: Boolean = false,
    val falloIdentidad: Boolean = false,
    /** El líder de cada grupo (por id): quien más tramos lidera. Falta el de los grupos sin tiempos. */
    val lideres: Map<String, LiderGrupo> = emptyMap(),
) {
    /** El seudónimo en edición tal como saldrá en el grupo (saneado y cortado a 20). */
    val seudonimoFinal: String get() = Identidad.sanearSeudonimo(seudonimoEdicion)

    /** Se puede guardar la identidad: hay algún carácter visible y no se está guardando. */
    val puedeGuardarIdentidad: Boolean get() = seudonimoEdicion.isNotBlank() && !guardandoIdentidad
}

/** Lista de grupos y «Crear grupo». Unirse lo resuelve [UnirseViewModel]. Al crear emite el id en [creado]. */
@HiltViewModel
class GruposViewModel
    @Inject
    constructor(
        private val repositorio: RepositorioComunidad,
    ) : ViewModel() {
        private val local = MutableStateFlow(LocalGrupos())

        /** Quién lidera cada grupo; un fallo de lectura se trata como «sin líder» (es un adorno de la lista). */
        @OptIn(ExperimentalCoroutinesApi::class)
        private val lideres: Flow<Map<String, LiderGrupo>> =
            repositorio.grupos
                .flatMapLatest { grupos ->
                    if (grupos.isEmpty()) {
                        flowOf(emptyMap())
                    } else {
                        val porGrupo =
                            grupos.map { g -> repositorio.resumen(g.id).map { r -> g.id to liderDelGrupo(r) } }
                        combine(porGrupo) { pares ->
                            pares.mapNotNull { (id, lider) -> lider?.let { id to it } }.toMap()
                        }
                    }
                }.catch { fallo ->
                    if (fallo is SQLiteException || fallo is IOException || fallo is IllegalStateException) {
                        emit(emptyMap())
                    } else {
                        throw fallo
                    }
                }

        val uiState: StateFlow<GruposUiState> =
            combine(repositorio.estado, repositorio.grupos, local, lideres) { comunidad, grupos, actual, lideres ->
                GruposUiState(
                    cargando = false,
                    normasAceptadas = comunidad.normasAceptadas,
                    yo = comunidad.yo,
                    grupos = grupos,
                    dialogo = actual.dialogo,
                    creando = actual.creando,
                    falloAlCrear = actual.fallo,
                    seudonimoEdicion = actual.seudonimo,
                    colorEdicion = actual.color,
                    guardandoIdentidad = actual.guardando,
                    falloIdentidad = actual.fallo,
                    lideres = lideres,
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

        /** Abre el cambio de seudónimo y color con mi identidad actual como punto de partida. */
        fun onAbrirIdentidad() {
            val yo = uiState.value.yo ?: return
            local.update { LocalGrupos(dialogo = DialogoGrupos.IDENTIDAD, seudonimo = yo.seudonimo, color = yo.color) }
        }

        fun onSeudonimo(texto: String) {
            val recortado = texto.take(Identidad.MAX_SEUDONIMO)
            local.update {
                if (it.dialogo != DialogoGrupos.IDENTIDAD) it else it.copy(seudonimo = recortado, fallo = false)
            }
        }

        fun onColor(color: Int) {
            if (!PaletaMiembros.contiene(color)) return
            local.update { if (it.dialogo != DialogoGrupos.IDENTIDAD) it else it.copy(color = color, fallo = false) }
        }

        /** Guarda el nuevo seudónimo y color (el repositorio reparte el cambio a los grupos) y cierra el diálogo. */
        fun onGuardarIdentidad() {
            val actual = local.value
            if (actual.dialogo != DialogoGrupos.IDENTIDAD || actual.guardando) return
            // sanearSeudonimo devuelve «Piloto» si queda vacío: hay que mirar el texto escrito, como el botón Guardar.
            if (actual.seudonimo.isBlank()) return
            val seudonimo = Identidad.sanearSeudonimo(actual.seudonimo)
            local.update { it.copy(guardando = true, fallo = false) }
            viewModelScope.launch {
                intentarComunidad { repositorio.cambiarIdentidad(seudonimo, actual.color) }
                    .onSuccess { local.update { LocalGrupos() } }
                    .onFailure { local.update { it.copy(guardando = false, fallo = true) } }
            }
        }

        private data class LocalGrupos(
            val dialogo: DialogoGrupos = DialogoGrupos.NINGUNO,
            val creando: Boolean = false,
            val fallo: Boolean = false,
            val seudonimo: String = "",
            val color: Int = PaletaMiembros.colores.first(),
            val guardando: Boolean = false,
        )
    }
