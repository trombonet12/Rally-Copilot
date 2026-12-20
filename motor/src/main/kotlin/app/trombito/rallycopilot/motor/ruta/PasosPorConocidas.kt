package app.trombito.rallycopilot.motor.ruta

import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.Rumbo
import app.trombito.rallycopilot.motor.geo.fraccionEnSegmento
import kotlin.math.abs
import kotlin.math.hypot

/** En qué sentido se puede recorrer una [ViaConocida] respecto al orden de sus puntos. */
enum class SentidoPaso { AMBOS, SOLO_ADELANTE, SOLO_ATRAS }

/** Una vía que Joan ya ha conducido: sus [puntos] (en el sentido de dibujo) y [sentido] en que se puede recorrer. */
data class ViaConocida(
    val puntos: List<PuntoGeo>,
    val sentido: SentidoPaso = SentidoPaso.AMBOS,
)

/**
 * Un punto de paso para forzar una ruta candidata por una vía conocida: el [punto], el [rumboGrados] de la marcha por
 * ella (para que Valhalla no pida una media vuelta) y los [metrosConocidos] de esa vía que la ruta no tenía.
 */
data class PasoPorConocida(
    val punto: PuntoGeo,
    val rumboGrados: Double,
    val metrosConocidos: Double,
)

/**
 * Dónde forzar rutas candidatas para que pasen por carreteras que Joan conoce (decisión de Joan, 2026-12-20): de las
 * vías [ViaConocida] cercanas a la ruta rápida, las que tienen un tramo largo apartado de ella ([FUERA_DE_RUTA_M]) y
 * que avanza en el sentido de la marcha. Cada una da un [PasoPorConocida] en la mitad de su tramo; salen como mucho
 * [MAX_PASOS], los de más metros primero y separados al menos [SEPARACION_M]. Solo propone: la ruta que salga de
 * cada paso la valora y limita el selector (topes de tiempo y de km), así que un paso malo no llega a elegirse.
 */
object PasosPorConocidas {
    /** Hasta dónde (m) se busca a cada lado de la rápida. */
    const val CORREDOR_M = 4_000.0

    /** Un punto a más de esto (m) de la rápida no es parte de ella. */
    const val FUERA_DE_RUTA_M = 150.0

    /** Tramo mínimo (m) fuera de la rápida para que valga la pena un desvío. */
    const val MIN_TRAMO_M = 800.0

    const val MAX_PASOS = 2

    /** Distancia mínima (m) entre dos pasos devueltos. */
    const val SEPARACION_M = 2_000.0

    private const val PASO_MUESTREO_M = 100.0

    /** Fracción de la ruta (por cada extremo) en la que no se fuerza ningún paso: ahí no hay desvío que hacer. */
    private const val MARGEN_RUTA = 0.03

    /** Lo que avanza el tramo a lo largo de la rápida, como mínimo, respecto a su longitud: no vale cruzarla. */
    private const val AVANCE_MIN = 0.5

    fun buscar(
        rapida: List<PuntoGeo>,
        vias: List<ViaConocida>,
        maximo: Int = MAX_PASOS,
    ): List<PasoPorConocida> {
        if (rapida.size < 2 || vias.isEmpty()) return emptyList()
        val linea = LineaRuta(rapida)
        val candidatos = vias.flatMap { tramosDe(it, linea) }.sortedByDescending { it.metrosConocidos }
        val elegidos = ArrayList<PasoPorConocida>()
        for (c in candidatos) {
            if (elegidos.size >= maximo) break
            if (elegidos.none { linea.plano.distancia(it.punto, c.punto) < SEPARACION_M }) elegidos += c
        }
        return elegidos
    }

    /** Los tramos de [via] que valen como paso: uno por cada racha de puntos apartados de la rápida. */
    private fun tramosDe(
        via: ViaConocida,
        linea: LineaRuta,
    ): List<PasoPorConocida> {
        val muestras = muestrear(via.puntos)
        if (muestras.size < 2) return emptyList()
        val medidas = muestras.map { Medida(it, linea.distanciaA(it), linea.progresoDe(it)) }
        val resultado = ArrayList<PasoPorConocida>()
        var racha = ArrayList<Int>()
        for (i in medidas.indices) {
            val fuera = medidas[i].lateralM > FUERA_DE_RUTA_M && medidas[i].lateralM <= CORREDOR_M
            if (fuera) {
                racha += i
            } else {
                pasoDe(racha, muestras, medidas, via.sentido, linea)?.let { resultado += it }
                racha = ArrayList()
            }
        }
        pasoDe(racha, muestras, medidas, via.sentido, linea)?.let { resultado += it }
        return resultado
    }

