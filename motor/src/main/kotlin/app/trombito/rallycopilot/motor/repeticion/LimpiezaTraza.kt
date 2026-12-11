package app.trombito.rallycopilot.motor.repeticion

import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.distanciaASegmento
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Paso (m) de arco al que se remuestrea la traza. */
internal const val PASO_RUTA_M = 5.0

/** Sigma (m) del suavizado gaussiano de la posición. */
internal const val SIGMA_POSICION_M = 15.0

/** Margen (m) entre el borde de una zona privada y el primer punto del vídeo: ahí cabe la huella del despegue. */
internal const val MARGEN_ZONA_PRIVADA_M = 300.0

/** Longitud mínima (m) de ruta para que haya vídeo. */
internal const val RUTA_MINIMA_M = 50.0

/** Por debajo de esta velocidad (m/s) el punto es una parada y se descarta. */
internal const val VELOCIDAD_PARADA_MS = 1.0

/** Un punto a menos de esta distancia (m) del último conservado es ruido de GPS y se descarta. */
private const val SEPARACION_RUIDO_M = 3.0
private const val LAT_MAX = 90.0
private const val LON_MAX = 180.0

/** Muestras crudas ya proyectadas: coordenadas planas, instante y velocidad (NaN si no se conoce). */
private class Crudo(
    val x: DoubleArray,
    val y: DoubleArray,
    val t: DoubleArray,
    val v: DoubleArray,
) {
    val size: Int get() = x.size

    fun seleccion(indices: List<Int>): Crudo =
        Crudo(
            DoubleArray(indices.size) { x[indices[it]] },
            DoubleArray(indices.size) { y[indices[it]] },
            DoubleArray(indices.size) { t[indices[it]] },
            DoubleArray(indices.size) { v[indices[it]] },
        )

    /** Longitud de arco acumulada hasta cada muestra. */
    fun arcos(): DoubleArray {
        val a = DoubleArray(size)
        for (i in 1 until size) a[i] = a[i - 1] + hypot(x[i] - x[i - 1], y[i] - y[i - 1])
        return a
    }
}

/** Círculo de corte de una zona privada en coordenadas planas: centro desplazado y radio ampliado. */
private class CirculoCorte(
    val x: Double,
    val y: Double,
    val radio: Double,
)

/** Ruta limpia y los metros de traza que se perdieron por las zonas privadas (0 si ninguna zona la partió). */
internal class TrazaLimpia(
    val ruta: RutaLimpia,
    val omitidoPorZonasM: Double,
)

/**
 * Paso 1 de § 2.5: limpieza de la traza.
 *
 * Quita las paradas (v < 1 m/s) y el ruido de GPS (puntos a menos de 3 m del anterior), recorta el principio y el final
 * (medidos sobre la traza sin paradas), quita todo punto dentro del círculo de corte de una zona privada y todo
 * segmento
 * que lo cruce, y se queda con el trozo continuo más largo; lo que se pierde por las zonas se mide en
 * [TrazaLimpia.omitidoPorZonasM]. Después remuestrea a 5 m de arco, suaviza la posición con un gaussiano (σ ≈ 15 m, con
 * los extremos fijos) y vuelve a remuestrear. El origen de la proyección final es el primer punto de la ruta limpia,
 * nunca un punto recortado o privado.
 */
internal object LimpiezaTraza {
    /** La ruta limpia, o null si no queda un trozo de al menos [RUTA_MINIMA_M] metros. */
    fun limpiar(
        puntos: List<PuntoViaje>,
        opciones: OpcionesRepeticion,
    ): TrazaLimpia? {
        val validos =
            puntos
                .filter { it.lat in -LAT_MAX..LAT_MAX && it.lon in -LON_MAX..LON_MAX }
                .sortedBy { it.tiempoMs }
        if (validos.size < 2) return null
        val latReferencia = validos.sumOf { it.lat } / validos.size
        val proyeccion = ProyeccionPlana(PuntoGeo(validos.first().lat, validos.first().lon), latReferencia)
        val crudo = sinParadas(proyectar(validos, proyeccion))
        val arcos = crudo.arcos()
        val circulos = circulosDeCorte(opciones.zonasPrivadas, proyeccion)
        val dentro = BooleanArray(crudo.size) { puntoValido(crudo, arcos, it, opciones, circulos) }
        val trozo = trozoMasLargo(crudo, dentro, circulos)
        return construir(crudo, trozo, perdida(arcos, opciones, trozo), Pair(proyeccion, latReferencia))
    }

