package app.trombito.rallycopilot.motor.repeticion

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** Formato de vídeo que pide el usuario; [LOS_DOS] genera un guion por cada formato concreto. */
enum class FormatoVideo {
    VERTICAL_9_16,
    HORIZONTAL_16_9,
    LOS_DOS,
    ;

    /** Los formatos concretos que hay que renderizar. */
    fun formatos(): List<FormatoRender> =
        when (this) {
            VERTICAL_9_16 -> listOf(FormatoRender.VERTICAL_9_16)
            HORIZONTAL_16_9 -> listOf(FormatoRender.HORIZONTAL_16_9)
            LOS_DOS -> FormatoRender.entries
        }
}

/** Formato concreto de un render, con su resolución de referencia (px). */
enum class FormatoRender(
    val ancho: Int,
    val alto: Int,
) {
    VERTICAL_9_16(1080, 1920),
    HORIZONTAL_16_9(1920, 1080),
}

/** Duración que elige el usuario; [AUTOMATICA] sale de los kilómetros del viaje. */
enum class DuracionVideo(
    val segundos: Int?,
) {
    CORTA_30(30),
    NORMAL_60(60),
    LARGA_120(120),
    AUTOMATICA(null),
}

/**
 * Zona privada: círculo de [radioM] metros alrededor de ([lat], [lon]) que no sale en el vídeo ni se encuadra de cerca.
 *
 * Para que varios vídeos con salidas distintas no permitan triangular el centro, el corte se hace alrededor de un
 * centro **desplazado** ([desfaseEsteM], [desfaseNorteM]): un vector aleatorio fijo y secreto que la app guarda con la
 * zona (ver [conDesfaseSecreto]). El círculo de corte es más grande (radio + desfase + margen) y siempre cubre la zona
 * verdadera.
 */
data class ZonaPrivada(
    val lat: Double,
    val lon: Double,
    val radioM: Double,
    val desfaseEsteM: Double = 0.0,
    val desfaseNorteM: Double = 0.0,
) {
    init {
        require(lat in -LATITUD_MAX..LATITUD_MAX) { "Latitud de la zona privada fuera de rango" }
        require(lon in -LONGITUD_MAX..LONGITUD_MAX) { "Longitud de la zona privada fuera de rango" }
        require(radioM > 0.0 && radioM.isFinite()) { "El radio de la zona privada debe ser positivo" }
        require(desfaseEsteM.isFinite() && desfaseNorteM.isFinite()) { "El desfase de la zona debe ser finito" }
    }

    /** Módulo (m) del desfase secreto. */
    val desfaseM: Double get() = hypot(desfaseEsteM, desfaseNorteM)

    /** Esta misma zona con un desfase secreto de entre 25 % y 75 % del radio, determinado por [semilla]. */
    fun conDesfaseSecreto(semilla: Long): ZonaPrivada {
        val azar = Random(semilla)
        val modulo = radioM * (DESFASE_MIN + (DESFASE_MAX - DESFASE_MIN) * azar.nextDouble())
        val angulo = 2.0 * PI * azar.nextDouble()
        return copy(desfaseEsteM = modulo * sin(angulo), desfaseNorteM = modulo * cos(angulo))
    }

    private companion object {
        const val LATITUD_MAX = 90.0
        const val LONGITUD_MAX = 180.0
        const val DESFASE_MIN = 0.25
        const val DESFASE_MAX = 0.75
    }
}

/**
 * Todo lo que el usuario puede personalizar del vídeo; todo lo que afecta a la cámara sale de aquí.
 *
 * - [recorteInicioM] y [recorteFinM]: metros de ruta que se quitan al principio y al final (por defecto 0).
 * - [exageracionVertical] (1,0–1,5): multiplica las alturas del relieve; las alturas de los fotogramas ya la llevan.
 * - [intensidadOrbitas] e [intensidadDestacados] (0–2): 0 las desactiva, 1 es lo normal, 2 el doble de barrido o de
 *   momentos destacados.
 * - [musicaId]: pista elegida o null para ninguna; el guion solo la reenvía.
 * - [vozCopiloto]: el copiloto canta la nota de las curvas destacadas sobre la música (no afecta a la cámara).
 */
data class OpcionesRepeticion(
    val formato: FormatoVideo = FormatoVideo.VERTICAL_9_16,
    val duracion: DuracionVideo = DuracionVideo.AUTOMATICA,
    val fps: Int = FPS_POR_DEFECTO,
    val recorteInicioM: Double = 0.0,
    val recorteFinM: Double = 0.0,
    val zonasPrivadas: List<ZonaPrivada> = emptyList(),
    val mostrarVelocidad: Boolean = true,
    val exageracionVertical: Double = EXAGERACION_POR_DEFECTO,
    val intensidadOrbitas: Double = 1.0,
    val intensidadDestacados: Double = 1.0,
    val musicaId: String? = null,
    val logo: Boolean = true,
    val vozCopiloto: Boolean = true,
) {
    init {
        require(fps in FPS_MIN..FPS_MAX) { "fps fuera de $FPS_MIN..$FPS_MAX: $fps" }
        require(recorteInicioM >= 0.0 && recorteFinM >= 0.0) { "Los recortes no pueden ser negativos" }
        require(exageracionVertical in EXAGERACION_MIN..EXAGERACION_MAX) { "Exageración vertical fuera de rango" }
        require(intensidadOrbitas in 0.0..INTENSIDAD_MAX) { "Intensidad de órbitas fuera de rango" }
        require(intensidadDestacados in 0.0..INTENSIDAD_MAX) { "Intensidad de destacados fuera de rango" }
    }

    companion object {
        const val FPS_POR_DEFECTO = 30
        const val FPS_MIN = 10
        const val FPS_MAX = 60
        const val EXAGERACION_POR_DEFECTO = 1.25
        const val EXAGERACION_MIN = 1.0
        const val EXAGERACION_MAX = 1.5
        const val INTENSIDAD_MAX = 2.0
    }
}
