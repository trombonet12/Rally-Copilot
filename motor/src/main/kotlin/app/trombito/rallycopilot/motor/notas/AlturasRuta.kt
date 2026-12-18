package app.trombito.rallycopilot.motor.notas

import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.Rumbo
import app.trombito.rallycopilot.motor.geo.longitudMetros
import app.trombito.rallycopilot.motor.vias.Coincidencia
import app.trombito.rallycopilot.motor.vias.GrafoVias
import app.trombito.rallycopilot.motor.vias.IndiceVias
import app.trombito.rallycopilot.motor.vias.PerfilVia
import app.trombito.rallycopilot.motor.vias.Via
import kotlin.math.hypot

/**
 * Perfil de altura de una ruta: una altura cada [PASO_M] metros con la misma `s` que [Remuestreo] sin suavizado
 * (la posición acumulada de la polilínea: muestra `k` en `k * 5` m). Cada muestra se proyecta sobre la vía más
 * cercana (con el rumbo de la ruta) y se lee su perfil en la posición proyectada. Puro y determinista.
 */
object AlturasRuta {
    const val PASO_M = 5.0
    const val RADIO_VIA_M = 25.0

    /**
     * Alturas (m) cada [PASO_M] metros a lo largo de [ruta]. Las muestras sin vía a ≤ [radioViaM] o cuya vía no
     * tiene perfil se interpolan entre las vecinas válidas (en los extremos se repite la válida más próxima).
     * Si ninguna muestra es válida, o la ruta tiene menos de dos puntos distintos, devuelve una lista vacía.
     */
    fun calcular(
        ruta: List<PuntoGeo>,
        indice: IndiceVias,
        perfiles: Map<Long, PerfilVia>,
        radioViaM: Double = RADIO_VIA_M,
        grafo: GrafoVias? = null,
    ): List<Double> {
        val muestras = muestrear(ruta)
        val longitudes = HashMap<Long, Double>()
        val seguidor = ViaDeMuestras(indice, radioViaM, grafo)
        val crudas =
            DoubleArray(muestras.size) { k ->
                val coincidencia = seguidor.siguiente(muestras[k])
                val perfil = coincidencia?.let { perfiles[it.via.id] }
                if (coincidencia == null || perfil == null) {
                    Double.NaN
                } else {
                    val largo = longitudes.getOrPut(coincidencia.via.id) { coincidencia.via.puntos.longitudMetros() }
                    perfil.alturaM(coincidencia.posicionEnViaM, largo)
                }
            }
        return rellenar(crudas)
    }

    /**
     * Vía de cada muestra de la ruta, recorridas en orden, con continuidad de nivel: si la vía de la muestra anterior
     * sigue a la vista (dentro del radio y sin haber terminado) no se salta a otra de distinto nivel (puente, túnel o
     * `layer`). Así la carretera que pasa por debajo de una rotonda elevada no toma el perfil del tablero de la
     * rotonda, que en planta cae sobre ella. Mismo criterio que [app.trombito.rallycopilot.motor.vias.SeguidorVia].
     *
     * Con [grafo], si la vía anterior acaba (la autovía partida en dos justo bajo la rotonda) la siguiente es la que
     * continúa de ella (comparte su nodo extremo), no la rotonda de otro nivel que cae en planta sobre la ruta.
     */
    internal class ViaDeMuestras(
        private val indice: IndiceVias,
        private val radioM: Double = RADIO_VIA_M,
        private val grafo: GrafoVias? = null,
    ) {
        private var actual: Via? = null
        private val largos = HashMap<Long, Double>()

        fun siguiente(m: Muestra): Coincidencia? {
            val candidata = indice.cercana(m.punto, m.rumboGrados, radioM)
            val previa = actual
            val elegida =
                if (candidata != null && previa != null && candidata.via.nivel != previa.nivel) {
                    sigueEnLaPrevia(m, previa) ?: continuacion(m, previa, candidata) ?: candidata
                } else {
                    candidata
                }
            if (elegida != null) actual = elegida.via
            return elegida
        }

        /**
         * La vía que continúa de [previa] (comparte uno de sus extremos y es la más cercana a la muestra) cuando la
         * [candidata], de otro nivel, no está conectada con ella; null si no hay grafo o no hay tal continuación.
         */
        private fun continuacion(
            m: Muestra,
            previa: Via,
            candidata: Coincidencia,
        ): Coincidencia? {
            if (grafo == null || grafo.conectadas(previa, candidata.via)) return null
            return listOf(previa.puntos.first(), previa.puntos.last())
                .flatMap { grafo.aristas(it) }
                .map { it.via }
                .filter { it.id != previa.id }
                .distinctBy { it.id }
                .mapNotNull { indice.buscar(m.punto, m.rumboGrados, radioM, it.id)?.coincidencia }
                .minByOrNull { it.distanciaMetros }
        }

        /** La [previa] si la muestra sigue sobre ella: dentro del radio y antes de su último punto. */
        private fun sigueEnLaPrevia(
            m: Muestra,
            previa: Via,
        ): Coincidencia? {
            val propia = indice.buscar(m.punto, m.rumboGrados, radioM, previa.id)?.coincidencia ?: return null
            val largo = largos.getOrPut(previa.id) { previa.puntos.longitudMetros() }
            return propia.takeIf { it.posicionEnViaM < largo - EXTREMO_VIA_M }
        }

        private companion object {
            /** Una muestra proyectada a menos de esto del último punto de la vía ya está en su extremo. */
            const val EXTREMO_VIA_M = 0.5
        }
    }

