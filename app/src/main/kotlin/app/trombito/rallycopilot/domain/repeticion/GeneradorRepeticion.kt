package app.trombito.rallycopilot.domain.repeticion

import app.trombito.rallycopilot.motor.repeticion.FormatoRender
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import kotlinx.coroutines.flow.Flow

/** Con qué red cuenta el móvil para descargar el satélite que falta (la decide quien implementa el generador). */
enum class RedDisponible {
    WIFI,
    DATOS_MOVILES,
    SIN_RED,
}

/** Calidad del satélite con la que saldría el vídeo si no se descarga nada. */
enum class CalidadSatelite {
    /** z18 en todo el corredor: nítido también en los planos bajos. */
    DETALLE_Z18,

    /** z17 (Mallorca con el paquete instalado): algo ampliado de cerca. */
    MEDIA_Z17,

    /** z16: borroso de cerca, la coreografía aleja los planos bajos. */
    BAJA_Z16,

    /** Sin ortofoto: solo relieve sombreado. */
    SIN_SATELITE,
}

/**
 * Lo que dice [GeneradorRepeticion.preparar] antes de generar. [megabytesFaltantes] es el satélite de detalle que
 * habría que descargar (0 = no falta nada), [red] con qué red cuenta el móvil ahora y [calidadSinRed] cómo saldría sin
 * descargar. [duracionVideoS] es lo que durará cada vídeo (con duración automática sale de los kilómetros del viaje);
 * null si no se sabe. [longitudViajeM] es la longitud entera del viaje en metros, sin descontar el recorte (null si
 * no se sabe): la pantalla acota el recorte de inicio y fin con ella. [disponible] es false si este generador no puede
 * generar nada (la función aún no está en la app): la pantalla lo dice y no deja pulsar «Generar».
 */
data class Preparacion(
    val megabytesFaltantes: Int,
    val red: RedDisponible,
    val calidadSinRed: CalidadSatelite,
    val duracionVideoS: Int? = null,
    val longitudViajeM: Double? = null,
    val disponible: Boolean = true,
) {
    init {
        require(megabytesFaltantes >= 0) { "Los megabytes que faltan no pueden ser negativos" }
        require(longitudViajeM == null || longitudViajeM >= 0.0) { "La longitud del viaje no puede ser negativa" }
    }
}

/** Por qué no se pudo generar el vídeo. */
enum class MotivoFalloRepeticion {
    /** El viaje ya no existe o no tiene puntos suficientes. */
    VIAJE_NO_ENCONTRADO,

    /** No hay espacio para el vídeo (o para las teselas). */
    SIN_ESPACIO,

    /** Falló la descarga de teselas y no hay con qué seguir. */
    DESCARGA,

    /** Falló el codificador de vídeo del móvil, también tras reintentar a menos resolución. */
    CODIFICADOR,

    /** La función aún no está disponible en esta versión de la app. */
    NO_DISPONIBLE,

    DESCONOCIDO,
}

/** Un paso de [GeneradorRepeticion.generar]. */
sealed interface ProgresoRepeticion {
    /** Preparando el guion y las teselas que ya hay (antes de la primera descarga o del primer fotograma). */
    data object Preparando : ProgresoRepeticion

    /** Descargando satélite de detalle: [porcentaje] 0–100 y [megabytesRestantes] por bajar. */
    data class Descargando(
        val porcentaje: Int,
        val megabytesRestantes: Int,
    ) : ProgresoRepeticion

    /**
     * Pintando y codificando el vídeo número [indice] (desde 1) de [total] (2 con «los dos formatos»), de [formato];
     * [porcentaje] 0–100 de ese vídeo.
     */
    data class Renderizando(
        val porcentaje: Int,
        val formato: FormatoRender,
        val indice: Int = 1,
        val total: Int = 1,
    ) : ProgresoRepeticion

    /** Acabó bien: las rutas absolutas de los MP4 generados (ya en la carpeta del [AlmacenVideosRepeticion]). */
    data class Terminado(
        val rutas: List<String>,
    ) : ProgresoRepeticion

    /** No se pudo; el flujo acaba tras emitirlo. Lo que se hubiera escrito a medias ya está borrado. */
    data class Fallo(
        val motivo: MotivoFalloRepeticion,
    ) : ProgresoRepeticion
}

/**
 * Genera la repetición en vídeo de un viaje. Lo recoge el trabajo en segundo plano (servicio en primer plano, ver
 * [SegundoPlanoRepeticion]), que sigue con la pantalla cerrada; la pantalla solo observa su estado y usa [preparar].
 *
 * Contrato para quien lo implementa (el render real, `GeneradorRepeticionGl`):
 * - Los MP4 se escriben en `AlmacenVideosRepeticion.directorioDe(idRecorrido)` con el nombre
 *   `repeticion_<vertical|horizontal>_<epochMs>.mp4` (sin lugar ni fecha legible). Primero a un archivo temporal, que
 *   NO puede acabar en `.mp4` ni llamarse como un vídeo (por ejemplo `.tmp`), y que se renombra al acabar: si el
 *   proceso muere a medias, la pantalla borra al abrirse los archivos que no son vídeos terminados
 *   (`AlmacenVideosRepeticion.limpiarTemporales`).
 * - El flujo emite [ProgresoRepeticion.Preparando], después [ProgresoRepeticion.Descargando] (solo si falta satélite y
 *   la red lo permite), [ProgresoRepeticion.Renderizando] y por último [ProgresoRepeticion.Terminado] o
 *   [ProgresoRepeticion.Fallo]. Un error esperable se emite como Fallo, no se lanza.
 * - Cancelar el cobro del flujo (o llamar a [cancelar]) aborta el trabajo y borra los temporales.
 */
interface GeneradorRepeticion {
    /**
     * Qué falta y con qué calidad saldría el vídeo del recorrido [idRecorrido] con estas [opciones]. No descarga ni
     * escribe nada.
     */
    suspend fun preparar(
        idRecorrido: Long,
        opciones: OpcionesRepeticion,
    ): Preparacion

    /**
     * Genera los vídeos pedidos en las [opciones]. El satélite que falta solo se descarga con Wi-Fi; con datos móviles
     * solo si [permitirDatosMoviles] es true (la pantalla lo pone tras confirmar con el usuario). Sin red (o sin
     * permiso) se renderiza con lo que haya.
     */
    fun generar(
        idRecorrido: Long,
        opciones: OpcionesRepeticion,
        permitirDatosMoviles: Boolean = false,
    ): Flow<ProgresoRepeticion>

    /** Aborta la generación en curso, si la hay. */
    fun cancelar()
}
