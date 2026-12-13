package app.trombito.rallycopilot.ui.repeticion

import app.trombito.rallycopilot.domain.repeticion.AlmacenVideosRepeticion
import app.trombito.rallycopilot.domain.repeticion.CalidadSatelite
import app.trombito.rallycopilot.domain.repeticion.GaleriaVideos
import app.trombito.rallycopilot.domain.repeticion.GeneradorRepeticion
import app.trombito.rallycopilot.domain.repeticion.PistaMusica
import app.trombito.rallycopilot.domain.repeticion.Preparacion
import app.trombito.rallycopilot.domain.repeticion.PreviaMusica
import app.trombito.rallycopilot.domain.repeticion.ProgresoRepeticion
import app.trombito.rallycopilot.domain.repeticion.RedDisponible
import app.trombito.rallycopilot.domain.repeticion.RepositorioZonasPrivadas
import app.trombito.rallycopilot.domain.repeticion.VideoRepeticion
import app.trombito.rallycopilot.domain.repeticion.ZonaPrivadaGuardada
import app.trombito.rallycopilot.motor.repeticion.FormatoRender
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformWhile

/** Una llamada a `generar` del [FalsoGeneradorRepeticion]. */
data class LlamadaGenerar(
    val idRecorrido: Long,
    val opciones: OpcionesRepeticion,
    val permitirDatosMoviles: Boolean,
)

/**
 * [GeneradorRepeticion] de pruebas: devuelve la [preparacion] que se le diga, apunta cada llamada y deja al test
 * decidir el progreso con [emitir] (el flujo acaba tras un [ProgresoRepeticion.Terminado] o un
 * [ProgresoRepeticion.Fallo]).
 */
class FalsoGeneradorRepeticion(
    var preparacion: Preparacion = Preparacion(0, RedDisponible.WIFI, CalidadSatelite.DETALLE_Z18, duracionVideoS = 49),
) : GeneradorRepeticion {
    val preparaciones = mutableListOf<OpcionesRepeticion>()
    val generaciones = mutableListOf<LlamadaGenerar>()
    var cancelaciones = 0
        private set

    /** Si no es null, `preparar` lo lanza. */
    var errorAlPreparar: Exception? = null

    /** Si no es null, `generar` lo lanza al empezar a recoger. */
    var errorAlGenerar: Exception? = null

    private val progreso = MutableSharedFlow<ProgresoRepeticion>(extraBufferCapacity = 64)

    suspend fun emitir(paso: ProgresoRepeticion) = progreso.emit(paso)

    override suspend fun preparar(
        idRecorrido: Long,
        opciones: OpcionesRepeticion,
    ): Preparacion {
        preparaciones += opciones
        errorAlPreparar?.let { throw it }
        return preparacion
    }

    override fun generar(
        idRecorrido: Long,
        opciones: OpcionesRepeticion,
        permitirDatosMoviles: Boolean,
    ): Flow<ProgresoRepeticion> {
        generaciones += LlamadaGenerar(idRecorrido, opciones, permitirDatosMoviles)
        errorAlGenerar?.let { error -> return flow { throw error } }
        return progreso.asSharedFlow().transformWhile { paso ->
            emit(paso)
            paso !is ProgresoRepeticion.Terminado && paso !is ProgresoRepeticion.Fallo
        }
    }

    override fun cancelar() {
        cancelaciones++
    }
}

/** [PreviaMusica] de pruebas: guarda qué suena y cuántas veces se paró. */
class FalsaPreviaMusica : PreviaMusica {
    private val estado = MutableStateFlow<PistaMusica?>(null)
    override val sonando: StateFlow<PistaMusica?> = estado.asStateFlow()
    var paradas = 0
        private set

    override fun alternar(pista: PistaMusica) {
        estado.value = if (estado.value == pista) null else pista
    }

    override fun parar() {
        paradas++
        estado.value = null
    }
}

/** [AlmacenVideosRepeticion] en memoria. */
class FalsoAlmacenVideos(
    videos: List<VideoRepeticion> = emptyList(),
) : AlmacenVideosRepeticion {
    val guardados = MutableStateFlow(videos)
    val borrados = mutableListOf<VideoRepeticion>()
    var puedeBorrar = true

    /** Cuántas veces se pidió limpiar temporales (y de qué recorridos). */
    val limpiezas = mutableListOf<Long>()

    override fun directorioDe(idRecorrido: Long): String = "/falso/repeticion/$idRecorrido"

    override suspend fun listar(idRecorrido: Long): List<VideoRepeticion> = guardados.value

    override suspend fun borrar(video: VideoRepeticion): Boolean {
        if (!puedeBorrar) return false
        borrados += video
        guardados.value = guardados.value - video
        return true
    }

    override suspend fun limpiarTemporales(idRecorrido: Long): Int {
        limpiezas += idRecorrido
        return 0
    }
}

/** [GaleriaVideos] de pruebas: apunta lo guardado y responde con [resultado]. */
class FalsaGaleria(
    var resultado: Boolean = true,
    override val disponible: Boolean = true,
) : GaleriaVideos {
    val guardados = mutableListOf<VideoRepeticion>()

    override suspend fun guardar(video: VideoRepeticion): Boolean {
        guardados += video
        return resultado
    }
}

/** [RepositorioZonasPrivadas] en memoria. */
class FalsoRepositorioZonas(
    zonas: List<ZonaPrivadaGuardada> = emptyList(),
) : RepositorioZonasPrivadas {
    private val estado = MutableStateFlow(zonas)
    override val zonas: Flow<List<ZonaPrivadaGuardada>> = estado

    override suspend fun guardar(zona: ZonaPrivadaGuardada) {
        estado.value = estado.value.filterNot { it.id == zona.id } + zona
    }

    override suspend fun borrar(id: String) {
        estado.value = estado.value.filterNot { it.id == id }
    }
}

/** Un vídeo de ejemplo del recorrido 7. */
fun videoDe(
    formato: FormatoRender = FormatoRender.VERTICAL_9_16,
    creadoMs: Long = 1_700_000_000_000L,
    bytes: Long = 24_000_000L,
): VideoRepeticion {
    val nombre = "repeticion_${if (formato == FormatoRender.VERTICAL_9_16) "vertical" else "horizontal"}_$creadoMs.mp4"
    return VideoRepeticion("/falso/repeticion/7/$nombre", formato, creadoMs, bytes)
}
