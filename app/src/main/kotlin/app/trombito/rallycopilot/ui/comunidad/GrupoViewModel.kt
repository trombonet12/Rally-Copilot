package app.trombito.rallycopilot.ui.comunidad

import android.database.sqlite.SQLiteException
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.trombito.rallycopilot.data.comunidad.wifi.EstadoSincroWifi
import app.trombito.rallycopilot.data.comunidad.wifi.SincroWifi
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.domain.comunidad.ResumenGrupo
import app.trombito.rallycopilot.ui.RutaGrupo
import app.trombito.rallycopilot.ui.comun.PARADA_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.text.Normalizer
import javax.inject.Inject

/** Lo que la pantalla del grupo cuenta una vez al usuario (importar, leer o preparar un archivo, salir). */
sealed interface AvisoGrupo {
    data class Importado(
        val nuevos: Int,
        val rechazados: Int,
    ) : AvisoGrupo

    data object FalloImportar : AvisoGrupo

    data object FalloLeer : AvisoGrupo

    data object FalloExportar : AvisoGrupo

    data object FalloSalir : AvisoGrupo
}

/** Cosas de una sola vez de la pantalla del grupo: el archivo ya preparado para compartir y la salida del grupo. */
sealed interface EventoGrupo {
    /** El paquete `.rcgrupo` de [contenido], para escribir como [nombreArchivo] y compartir. */
    data class ArchivoListo(
        val nombreArchivo: String,
        val contenido: String,
    ) : EventoGrupo

    /** Ya se salió del grupo: la pantalla se cierra. */
    data object Salido : EventoGrupo
}

/** Estado de la pantalla de un grupo. Con [cargando] y [resumen] nulo, el grupo ya no existe ([noExiste]). */
@Immutable
data class GrupoUiState(
    val cargando: Boolean = true,
    val error: Boolean = false,
    val resumen: ResumenGrupo? = null,
    val yoAutor: String? = null,
    val ocupado: Boolean = false,
    val aviso: AvisoGrupo? = null,
    val wifi: EstadoSincroWifi = EstadoSincroWifi.Inactivo,
) {
    /** La sincronización por Wi-Fi local está encendida (buscando, sincronizada o con error). */
    val wifiActivo: Boolean get() = wifi != EstadoSincroWifi.Inactivo

    /** Cargado y sin grupo (se salió de él, o la invitación era de otro móvil). */
    val noExiste: Boolean get() = !cargando && !error && resumen == null
}

/** Nombre del archivo `.rcgrupo` de un grupo: solo letras y cifras en minúscula unidas por guiones. */
fun nombreArchivoGrupo(nombre: String): String {
    val base =
        Normalizer
            .normalize(nombre, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(MAX_NOMBRE_ARCHIVO)
            .trim('-')
    return "${base.ifEmpty { "grupo" }}.rcgrupo"
}

private const val MAX_NOMBRE_ARCHIVO = 40

private data class LocalGrupo(
    val ocupado: Boolean = false,
    val aviso: AvisoGrupo? = null,
)

/**
 * Un grupo: sus miembros, líderes por tramo y últimos récords salen de [RepositorioComunidad.resumen]. Desde aquí se
 * prepara el archivo `.rcgrupo` para compartir, se importa uno recibido y se sale del grupo. Invitar (QR y enlace) no
 * necesita pasar por aquí: la invitación ya viene en el resumen.
 */
@HiltViewModel
class GrupoViewModel
    @Inject
    constructor(
        guardado: SavedStateHandle,
        private val repositorio: RepositorioComunidad,
        private val sincro: SincroWifi,
    ) : ViewModel() {
        private val grupoId = guardado.toRoute<RutaGrupo>().grupoId
        private val local = MutableStateFlow(LocalGrupo())

        val uiState: StateFlow<GrupoUiState> =
            combine(
                repositorio.resumen(grupoId),
                repositorio.estado.map { it.yo?.autor },
                local,
                sincro.estado,
            ) { resumen, yo, actual, wifi ->
                GrupoUiState(
                    cargando = false,
                    resumen = resumen,
                    yoAutor = yo,
                    ocupado = actual.ocupado,
                    aviso = actual.aviso,
                    wifi = wifi,
                )
            }.catch { fallo ->
                if (fallo is SQLiteException || fallo is IOException || fallo is IllegalStateException) {
                    emit(GrupoUiState(cargando = false, error = true))
                } else {
                    throw fallo
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), GrupoUiState())

        private val sucesos = Channel<EventoGrupo>(Channel.BUFFERED)

        /** Los sucesos de una sola vez (archivo listo, salida). */
        val eventos: Flow<EventoGrupo> = sucesos.receiveAsFlow()

        /** Prepara el paquete del grupo y avisa a la pantalla para que lo escriba y abra el menú Compartir. */
        fun onCompartirArchivo() {
            val resumen = uiState.value.resumen ?: return
            if (local.value.ocupado) return
            local.update { LocalGrupo(ocupado = true) }
            viewModelScope.launch {
                intentarComunidad { repositorio.exportar(grupoId) }
                    .onSuccess { paquete ->
                        local.update { LocalGrupo() }
                        sucesos.send(EventoGrupo.ArchivoListo(nombreArchivoGrupo(resumen.grupo.nombre), paquete))
                    }.onFailure {
                        local.update { LocalGrupo(aviso = AvisoGrupo.FalloExportar) }
                    }
            }
        }

        /** Importa el [paquete] leído de un archivo del sistema; deja el resultado en el aviso. */
        fun onImportar(paquete: String) {
            if (local.value.ocupado) return
            local.update { LocalGrupo(ocupado = true) }
            viewModelScope.launch {
                intentarComunidad { repositorio.importar(paquete) }
                    .onSuccess { resultado ->
                        val aviso = AvisoGrupo.Importado(resultado.nuevos, resultado.rechazados)
                        local.update { LocalGrupo(aviso = aviso) }
                    }.onFailure {
                        local.update { LocalGrupo(aviso = AvisoGrupo.FalloImportar) }
                    }
            }
        }

        /** El archivo elegido no se pudo leer (o pesa demasiado). */
        fun onFalloLeer() = local.update { LocalGrupo(aviso = AvisoGrupo.FalloLeer) }

        /** No se pudo escribir el archivo o no hay app que lo reciba. */
        fun onFalloExportar() = local.update { LocalGrupo(aviso = AvisoGrupo.FalloExportar) }

        fun onSalir() {
            if (local.value.ocupado) return
            local.update { LocalGrupo(ocupado = true) }
            viewModelScope.launch {
                intentarComunidad { repositorio.salir(grupoId) }
                    .onSuccess {
                        local.update { LocalGrupo() }
                        sucesos.send(EventoGrupo.Salido)
                    }.onFailure {
                        local.update { LocalGrupo(aviso = AvisoGrupo.FalloSalir) }
                    }
            }
        }

        fun onAvisoVisto() = local.update { it.copy(aviso = null) }

        /** Enciende o apaga la sincronización por Wi-Fi local (apagada por defecto: nada sale sin pedirlo). */
        fun onAlternarWifi() {
            if (sincro.estado.value == EstadoSincroWifi.Inactivo) sincro.activar() else sincro.desactivar()
        }

        /** Solo en primer plano: al salir de la pantalla o de la app se apaga. */
        fun onPararWifi() = sincro.desactivar()

        override fun onCleared() {
            sincro.desactivar()
            super.onCleared()
        }
    }