    private fun pasoDe(
        racha: List<Int>,
        muestras: List<PuntoGeo>,
        medidas: List<Medida>,
        sentido: SentidoPaso,
        linea: LineaRuta,
    ): PasoPorConocida? =
        racha
            .takeIf { sirve(it, medidas, sentido, linea) }
            ?.let { construir(it, muestras, medidas) }

    /**
     * La racha vale si es larga, avanza a lo largo de la rápida (no la cruza), su mitad no queda junto al origen ni
     * al destino y la vía se puede recorrer en el sentido de la marcha.
     */
    private fun sirve(
        racha: List<Int>,
        medidas: List<Medida>,
        sentido: SentidoPaso,
        linea: LineaRuta,
    ): Boolean {
        val largoM = (racha.size - 1) * PASO_MUESTREO_M
        val avance = if (racha.size < 2) 0.0 else medidas[racha.last()].progresoM - medidas[racha.first()].progresoM
        val progreso = if (racha.isEmpty()) 0.0 else medidas[racha[racha.size / 2]].progresoM / linea.largoM
        val permitido = if (avance > 0.0) sentido != SentidoPaso.SOLO_ATRAS else sentido != SentidoPaso.SOLO_ADELANTE
        return racha.size >= 2 &&
            largoM >= MIN_TRAMO_M &&
            abs(avance) >= AVANCE_MIN * largoM &&
            progreso in MARGEN_RUTA..(1.0 - MARGEN_RUTA) &&
            permitido
    }

    /** El paso en la mitad de la [racha], con el rumbo de la vía en el sentido en que avanza la ruta. */
    private fun construir(
        racha: List<Int>,
        muestras: List<PuntoGeo>,
        medidas: List<Medida>,
    ): PasoPorConocida {
        val medio = racha[racha.size / 2]
        val adelante = medidas[racha.last()].progresoM > medidas[racha.first()].progresoM
        val antes = muestras[maxOf(medio - 1, 0)]
        val despues = muestras[minOf(medio + 1, muestras.lastIndex)]
        val rumbo = if (adelante) Rumbo.entre(antes, despues) else Rumbo.entre(despues, antes)
        return PasoPorConocida(muestras[medio], rumbo, (racha.size - 1) * PASO_MUESTREO_M)
    }

    /** Los puntos de [linea] a [PASO_MUESTREO_M] metros uno de otro, con el primero y el último. */
    private fun muestrear(linea: List<PuntoGeo>): List<PuntoGeo> {
        if (linea.size < 2) return linea
        val salida = arrayListOf(linea.first())
        var proximo = PASO_MUESTREO_M
        var recorrido = 0.0
        for (i in 1 until linea.size) {
            val a = linea[i - 1]
            val b = linea[i]
            val tramo = a.distanciaA(b)
            while (tramo > 0.0 && recorrido + tramo >= proximo) {
                val f = (proximo - recorrido) / tramo
                salida += PuntoGeo(a.lat + (b.lat - a.lat) * f, a.lon + (b.lon - a.lon) * f)
                proximo += PASO_MUESTREO_M
            }
            recorrido += tramo
        }
        if (salida.last().distanciaA(linea.last()) > 1.0) salida += linea.last()
        return salida
    }

    private class Medida(
        val punto: PuntoGeo,
        val lateralM: Double,
        val progresoM: Double,
    )

    /** La rápida en el plano local, con los metros acumulados en cada vértice para medir el avance. */
    private class LineaRuta(
        val puntos: List<PuntoGeo>,
    ) {
        val plano = ProyeccionPlana.deTraza(puntos)
        private val xs = puntos.map { plano.x(it) }
        private val ys = puntos.map { plano.y(it) }
        private val acumulado = DoubleArray(puntos.size)

        init {
            for (i in 1 until puntos.size) {
                acumulado[i] = acumulado[i - 1] + hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
            }
        }

        val largoM: Double get() = acumulado.last()

        fun distanciaA(p: PuntoGeo): Double = plano.distanciaAPolilinea(p, puntos)

        /** Metros desde el origen de la rápida hasta el punto de ella más cercano a [p]. */
        fun progresoDe(p: PuntoGeo): Double {
            val px = plano.x(p)
            val py = plano.y(p)
            var mejorD = Double.POSITIVE_INFINITY
            var mejorM = 0.0
            for (i in 1 until puntos.size) {
                val dx = xs[i] - xs[i - 1]
                val dy = ys[i] - ys[i - 1]
                val t = fraccionEnSegmento(px, py, xs[i - 1], ys[i - 1], xs[i], ys[i])
                val d = hypot(px - (xs[i - 1] + t * dx), py - (ys[i - 1] + t * dy))
                if (d < mejorD) {
                    mejorD = d
                    mejorM = acumulado[i - 1] + t * hypot(dx, dy)
                }
            }
            return mejorM
        }
    }
}
