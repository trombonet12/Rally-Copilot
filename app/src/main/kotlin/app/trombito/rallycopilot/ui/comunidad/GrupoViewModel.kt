package app.trombito.rallycopilot.ui.comunidad

import android.database.sqlite.SQLiteException
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.domain.comunidad.EstadoSesion
import app.trombito.rallycopilot.domain.comunidad.EstadoSincroWifi
import app.trombito.rallycopilot.domain.comunidad.Grupo
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.domain.comunidad.ResumenGrupo
import app.trombito.rallycopilot.domain.comunidad.SesionVivo
import app.trombito.rallycopilot.domain.comunidad.SincroWifi
import app.trombito.rallycopilot.domain.navegacion.ControlNavegacion
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.motor.ruta.Polyline6
import app.trombito.rallycopilot.ui.RutaGrupo
import app.trombito.rallycopilot.ui.comun.PARADA_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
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
import kotlinx.coroutines.withContext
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

    /** No se pudo empezar o terminar la salida en vivo («Salir juntos»). */
    data object FalloSalirJuntos : AvisoGrupo

    /** No se pudo bloquear o desbloquear a un miembro. */
    data object FalloBloquear : AvisoGrupo

    /** No se pudo crear el grupo nuevo de «Regenerar invitación». */
    data object FalloRegenerar : AvisoGrupo
}

/** El grupo nuevo de «Regenerar invitación» y los seudónimos de a quién se le dará su invitación. */
@Immutable
data class GrupoRegenerado(
    val grupo: Grupo,
    val invitar: List<String>,
)

/** Cosas de una sola vez de la pantalla del grupo: el archivo ya preparado para compartir y la salida del grupo. */
sealed interface EventoGrupo {
    /** El paquete `.rcgrupo` de [contenido], para escribir como [nombreArchivo] y compartir. */
    data class ArchivoListo(
        val nombreArchivo: String,
        val contenido: String,
    ) : EventoGrupo

    /** Ya se salió del grupo: la pantalla se cierra. */
    data object Salido : EventoGrupo

