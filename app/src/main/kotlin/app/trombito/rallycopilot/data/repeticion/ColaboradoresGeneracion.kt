package app.trombito.rallycopilot.data.repeticion

import app.trombito.rallycopilot.data.repeticion.audio.FraseVoz
import app.trombito.rallycopilot.data.repeticion.corredor.PlanCorredor
import app.trombito.rallycopilot.data.repeticion.corredor.ResultadoCorredor
import app.trombito.rallycopilot.data.repeticion.render.MarcadorRender
import app.trombito.rallycopilot.domain.repeticion.CalidadSatelite
import app.trombito.rallycopilot.domain.repeticion.PistaMusica
import app.trombito.rallycopilot.domain.repeticion.RedDisponible
import app.trombito.rallycopilot.motor.geo.FuenteAltura
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.repeticion.DatosViaje
import app.trombito.rallycopilot.motor.repeticion.GuionRepeticion
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import app.trombito.rallycopilot.motor.repeticion.PuntoViaje
import java.io.Closeable
import java.io.File

/**
 * Un viaje listo para el guion: [viaje] (puntos, tramos con deltas, picos G y notas), la hora de salida
 * ([inicioEpochMs], para el sol) y las fuerzas G máximas de toda la conducción (null si no hay medida) para la
 * tarjeta final.
 */
class ViajeParaVideo(
    val viaje: DatosViaje,
    val inicioEpochMs: Long,
    /** El icono de posición elegido en la app (con sus colores): hace de marcador del coche; null = el de fábrica. */
    val marcador: MarcadorRender? = null,
    val gCurva: Double? = null,
    val gFrenada: Double? = null,
    val gAceleracion: Double? = null,
)

/** De dónde salen los datos del viaje (Room en producción, un falso en los tests). */
interface CargadorViaje {
    /** Los puntos del viaje, o null si no existe o no tiene los suficientes. Ligero: para calcular lo que falta. */
    suspend fun puntos(idRecorrido: Long): List<PuntoViaje>?

    /** Todo lo del viaje para generar el vídeo; null si no existe o no tiene los puntos suficientes. */
    suspend fun cargar(idRecorrido: Long): ViajeParaVideo?
}

/**
 * El relieve (DEM) abierto para generar el guion: se cierra al terminar. [archivo] es el PMTiles que lo sirve (el
 * render lo abre también); null = el de Mallorca de siempre.
 */
interface RelieveAbierto : Closeable {
    val altura: FuenteAltura
    val archivo: File? get() = null
}

/** El relieve que cubre una ruta: instalado, o un corredor descargado de la release de datos por rangos HTTP. */
interface RelieveViaje {
    /** Abre el relieve que cubre [ruta]; null si no hay ni instalado ni corredor descargado. */
    fun abrir(ruta: List<PuntoGeo>): RelieveAbierto?

    /** Bytes por descargar para tener el relieve de [ruta] (0 si ya está o no se puede saber). */
    suspend fun bytesFaltantes(ruta: List<PuntoGeo>): Long = 0L

    /** Baja el corredor de relieve de [ruta] si hace falta (reglas de red del satélite); null si no hacía falta. */
    suspend fun descargar(
        ruta: List<PuntoGeo>,
        permitirDatosMoviles: Boolean,
        alProgreso: suspend (hechas: Int, totales: Int) -> Unit,
    ): ResultadoCorredor? = null
}

/** El satélite que falta para el vídeo y su descarga. */
interface CorredorSatelite {
    /** Qué teselas faltan para renderizar [ruta], con z19 alrededor de los [destacados] (puntos de la ruta). */
    fun planificar(
        ruta: List<PuntoGeo>,
        destacados: List<PuntoGeo> = emptyList(),
    ): PlanCorredor

    /** Con qué calidad saldría el vídeo si no se descargase [plan]. */
    fun calidadSinDescargar(plan: PlanCorredor): CalidadSatelite

    /** Qué red hay ahora. */
    fun red(): RedDisponible

    /** Baja [plan] (no hace nada sin red; con datos móviles solo si [permitirDatosMoviles]). No lanza por la red. */
    suspend fun descargar(
        plan: PlanCorredor,
        permitirDatosMoviles: Boolean,
        alProgreso: suspend (hechas: Int, totales: Int) -> Unit,
    ): ResultadoCorredor
}

/** Lo que el render necesita además del guion. */
class DatosRender(
    val opciones: OpcionesRepeticion,
    val viaje: ViajeParaVideo,
    /** El PMTiles de relieve con el que se hizo el guion; null = el de Mallorca instalado. */
    val relieve: File? = null,
)

/** Pinta el [guion] con sus rótulos en un MP4 sin audio. Bloqueante: se llama desde un hilo de trabajo. */
interface RenderVideo {
    /**
     * Escribe [salida]; [escala] 1 es la resolución del formato, menos reduce el vídeo (reintento del codificador).
     * [alProgreso] recibe 0–100. Si [cancelado] da true lanza `CancellationException` y borra [salida].
     */
    @Suppress("LongParameterList")
    fun renderizar(
        guion: GuionRepeticion,
        datos: DatosRender,
        salida: File,
        escala: Float,
        alProgreso: (Int) -> Unit,
        cancelado: () -> Boolean,
    )
}

/** Pone la música y la voz del copiloto sobre un MP4 sin audio. Bloqueante. */
fun interface MezcladorMusica {
    /**
     * Escribe en [salida] el vídeo [videoSinAudio] con la [pista] (null: sin música) recortada o en bucle a
     * [duracionS] con fundido final, y las [voces] del copiloto encima, con la música rebajada bajo ellas.
     * [cancelado] se consulta de vez en cuando.
     */
    @Suppress("LongParameterList")
    suspend fun mezclar(
        videoSinAudio: File,
        pista: PistaMusica?,
        voces: List<FraseVoz>,
        duracionS: Double,
        salida: File,
        cancelado: () -> Boolean,
    )
}
