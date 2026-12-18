package app.trombito.rallycopilot.motor.ruta

import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.PuntoGeo

/** Traza de un viaje ya hecho: su [id] y los puntos GPS en orden (cuanto más densa, mejor se compara). */
data class TrazaViaje(
    val id: Long,
    val puntos: List<PuntoGeo>,
)

/**
 * El camino que Joan suele hacer a un destino: [viajes] guardados que lo siguen, la [traza] representativa (desde donde
 * se engancha al origen actual hasta el destino) y los [pasoPor] por los que forzar la ruta (3 a 6, en orden).
 */
data class CaminoHabitual(
    val viajes: Int,
    val traza: List<PuntoGeo>,
    val pasoPor: List<PuntoGeo>,
    /** Metros del tramo final común si solo es la aproximación ([AproximacionHabitual]); null si es el camino. */
    val aproximacionM: Double? = null,
)

/**
 * Lo que vio [RutaHabitual.analizar], para el registro de diagnóstico: las [trazas] recibidas, las [validas] (acaban
 * en el destino y se enganchan al origen), el [grupo] mayor que sigue un mismo camino y el [camino], si lo hay.
 */
data class AnalisisHabitual(
    val trazas: Int,
    val validas: Int,
    val grupo: Int,
    val camino: CaminoHabitual?,
)

/**
 * «Tu camino»: si hay al menos [MIN_VIAJES] viajes al mismo destino por un mismo camino, ese camino es el habitual.
 *
 * - Mismo destino: el final del viaje queda a como mucho [RADIO_DESTINO_M] del destino pedido.
 * - Origen: vale el viaje cuya traza pasa a menos de [RADIO_ORIGEN_M] del origen actual (se recorta desde el punto más
 *   cercano a él: el camino se engancha ahí) o, si no, el que empieza a como mucho [RADIO_SALIDA_M] de él (se toma
 *   entera y su primer punto es de paso: Valhalla une el hueco).
 * - Mismo camino: se muestrea cada traza cada [PASO_MUESTREO_M] y se cuentan los puntos de la más corta que quedan a
 *   [TOLERANCIA_M] o menos de la otra; con [FRACCION_COINCIDENCIA] o más, es el mismo camino. El grupo mayor no es el
 *   del primero que llega (voraz): se prueba cada traza como pivote y gana el pivote con más parecidas.
 * - Los puntos de paso ([PuntosDePaso]) van donde el camino se aparta de la ruta más rápida (si se da) o
 *   equiespaciados.
 * - Si ningún camino entero llega a [MIN_VIAJES], se prueba [AproximacionHabitual]: el tramo final común de al menos
 *   [AproximacionHabitual.MIN_M] metros, venga cada viaje de donde venga.
 */
object RutaHabitual {
    const val MIN_VIAJES = 3
    const val RADIO_DESTINO_M = 300.0
    const val RADIO_ORIGEN_M = 1_000.0

    /** Un viaje que no pasa cerca del origen vale si empieza a menos de esto (m) de él. */
    const val RADIO_SALIDA_M = 5_000.0
    const val PASO_MUESTREO_M = 200.0
    const val TOLERANCIA_M = 60.0
    const val FRACCION_COINCIDENCIA = 0.85
    const val MIN_PASO = 3
    const val MAX_PASO = 6

    /** Los viajes más recientes que se analizan (acota el coste: las comparaciones son cuadráticas). */
    const val MAX_VIAJES = 30

    /**
     * Un viaje recortado desde el origen: su línea original (para medir) y los puntos muestreados. [forzarInicio]: el
     * viaje empezaba lejos del origen y su primer punto debe ser de paso.
     */
    private class Tramo(
        val viaje: TrazaViaje,
        val linea: List<PuntoGeo>,
        val muestras: List<PuntoGeo>,
        val forzarInicio: Boolean = false,
    )

    /**
     * El camino habitual de [origen] a [destino] según los [viajes] (el más reciente primero: desempata los grupos
     * iguales), o null si ningún camino llega a [MIN_VIAJES]. [rapida] es la ruta más rápida, si se conoce.
     */
    fun buscar(
        viajes: List<TrazaViaje>,
        origen: PuntoGeo,
        destino: PuntoGeo,
        rapida: List<PuntoGeo>? = null,
    ): CaminoHabitual? = analizar(viajes, origen, destino, rapida).camino

