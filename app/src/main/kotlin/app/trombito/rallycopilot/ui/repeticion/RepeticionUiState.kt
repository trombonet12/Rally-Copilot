package app.trombito.rallycopilot.ui.repeticion

import app.trombito.rallycopilot.domain.repeticion.MotivoFalloRepeticion
import app.trombito.rallycopilot.domain.repeticion.Preparacion
import app.trombito.rallycopilot.domain.repeticion.ProgresoRepeticion
import app.trombito.rallycopilot.domain.repeticion.VideoRepeticion
import app.trombito.rallycopilot.domain.repeticion.ZonaPrivadaGuardada
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion

/** Lo que falta para generar con las opciones de ahora. */
sealed interface EstadoPreparacion {
    data object Calculando : EstadoPreparacion

    data class Lista(
        val preparacion: Preparacion,
    ) : EstadoPreparacion

    data object Error : EstadoPreparacion
}

/** En qué punto está la pantalla: eligiendo opciones, confirmando datos móviles, generando, lista o fallida. */
sealed interface FaseRepeticion {
    data object Ajustando : FaseRepeticion

    /** Faltan [megabytes] de satélite y la red es de datos móviles: se pregunta antes de descargar. */
    data class ConfirmandoDatos(
        val megabytes: Int,
    ) : FaseRepeticion

    data class Generando(
        val progreso: ProgresoRepeticion,
    ) : FaseRepeticion

    /** Terminó bien: [rutas] son los vídeos recién generados (están también en la lista del viaje). */
    data class Terminada(
        val rutas: List<String>,
    ) : FaseRepeticion

    data class Fallida(
        val motivo: MotivoFalloRepeticion,
    ) : FaseRepeticion
}

/** Aviso breve tras guardar o borrar un vídeo (se enseña una vez y se descarta con `onMensajeVisto`). */
enum class MensajeRepeticion {
    GUARDADO,
    GUARDADO_ERROR,
    BORRADO,
}

/**
 * Estado de la pantalla «Repetición». [opciones] ya lleva las zonas privadas que están activas para este vídeo
 * ([zonas] son todas las guardadas y [zonasExcluidas] las que se dejan visibles esta vez). [longitudViajeM] es la
 * última longitud del viaje que dijo el generador (sigue vigente mientras se recalcula lo que falta).
 */
data class RepeticionUiState(
    val opciones: OpcionesRepeticion = OpcionesRepeticion(),
    val zonas: List<ZonaPrivadaGuardada> = emptyList(),
    val zonasExcluidas: Set<String> = emptySet(),
    val preparacion: EstadoPreparacion = EstadoPreparacion.Calculando,
    val fase: FaseRepeticion = FaseRepeticion.Ajustando,
    val videos: List<VideoRepeticion> = emptyList(),
    val mensaje: MensajeRepeticion? = null,
    val galeriaDisponible: Boolean = true,
    val longitudViajeM: Double? = null,
    /** Id de la pista de música cuya previa suena ahora, o null. */
    val pistaSonando: String? = null,
) {
    /** Se puede cambiar lo que se genera (no mientras se descarga o se pinta). */
    val editable: Boolean get() = fase is FaseRepeticion.Ajustando || fase is FaseRepeticion.ConfirmandoDatos

    val generando: Boolean get() = fase is FaseRepeticion.Generando

    /** Cuántos metros de ruta pueden quitarse entre inicio y fin (sin dejarla vacía); null si no se sabe el viaje. */
    val limiteRecorteM: Double? get() = longitudViajeM?.let { (it - RUTA_MINIMA_M).coerceAtLeast(0.0) }

    /** Se puede pulsar «Generar»: ya se sabe lo que falta y el generador puede generar. */
    val puedeGenerar: Boolean
        get() = (preparacion as? EstadoPreparacion.Lista)?.preparacion?.disponible == true
}

/** Metros de ruta que como mínimo se dejan tras el recorte de inicio y fin. */
internal const val RUTA_MINIMA_M = 200.0
