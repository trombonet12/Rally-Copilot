package app.trombito.rallycopilot.motor.repeticion

import app.trombito.rallycopilot.motor.geo.FuenteAltura
import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

/** Lado (m) de la rejilla en que se cachea el relieve; entre nodos se interpola en bilineal. */
private const val CELDA_M = 20.0

/** Radio (m) en que la cámara debe quedar por encima del terreno, y holgura (m) sobre su máximo. */
internal const val RADIO_SUELO_M = 100.0
internal const val HOLGURA_SUELO_M = 60.0

/** Muestras de la línea de visión entre cámara y objetivo, y holgura (m) del terreno sobre ella. */
internal const val MUESTRAS_VISTA = 16
private const val HOLGURA_VISTA_M = 2.0

private const val PUNTOS_ANILLO = 8
private const val VUELTA_RAD = 2.0 * Math.PI

/** Elevaciones (grados) entre las que se busca la mínima que despeja el terreno, y paso de la búsqueda. */
internal const val ELEVACION_MIN_GRADOS = 8.0
internal const val ELEVACION_MAX_GRADOS = 85.0
private const val PASO_BUSQUEDA_GRADOS = 2.5
private const val BITS_CLAVE = 32

/**
 * Relieve en metros locales para el guion: la [fuente] se cachea en una rejilla y se interpola; las alturas ya llevan
 * la [exageracion] vertical. Responde a «¿está la cámara por encima del terreno y ve al coche?» y calcula la
 * elevación mínima que lo cumple (pasos 5 de § 2.5).
 */
internal class Terreno(
    private val proyeccion: ProyeccionPlana,
    private val fuente: FuenteAltura,
    val exageracion: Double,
    val radioSueloM: Double = RADIO_SUELO_M,
    val holguraSueloM: Double = HOLGURA_SUELO_M,
) {
    private val cache = HashMap<Long, Double>()

    private fun nodo(
        ix: Int,
        iy: Int,
    ): Double {
        val clave = (ix.toLong() shl BITS_CLAVE) xor (iy.toLong() and MASCARA_32)
        return cache[clave] ?: calcularNodo(clave, ix, iy)
    }

    /** Lee el relieve en un nodo. La caché es acotada: al llenarse se vacía (se recalcula igual, es determinista). */
    private fun calcularNodo(
        clave: Long,
        ix: Int,
        iy: Int,
    ): Double {
        if (cache.size >= NODOS_MAX) cache.clear()
        val p = proyeccion.aPunto(ix * CELDA_M, iy * CELDA_M)
        val h = fuente.altura(p.lat, p.lon)
        val valor = if (h != null && h.isFinite()) h * exageracion else 0.0
        cache[clave] = valor
        return valor
    }

    /** Altura (m, exagerada) del terreno en ([x], [y]). */
    fun altura(
        x: Double,
        y: Double,
    ): Double {
        val gx = x / CELDA_M
        val gy = y / CELDA_M
        val ix = floor(gx).toInt()
        val iy = floor(gy).toInt()
        val fx = gx - ix
        val fy = gy - iy
        val abajo = nodo(ix, iy) * (1 - fx) + nodo(ix + 1, iy) * fx
        val arriba = nodo(ix, iy + 1) * (1 - fx) + nodo(ix + 1, iy + 1) * fx
        return abajo * (1 - fy) + arriba * fy
    }

    /** Máximo del terreno en el centro y en un anillo de [radio] metros alrededor de ([x], [y]). */
    fun maximoEnRadio(
        x: Double,
        y: Double,
        radio: Double = radioSueloM,
    ): Double {
        var m = altura(x, y)
        for (k in 0 until PUNTOS_ANILLO) {
            val a = VUELTA_RAD * k / PUNTOS_ANILLO
            m = max(m, altura(x + radio * sin(a), y + radio * cos(a)))
        }
        return m
    }

    /** ¿Ve [desde] a [hasta] sin que el terreno tape la línea? [MUESTRAS_VISTA] muestras, sin los extremos. */
    fun despejada(
        desde: Vec3,
        hasta: Vec3,
    ): Boolean {
        for (k in 1..MUESTRAS_VISTA) {
            val t = k.toDouble() / (MUESTRAS_VISTA + 1)
            val px = desde.x + (hasta.x - desde.x) * t
            val py = desde.y + (hasta.y - desde.y) * t
            val pz = desde.z + (hasta.z - desde.z) * t
            if (altura(px, py) + HOLGURA_VISTA_M > pz) return false
        }
        return true
    }

    /** Posición de una cámara a [distanciaM] del [objetivo], con acimut y elevación en grados. */
    fun posicionCamara(
        objetivo: Vec3,
        acimutGrados: Double,
        distanciaM: Double,
        elevacionGrados: Double,
    ): Vec3 {
        val az = Math.toRadians(acimutGrados)
        val el = Math.toRadians(elevacionGrados)
        val horizontal = distanciaM * cos(el)
        return Vec3(
            objetivo.x + horizontal * sin(az),
            objetivo.y + horizontal * cos(az),
            objetivo.z + distanciaM * sin(el),
        )
    }

    /** Suelo libre y línea de visión al objetivo y al coche, con la cámara en [camara]. */
    fun camaraValida(
        camara: Vec3,
        objetivo: Vec3,
        coche: Vec3,
    ): Boolean =
        camara.z >= maximoEnRadio(camara.x, camara.y) + holguraSueloM &&
            despejada(camara, objetivo) &&
            despejada(camara, coche)

    /**
     * Menor elevación (grados) tal que esa y todas las mayores hasta [ELEVACION_MAX_GRADOS] dejan la cámara válida;
     * [ELEVACION_MAX_GRADOS] si ni la máxima lo consigue.
     */
    fun elevacionMinima(
        objetivo: Vec3,
        coche: Vec3,
        acimutGrados: Double,
        distanciaM: Double,
    ): Double {
        val barrido =
            generateSequence(ELEVACION_MAX_GRADOS) {
                if (it > ELEVACION_MIN_GRADOS) maxOf(it - PASO_BUSQUEDA_GRADOS, ELEVACION_MIN_GRADOS) else null
            }
        return barrido
            .takeWhile { camaraValida(posicionCamara(objetivo, acimutGrados, distanciaM, it), objetivo, coche) }
            .lastOrNull() ?: ELEVACION_MAX_GRADOS
    }

    private companion object {
        const val MASCARA_32 = 0xFFFFFFFFL

        /** Nodos de la rejilla que se guardan como máximo (unos 20 MB). */
        const val NODOS_MAX = 400_000
    }
}