    /** La salida en vivo ya está en marcha: se abre el mapa para ver al grupo. */
    data object SesionIniciada : EventoGrupo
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
    /** Hay una ruta guiada en curso: «Salir juntos» ofrece compartirla (y quien convoca es el líder). */
    val rutaGuiada: Boolean = false,
    /** Hay una salida en vivo en marcha: «Salir juntos» pasa a «Terminar». */
    val sesionActiva: Boolean = false,
    /** Autores que he bloqueado en este móvil (su tiempo y actividad ya vienen ocultos en [resumen]). */
    val bloqueados: Set<String> = emptySet(),
    /** Acaba de regenerarse la invitación: el grupo nuevo, para darle su QR a quien se elija. */
    val regenerado: GrupoRegenerado? = null,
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

private data class ExtrasGrupo(
    val rutaGuiada: Boolean = false,
    val sesionActiva: Boolean = false,
    val bloqueados: Set<String> = emptySet(),
    val regenerado: GrupoRegenerado? = null,
)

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
@Suppress("TooManyFunctions") // una función por acción de la pantalla del grupo
class GrupoViewModel
    @Inject
    constructor(
        guardado: SavedStateHandle,
        private val repositorio: RepositorioComunidad,
        private val sincro: SincroWifi,
        private val sesion: SesionVivo,
        private val navegacion: ControlNavegacion,
        @DispatcherIo private val io: CoroutineDispatcher,
    ) : ViewModel() {
        private val grupoId = guardado.toRoute<RutaGrupo>().grupoId
        private val local = MutableStateFlow(LocalGrupo())

        private val regenerado = MutableStateFlow<GrupoRegenerado?>(null)

        private val extras =
            combine(navegacion.estado, sesion.estado, repositorio.bloqueados, regenerado) { nav, ses, bloq, nuevo ->
                ExtrasGrupo(nav is EstadoNavegacion.Guiando, ses is EstadoSesion.Activa, bloq, nuevo)
            }

        val uiState: StateFlow<GrupoUiState> =
            combine(
                repositorio.resumen(grupoId),
                repositorio.estado.map { it.yo?.autor },
                local,
                sincro.estado,
                extras,
            ) { resumen, yo, actual, wifi, extra ->
                GrupoUiState(
                    cargando = false,
                    resumen = resumen,
                    yoAutor = yo,
                    ocupado = actual.ocupado,
                    aviso = actual.aviso,
                    wifi = wifi,
                    rutaGuiada = extra.rutaGuiada,
                    sesionActiva = extra.sesionActiva,
                    bloqueados = extra.bloqueados,
                    regenerado = extra.regenerado,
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

        /**
         * «Salir juntos»: convoca al grupo. Con [conRuta] y una ruta guiada en curso la comparte y quien convoca es el
         * líder; sin ruta guiada, [conRuta] no tiene efecto. Al empezar abre el mapa.
         */
        fun onSalirJuntos(conRuta: Boolean) {
            if (local.value.ocupado || uiState.value.sesionActiva) return
            local.update { LocalGrupo(ocupado = true) }
            viewModelScope.launch {
                val guiado = navegacion.estado.value as? EstadoNavegacion.Guiando
                val polilinea = guiado?.takeIf { conRuta }?.let { Polyline6.codificar(it.ruta.puntos) }
                intentarComunidad { sesion.convocar(grupoId, polilinea) }
                    .onSuccess {
                        local.update { LocalGrupo() }
                        sucesos.send(EventoGrupo.SesionIniciada)
                    }.onFailure {
                        local.update { LocalGrupo(aviso = AvisoGrupo.FalloSalirJuntos) }
                    }
            }
        }

        /** Termina la salida en vivo en marcha y deja de compartir la posición. */
        fun onTerminarSesion() {
            viewModelScope.launch {
                intentarComunidad { sesion.terminar() }
                    .onFailure { local.update { LocalGrupo(aviso = AvisoGrupo.FalloSalirJuntos) } }
            }
        }

        /** Bloquea a [autor] en este móvil: oculta sus tiempos, su coche en sesión y su radio. Nadie más se entera. */
        fun onBloquear(autor: String) {
            viewModelScope.launch {
                intentarComunidad { repositorio.bloquear(autor) }
                    .onFailure { local.update { it.copy(aviso = AvisoGrupo.FalloBloquear) } }
            }
        }

        fun onDesbloquear(autor: String) {
            viewModelScope.launch {
                intentarComunidad { repositorio.desbloquear(autor) }
                    .onFailure { local.update { it.copy(aviso = AvisoGrupo.FalloBloquear) } }
            }
        }

        /**
         * «Regenerar invitación»: crea un grupo nuevo con el mismo nombre; [invitar] son los autores a los que se les
         * dará su invitación (el estado lleva sus seudónimos para recordarlo). El grupo viejo no cambia.
         */
        fun onRegenerar(invitar: Set<String>) {
            val resumen = uiState.value.resumen ?: return
            if (local.value.ocupado) return
            local.update { LocalGrupo(ocupado = true) }
            viewModelScope.launch {
                intentarComunidad { repositorio.regenerarInvitacion(grupoId) }
                    .onSuccess { nuevo ->
                        local.update { LocalGrupo() }
                        val nombres =
                            resumen.grupo.miembros
                                .filter { it.autor in invitar }
                                .map { it.seudonimo }
                        regenerado.value = GrupoRegenerado(nuevo, nombres)
                    }.onFailure {
                        local.update { LocalGrupo(aviso = AvisoGrupo.FalloRegenerar) }
                    }
            }
        }

        /** Cierra el aviso de la invitación regenerada. */
        fun onCerrarRegenerado() {
            regenerado.value = null
        }

        fun onAvisoVisto() = local.update { it.copy(aviso = null) }

        /**
         * Ejecuta [bloque] (leer o escribir un archivo del grupo) fuera del hilo principal, en el dispatcher de E/S.
         */
        suspend fun <T> enSegundoPlano(bloque: () -> T): T = withContext(io) { bloque() }

        /** Enciende o apaga la sincronización por Wi-Fi local (apagada por defecto: nada sale sin pedirlo). */
        fun onAlternarWifi() {
            if (sincro.estado.value == EstadoSincroWifi.Inactivo) sincro.activar() else sincro.desactivar()
        }

        /** Solo en primer plano: al salir de la pantalla o de la app se apaga. */
        fun onPararWifi() = sincro.desactivar()

        override fun onCleared() {
            sincro.desactivar()
        }
    }
