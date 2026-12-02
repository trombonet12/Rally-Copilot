package app.trombito.rallycopilot.data.comunidad.vivo

import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.simplificar
import app.trombito.rallycopilot.motor.ruta.Polyline6
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * La ruta del líder tal como viaja en la convocatoria: la polyline de la ruta guiada (todos sus puntos) se simplifica
 * (Douglas-Peucker) con tolerancias crecientes hasta que cabe en [MAX_CARACTERES]. Un evento Nostr cifrado y en
 * base64url ocupa ~1,35 veces el texto en claro, así que 10 000 caracteres de ruta quedan muy por debajo de los
 * 16 KB y de los 128 KB de `strfry`; no hace falta trocearla. Con 8 m de tolerancia una ruta de decenas de km ya cabe;
 * la tolerancia solo sube para rutas larguísimas.
 */
object RutaConvocatoria {
    const val MAX_CARACTERES = 10_000
    private val TOLERANCIAS_M = listOf(8.0, 15.0, 30.0, 60.0, 120.0, 250.0, 500.0)

    /** null si [polyline] no se puede decodificar o tiene menos de dos puntos. */
    fun comprimir(polyline: String): String? {
        val puntos =
            try {
                Polyline6.decodificar(polyline)
            } catch (_: IllegalArgumentException) {
                return null
            }
        if (puntos.size < 2) return null
        var ultima = polyline
        for (tolerancia in TOLERANCIAS_M) {
            ultima = Polyline6.codificar(puntos.simplificar(tolerancia))
            if (ultima.length <= MAX_CARACTERES) break
        }
        return ultima
    }
}

/**
 * Metros recorridos sobre la ruta del líder por un punto (proyección plana local sobre el segmento más cercano).
 * Con estado: tras la primera medida solo busca cerca del último progreso (de [VENTANA_ATRAS_M] atrás a
 * [VENTANA_ADELANTE_M] adelante), para rutas que pasan dos veces por el mismo sitio; si ahí queda lejos de la ruta,
 * busca en toda ella. A más de [DESVIO_MAX_M] de la ruta no hay progreso (null). Una instancia por sesión, usada
 * desde un solo hilo.
 */
class ProgresoEnRuta private constructor(
    puntos: List<PuntoGeo>,
) {
    private val plano = ProyeccionPlana.deTraza(puntos)
    private val xs = DoubleArray(puntos.size) { plano.x(puntos[it]) }
    private val ys = DoubleArray(puntos.size) { plano.y(puntos[it]) }
    private val acumulada = DoubleArray(puntos.size)
    private var ultimo: Double? = null

    init {
        for (i in 1 until puntos.size) acumulada[i] = acumulada[i - 1] + hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
    }

    private class Candidato(
        val progresoM: Double,
        val distanciaM: Double,
    )

    /** Metros desde la salida, o null si [punto] está a más de [DESVIO_MAX_M] de la ruta. */
    fun progreso(punto: PuntoGeo): Int? {
        val x = plano.x(punto)
        val y = plano.y(punto)
        val previo = ultimo
        val cerca = previo?.let { buscar(x, y, it - VENTANA_ATRAS_M, it + VENTANA_ADELANTE_M) }
        val mejor = cerca?.takeIf { it.distanciaM <= DESVIO_VENTANA_M } ?: buscar(x, y, 0.0, acumulada.last())
        if (mejor == null || mejor.distanciaM > DESVIO_MAX_M) return null
        ultimo = mejor.progresoM
        return mejor.progresoM.roundToInt()
    }

    private fun buscar(
        x: Double,
        y: Double,
        desde: Double,
        hasta: Double,
    ): Candidato? {
        var mejor: Candidato? = null
        for (i in 0 until acumulada.lastIndex) {
            val largo = acumulada[i + 1] - acumulada[i]
            if (largo <= 0.0 || acumulada[i + 1] < desde || acumulada[i] > hasta) continue
            val dx = xs[i + 1] - xs[i]
            val dy = ys[i + 1] - ys[i]
            val libre = ((x - xs[i]) * dx + (y - ys[i]) * dy) / (largo * largo)
            val tMin = ((desde - acumulada[i]) / largo).coerceIn(0.0, 1.0)
            val tMax = ((hasta - acumulada[i]) / largo).coerceIn(0.0, 1.0)
            val t = libre.coerceIn(tMin, tMax)
            val distancia = hypot(x - (xs[i] + t * dx), y - (ys[i] + t * dy))
            if (mejor == null || distancia < mejor.distanciaM) mejor = Candidato(acumulada[i] + t * largo, distancia)
        }
        return mejor
    }

    companion object {
        const val VENTANA_ATRAS_M = 300.0
        const val VENTANA_ADELANTE_M = 3_000.0
        const val DESVIO_VENTANA_M = 100.0
        const val DESVIO_MAX_M = 200.0

        /** null si no hay ruta, no se puede decodificar o no tiene longitud. */
        fun desde(polyline: String?): ProgresoEnRuta? {
            if (polyline.isNullOrEmpty()) return null
            val puntos =
                try {
                    Polyline6.decodificar(polyline)
                } catch (_: IllegalArgumentException) {
                    return null
                }
            if (puntos.size < 2) return null
            return ProgresoEnRuta(puntos).takeIf { it.acumulada.last() > 0.0 }
        }
    }
}
