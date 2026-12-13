package app.trombito.rallycopilot.motor.repeticion

import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import kotlin.math.atan2
import kotlin.math.hypot

/** Vector en metros locales: [x] este, [y] norte, [z] altura sobre el mar (con la exageración vertical aplicada). */
data class Vec3(
    val x: Double,
    val y: Double,
    val z: Double,
)

/**
 * Cámara de un fotograma: dónde está ([posicion]), a qué mira ([objetivo]), cuánto se inclina ([alabeoGrados]) y su
 * campo de visión vertical ([campoVisionGrados]). Acimut, elevación y distancia se derivan de las posiciones.
 */
data class Camara(
    val posicion: Vec3,
    val objetivo: Vec3,
    val alabeoGrados: Double,
    val campoVisionGrados: Double,
) {
    private val dx get() = posicion.x - objetivo.x
    private val dy get() = posicion.y - objetivo.y
    private val dz get() = posicion.z - objetivo.z

    /** Rumbo (0–360, desde el norte) del objetivo hacia la cámara. */
    val acimutGrados: Double get() = (Math.toDegrees(atan2(dx, dy)) + VUELTA) % VUELTA

    /** Elevación de la cámara sobre el horizonte del objetivo, en grados. */
    val elevacionGrados: Double get() = Math.toDegrees(atan2(dz, hypot(dx, dy)))

    /** Distancia de la cámara al objetivo, en metros. */
    val distanciaM: Double get() = hypot(hypot(dx, dy), dz)

    private companion object {
        const val VUELTA = 360.0
    }
}

/** Plano en el que está la cámara en un fotograma. */
enum class TipoPlano {
    DESPEGUE,
    PERSECUCION,
    ORBITA,
    LATERAL,
    CENITAL,
    GENERAL,
    LLEGADA,
}

/** Qué hace destacable un momento del viaje. */
enum class TipoDestacado {
    SALIDA_TRAMO,
    META_TRAMO,
    PICO_G,
    VELOCIDAD_MAXIMA,
    CUMBRE,
    CURVA_CERRADA,
}

/** Momento destacado activo en un fotograma; [valor] es la cifra del rótulo (g, m/s, m de altura) si la hay. */
data class Destacado(
    val tipo: TipoDestacado,
    val etiqueta: String,
    val valor: Double?,
)

/** Estado del rótulo de tramo: crono desde la salida, delta en vivo y si ya se cruzó la meta. */
data class EstadoTramo(
    val nombre: String,
    val cronoMs: Long,
    val deltaMs: Long?,
    val esRecord: Boolean,
    val terminado: Boolean,
)

/** Nota de pacenote que se enseña en un fotograma. */
data class NotaVisible(
    val texto: String,
    val grado: Int,
)

/**
 * Estado de los rótulos de un fotograma. [relojMs] cuenta desde el punto de corte (0 al empezar el vídeo);
 * [velocidadMs] es null si el usuario no quiere ver la velocidad; [alturaM] es la real del terreno (sin exagerar).
 */
data class EstadoRotulos(
    val relojMs: Long,
    val distanciaM: Double,
    val velocidadMs: Double?,
    val alturaM: Double,
    val tramo: EstadoTramo?,
    val nota: NotaVisible?,
    val destacado: Destacado?,
    val mostrarLogo: Boolean,
)

/** Un fotograma del vídeo: cámara, coche, plano y rótulos. [progreso] es 0..1 de la ruta recortada. */
data class Fotograma(
    val indice: Int,
    val tiempoS: Double,
    val camara: Camara,
    val progreso: Double,
    val coche: Vec3,
    val rumboCocheGrados: Double,
    val plano: TipoPlano,
    val rotulos: EstadoRotulos,
    /** Dónde iría ahora la mejor pasada previa del tramo en curso; null fuera de un tramo con pasada previa. */
    val fantasma: Vec3? = null,
)

/** Punto de la ruta ya limpia, para pintar la cinta: coordenadas locales, distancia, instante y velocidad. */
data class PuntoRuta(
    val x: Double,
    val y: Double,
    val z: Double,
    val distanciaM: Double,
    val tiempoMs: Long,
    val velocidadMs: Double,
)

/** Cómo es el vídeo de un guion: [formato], [fps], [duracionS] exacta y [musicaId] (que el guion solo reenvía). */
data class EspecificacionVideo(
    val formato: FormatoRender,
    val fps: Int,
    val duracionS: Int,
    val musicaId: String?,
)

/**
 * Guion de un vídeo: lista inmutable de [fotogramas] a [EspecificacionVideo.fps] (el primero en t=0 y el último en
 * [EspecificacionVideo.duracionS], de ahí `duracionS * fps + 1` fotogramas) y la [ruta] limpia. [proyeccion] pasa de
 * metros locales a grados; su origen es el primer punto de la ruta limpia (nunca un punto recortado o privado).
 * [omitidoPorZonasM] son los metros de traza que se perdieron porque una zona privada partió la ruta (0 si no hubo):
 * la pantalla debe avisar cuando no es 0.
 */
class GuionRepeticion(
    val especificacion: EspecificacionVideo,
    val proyeccion: ProyeccionPlana,
    val ruta: List<PuntoRuta>,
    val fotogramas: List<Fotograma>,
    val omitidoPorZonasM: Double = 0.0,
) {
    /**
     * Dónde está el coche en cada momento destacado con plano propio (pico G, velocidad máxima, cumbre, curva
     * cerrada): el punto del fotograma central de cada tramo seguido de fotogramas con el mismo destacado. Las salidas
     * y metas de tramo no cuentan (ya llevan su arco).
     */
    fun puntosDestacados(): List<Vec3> {
        val puntos = ArrayList<Vec3>()
        var inicio = -1
        var actual: Destacado? = null

        fun cerrar(fin: Int) {
            if (actual != null && inicio >= 0) puntos += fotogramas[(inicio + fin) / 2].coche
        }
        for ((i, f) in fotogramas.withIndex()) {
            val d = f.rotulos.destacado?.takeIf { it.tipo !in TRAMO_SIN_PLANO }
            if (d != actual) {
                cerrar(i - 1)
                actual = d
                inicio = i
            }
        }
        cerrar(fotogramas.lastIndex)
        return puntos
    }

    val formato: FormatoRender get() = especificacion.formato
    val fps: Int get() = especificacion.fps
    val duracionS: Int get() = especificacion.duracionS
    val musicaId: String? get() = especificacion.musicaId

    /** Dos guiones son iguales si dan los mismos fotogramas (lo que prueba el determinismo). */
    override fun equals(other: Any?): Boolean =
        other is GuionRepeticion &&
            especificacion == other.especificacion &&
            ruta == other.ruta &&
            fotogramas == other.fotogramas &&
            omitidoPorZonasM == other.omitidoPorZonasM

    override fun hashCode(): Int = fotogramas.hashCode() * HASH_PRIMO + especificacion.hashCode()

    private companion object {
        val TRAMO_SIN_PLANO = setOf(TipoDestacado.SALIDA_TRAMO, TipoDestacado.META_TRAMO)
        const val HASH_PRIMO = 31
    }
}