    private fun construir(
        crudo: Crudo,
        trozo: IntRange,
        omitido: Double,
        original: Pair<ProyeccionPlana, Double>,
    ): TrazaLimpia? {
        val primero = if (trozo.last > trozo.first) remuestrear(crudo.seleccion(trozo.toList())) else null
        val segundo =
            primero?.let {
                remuestrear(
                    Crudo(
                        Filtros.gaussiano(it.x, SIGMA_POSICION_M / PASO_RUTA_M, extremosFijos = true),
                        Filtros.gaussiano(it.y, SIGMA_POSICION_M / PASO_RUTA_M, extremosFijos = true),
                        it.t,
                        it.v,
                    ),
                )
            }
        return segundo?.let { TrazaLimpia(rutaFinal(it, original.first, original.second), omitido) }
    }

    /** Pasa a una proyección con origen en el primer punto de la ruta limpia (misma escala que la original). */
    private fun rutaFinal(
        c: Crudo,
        original: ProyeccionPlana,
        latReferencia: Double,
    ): RutaLimpia {
        val inicio = original.aPunto(c.x[0], c.y[0])
        val proyeccion = ProyeccionPlana(PuntoGeo(inicio.lat, inicio.lon), latReferencia)
        val x0 = c.x[0]
        val y0 = c.y[0]
        return RutaLimpia(
            proyeccion,
            DoubleArray(c.size) { c.x[it] - x0 },
            DoubleArray(c.size) { c.y[it] - y0 },
            c.t,
            DoubleArray(c.size) { c.v[it].takeIf(Double::isFinite) ?: 0.0 },
        )
    }

    private fun proyectar(
        validos: List<PuntoViaje>,
        proyeccion: ProyeccionPlana,
    ): Crudo =
        Crudo(
            DoubleArray(validos.size) { proyeccion.xDeLon(validos[it].lon) },
            DoubleArray(validos.size) { proyeccion.yDeLat(validos[it].lat) },
            DoubleArray(validos.size) { validos[it].tiempoMs.toDouble() },
            DoubleArray(validos.size) { validos[it].velocidadMs.takeIf(Double::isFinite) ?: Double.NaN },
        )

    /**
     * Descarta las paradas (v < 1 m/s; una velocidad desconocida no cuenta como parada) y los puntos pegados al último
     * conservado. Si así quedaran menos de dos puntos (la traza no trae velocidades) se deja tal cual.
     */
    private fun sinParadas(c: Crudo): Crudo {
        val conservados = mutableListOf<Int>()
        for (i in 0 until c.size) {
            val ultimo = conservados.lastOrNull()
            val rapido = c.v[i].isNaN() || c.v[i] >= VELOCIDAD_PARADA_MS
            val separado = ultimo == null || hypot(c.x[i] - c.x[ultimo], c.y[i] - c.y[ultimo]) >= SEPARACION_RUIDO_M
            if (rapido && separado) conservados += i
        }
        return if (conservados.size >= 2) c.seleccion(conservados) else c
    }

    private fun circulosDeCorte(
        zonas: List<ZonaPrivada>,
        proyeccion: ProyeccionPlana,
    ): List<CirculoCorte> =
        zonas.map {
            CirculoCorte(
                proyeccion.xDeLon(it.lon) + it.desfaseEsteM,
                proyeccion.yDeLat(it.lat) + it.desfaseNorteM,
                it.radioM + it.desfaseM + MARGEN_ZONA_PRIVADA_M,
            )
        }