    /** Muestra de la ruta a `k * PASO_M` metros con su rumbo; la comparte el extractor de avisos. */
    internal class Muestra(
        val punto: PuntoGeo,
        val rumboGrados: Double?,
    )

    internal fun muestrear(ruta: List<PuntoGeo>): List<Muestra> {
        if (ruta.isEmpty()) return emptyList()
        val plano = ProyeccionPlana.deTraza(ruta)
        val xs = DoubleArray(ruta.size) { plano.x(ruta[it]) }
        val ys = DoubleArray(ruta.size) { plano.y(ruta[it]) }
        val acumulada = DoubleArray(ruta.size)
        for (i in 1 until ruta.size) acumulada[i] = acumulada[i - 1] + hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
        val total = acumulada.last()
        val n = if (ruta.size < 2 || total <= 0.0) 0 else (total / PASO_M).toInt() + 1
        val px = DoubleArray(n)
        val py = DoubleArray(n)
        val puntos = ArrayList<PuntoGeo>(n)
        var tramo = 0
        for (k in 0 until n) {
            val s = k * PASO_M
            while (tramo < acumulada.size - 2 && acumulada[tramo + 1] < s) tramo++
            val largo = acumulada[tramo + 1] - acumulada[tramo]
            val t = if (largo <= 0.0) 0.0 else ((s - acumulada[tramo]) / largo).coerceIn(0.0, 1.0)
            px[k] = xs[tramo] + t * (xs[tramo + 1] - xs[tramo])
            py[k] = ys[tramo] + t * (ys[tramo + 1] - ys[tramo])
            val a = ruta[tramo]
            val b = ruta[tramo + 1]
            puntos.add(PuntoGeo(a.lat + t * (b.lat - a.lat), a.lon + t * (b.lon - a.lon)))
        }
        return List(n) { k -> Muestra(puntos[k], rumbo(px, py, k)) }
    }

    /** Rumbo (0 = norte, horario) entre la muestra anterior y la siguiente a [k]; null si solo hay una muestra. */
    private fun rumbo(
        px: DoubleArray,
        py: DoubleArray,
        k: Int,
    ): Double? {
        val a = maxOf(0, k - 1)
        val b = minOf(px.lastIndex, k + 1)
        if (a == b) return null
        return Rumbo.deVector(px[b] - px[a], py[b] - py[a])
    }

    private fun rellenar(crudas: DoubleArray): List<Double> {
        val n = crudas.size
        val antes = IntArray(n) { -1 }
        val despues = IntArray(n) { -1 }
        var ultima = -1
        for (k in 0 until n) {
            if (!crudas[k].isNaN()) ultima = k
            antes[k] = ultima
        }
        ultima = -1
        for (k in n - 1 downTo 0) {
            if (!crudas[k].isNaN()) ultima = k
            despues[k] = ultima
        }
        if (n == 0 || antes[n - 1] < 0) return emptyList()
        return List(n) { k ->
            val a = antes[k]
            val d = despues[k]
            when {
                a == d -> crudas[k]
                a < 0 -> crudas[d]
                d < 0 -> crudas[a]
                else -> crudas[a] + (crudas[d] - crudas[a]) * (k - a) / (d - a)
            }
        }
    }
}