    /** Como [buscar], pero con las cifras que sirven para el registro de diagnóstico (sin coordenadas). */
    fun analizar(
        viajes: List<TrazaViaje>,
        origen: PuntoGeo,
        destino: PuntoGeo,
        rapida: List<PuntoGeo>? = null,
    ): AnalisisHabitual {
        val recientes = viajes.take(MAX_VIAJES)
        val plano = ProyeccionPlana(origen)
        val tramos = recientes.mapNotNull { recortar(it, origen, destino, plano) }
        val mayor = mayorGrupo(tramos, plano)
        val camino =
            if (mayor.size >= MIN_VIAJES) {
                val central = representante(mayor, plano)
                val inicio = if (central.forzarInicio) listOf(central.muestras.first()) else emptyList()
                CaminoHabitual(mayor.size, central.linea, inicio + PuntosDePaso.de(central.muestras, rapida, plano))
            } else {
                AproximacionHabitual.buscar(recientes, origen, destino, rapida)
            }
        return AnalisisHabitual(recientes.size, tramos.size, mayor.size, camino)
    }

    /** Los puntos de [linea] a [paso] metros uno de otro (con el primero y el último), interpolados. */
    fun muestrear(
        linea: List<PuntoGeo>,
        paso: Double = PASO_MUESTREO_M,
    ): List<PuntoGeo> {
        if (linea.size < 2) return linea
        val salida = arrayListOf(linea.first())
        var proximo = paso
        var recorrido = 0.0
        for (i in 1 until linea.size) {
            val a = linea[i - 1]
            val b = linea[i]
            val tramo = a.distanciaA(b)
            while (tramo > 0.0 && recorrido + tramo >= proximo) {
                val f = (proximo - recorrido) / tramo
                salida += PuntoGeo(a.lat + (b.lat - a.lat) * f, a.lon + (b.lon - a.lon) * f)
                proximo += paso
            }
            recorrido += tramo
        }
        if (salida.last().distanciaA(linea.last()) > 1.0) salida += linea.last()
        return salida
    }

    private fun recortar(
        viaje: TrazaViaje,
        origen: PuntoGeo,
        destino: PuntoGeo,
        plano: ProyeccionPlana,
    ): Tramo? {
        val puntos = viaje.puntos
        val cercaDelOrigen = plano.distanciaAPolilinea(origen, puntos) <= RADIO_ORIGEN_M
        val valido =
            puntos.size >= 2 &&
                puntos.last().distanciaA(destino) <= RADIO_DESTINO_M &&
                (cercaDelOrigen || plano.distancia(origen, puntos.first()) <= RADIO_SALIDA_M)
        if (!valido) return null
        // Pasa cerca del origen: se engancha en su punto más cercano; si no, empezó cerca y se toma entero.
        val desde = if (cercaDelOrigen) puntos.indices.minBy { plano.distancia(origen, puntos[it]) } else 0
        val linea = puntos.subList(desde, puntos.size)
        return if (linea.size < 2) null else Tramo(viaje, linea, muestrear(linea), forzarInicio = !cercaDelOrigen)
    }

    /**
     * El mayor grupo de tramos parecidos: cada tramo es pivote y gana el de más parecidos (el primero si empatan).
     * «Parecidos» es simétrico, así que cada par se compara una sola vez, y un pivote se deja en cuanto ya no puede
     * superar al mejor (la comparación recorre muestras por puntos de la línea: es lo caro).
     */
    private fun mayorGrupo(
        tramos: List<Tramo>,
        plano: ProyeccionPlana,
    ): List<Tramo> {
        val n = tramos.size
        val comparados = HashMap<Int, Boolean>()
        val parecidos = { i: Int, j: Int ->
            i == j || comparados.getOrPut(minOf(i, j) * n + maxOf(i, j)) { mismoCamino(tramos[i], tramos[j], plano) }
        }
        var mejor = emptyList<Tramo>()
        for (i in tramos.indices) {
            val grupo = ArrayList<Tramo>()
            for (j in tramos.indices) {
                if (grupo.size + (n - j) <= mejor.size) break
                if (parecidos(i, j)) grupo += tramos[j]
            }
            if (grupo.size > mejor.size) mejor = grupo
        }
        return mejor
    }

    private fun mismoCamino(
        a: Tramo,
        b: Tramo,
        plano: ProyeccionPlana,
    ): Boolean {
        val (corta, larga) = if (a.muestras.size <= b.muestras.size) a to b else b to a
        return fraccionSobre(corta, larga, plano) >= FRACCION_COINCIDENCIA
    }

    /** Fracción de las muestras de [a] que quedan a [TOLERANCIA_M] o menos de la línea de [b]. */
    private fun fraccionSobre(
        a: Tramo,
        b: Tramo,
        plano: ProyeccionPlana,
    ): Double {
        val cerca = a.muestras.count { plano.distanciaAPolilinea(it, b.linea) <= TOLERANCIA_M }
        return cerca.toDouble() / a.muestras.size
    }

    /** El tramo que más se parece al resto del grupo (el primero si empatan, que es el más reciente). */
    private fun representante(
        grupo: List<Tramo>,
        plano: ProyeccionPlana,
    ): Tramo =
        grupo.maxByOrNull { t -> grupo.sumOf { otro -> if (otro === t) 0.0 else fraccionSobre(t, otro, plano) } }
            ?: grupo.first()
}