    private fun puntoValido(
        c: Crudo,
        arcos: DoubleArray,
        i: Int,
        opciones: OpcionesRepeticion,
        circulos: List<CirculoCorte>,
    ): Boolean =
        arcos[i] >= opciones.recorteInicioM &&
            arcos[i] <= arcos.last() - opciones.recorteFinM &&
            circulos.none { hypot(c.x[i] - it.x, c.y[i] - it.y) <= it.radio }

    /** Rango de índices del trozo continuo válido con más longitud de arco (el primero si empatan). */
    private fun trozoMasLargo(
        c: Crudo,
        valido: BooleanArray,
        circulos: List<CirculoCorte>,
    ): IntRange {
        var mejor = IntRange.EMPTY
        var mejorLargo = -1.0
        var i = 0
        while (i < valido.size) {
            var j = i
            var largo = 0.0
            while (valido[i] && sigueElTrozo(c, valido, j, circulos)) {
                largo += hypot(c.x[j + 1] - c.x[j], c.y[j + 1] - c.y[j])
                j++
            }
            if (valido[i] && largo > mejorLargo) {
                mejorLargo = largo
                mejor = i..j
            }
            i = j + 1
        }
        return mejor
    }

    /** Metros de la traza recortada (del primer al último punto que pasa el recorte) que no están en el trozo. */
    private fun perdida(
        arcos: DoubleArray,
        opciones: OpcionesRepeticion,
        trozo: IntRange,
    ): Double {
        val fin = arcos.last() - opciones.recorteFinM
        val pasan = arcos.indices.filter { arcos[it] >= opciones.recorteInicioM && arcos[it] <= fin }
        return if (trozo.isEmpty() || pasan.isEmpty()) {
            0.0
        } else {
            maxOf(0.0, arcos[pasan.last()] - arcos[pasan.first()] - (arcos[trozo.last] - arcos[trozo.first]))
        }
    }

    /** Remuestrea a paso uniforme por longitud de arco; null si la polilínea mide menos de [RUTA_MINIMA_M]. */
    private fun remuestrear(c: Crudo): Crudo? {
        val m = c.size
        val acumulado = c.arcos()
        val largo = acumulado[m - 1]
        val tramos = maxOf(1, (largo / PASO_RUTA_M).roundToInt())
        val vacio = { DoubleArray(tramos + 1) }
        val salida = Crudo(vacio(), vacio(), vacio(), vacio())
        var k = 0
        for (j in 0..tramos) {
            val u = largo * j / tramos
            while (k < m - 2 && acumulado[k + 1] < u) k++
            val largoSegmento = acumulado[k + 1] - acumulado[k]
            val f = if (largoSegmento > 0.0) ((u - acumulado[k]) / largoSegmento).coerceIn(0.0, 1.0) else 0.0
            salida.x[j] = c.x[k] + (c.x[k + 1] - c.x[k]) * f
            salida.y[j] = c.y[k] + (c.y[k + 1] - c.y[k]) * f
            salida.t[j] = c.t[k] + (c.t[k + 1] - c.t[k]) * f
            salida.v[j] = mezclaVelocidad(c.v[k], c.v[k + 1], f)
        }
        return salida.takeIf { largo >= RUTA_MINIMA_M }
    }
}

/** ¿Cruza el segmento [i], [i]+1 algún círculo de corte? (un salto de GPS puede cruzar una zona sin pisarla). */
private fun cruzaZona(
    c: Crudo,
    i: Int,
    circulos: List<CirculoCorte>,
): Boolean = circulos.any { distanciaASegmento(it.x, it.y, c.x[i], c.y[i], c.x[i + 1], c.y[i + 1]) <= it.radio }

private fun mezclaVelocidad(
    a: Double,
    b: Double,
    f: Double,
): Double =
    when {
        a.isNaN() -> b
        b.isNaN() -> a
        else -> a + (b - a) * f
    }

/** ¿Sigue el trozo continuo del punto [j] al siguiente? (existe, es válido y el segmento no cruza una zona). */
private fun sigueElTrozo(
    c: Crudo,
    valido: BooleanArray,
    j: Int,
    circulos: List<CirculoCorte>,
): Boolean = j + 1 < valido.size && valido[j + 1] && !cruzaZona(c, j, circulos)
