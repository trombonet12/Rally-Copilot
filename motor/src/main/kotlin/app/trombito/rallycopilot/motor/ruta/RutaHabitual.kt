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
)

/**
 * «Tu camino»: si hay al menos [MIN_VIAJES] viajes al mismo destino por un mismo camino, ese camino es el habitual.
 *
 * - Mismo destino: el final del viaje queda a como mucho [RADIO_DESTINO_M] del destino pedido.
 * - Solo valen los viajes cuya traza pasa a menos de [RADIO_ORIGEN_M] del origen actual; se recortan desde el punto más
 *   cercano a él (el camino se engancha ahí).
 * - Mismo camino: se muestrea cada traza cada [PASO_MUESTREO_M] y se cuentan los puntos de la más corta que quedan a
 *   [TOLERANCIA_M] o menos de la otra; con [FRACCION_COINCIDENCIA] o más, es el mismo camino.
 * - Los puntos de paso ([PuntosDePaso]) van donde el camino se aparta de la ruta más rápida (si se da) o
 *   equiespaciados.
 */
object RutaHabitual {
    const val MIN_VIAJES = 3
    const val RADIO_DESTINO_M = 300.0
    const val RADIO_ORIGEN_M = 1_000.0
    const val PASO_MUESTREO_M = 200.0
    const val TOLERANCIA_M = 60.0
    const val FRACCION_COINCIDENCIA = 0.85
    const val MIN_PASO = 3
    const val MAX_PASO = 6

    /** Un viaje recortado desde el origen: su línea original (para medir) y los puntos muestreados. */
    private class Tramo(
        val viaje: TrazaViaje,
        val linea: List<PuntoGeo>,
        val muestras: List<PuntoGeo>,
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
    ): CaminoHabitual? {
        val plano = ProyeccionPlana(origen)
        val tramos = viajes.mapNotNull { recortar(it, origen, destino, plano) }
        val mayor = agrupar(tramos, plano).maxByOrNull { it.size }?.takeIf { it.size >= MIN_VIAJES } ?: return null
        val central = representante(mayor, plano)
        return CaminoHabitual(mayor.size, central.linea, PuntosDePaso.de(central.muestras, rapida, plano))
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
        val valido =
            puntos.size >= 2 &&
                puntos.last().distanciaA(destino) <= RADIO_DESTINO_M &&
                plano.distanciaAPolilinea(origen, puntos) <= RADIO_ORIGEN_M
        if (!valido) return null
        val desde = puntos.indices.minBy { plano.distancia(origen, puntos[it]) }
        val linea = puntos.subList(desde, puntos.size)
        return if (linea.size < 2) null else Tramo(viaje, linea, muestrear(linea))
    }

    /** Agrupa los tramos que siguen el mismo camino que el primero de cada grupo (el orden de entrada se respeta). */
    private fun agrupar(
        tramos: List<Tramo>,
        plano: ProyeccionPlana,
    ): List<List<Tramo>> {
        val grupos = ArrayList<MutableList<Tramo>>()
        for (tramo in tramos) {
            val grupo = grupos.firstOrNull { mismoCamino(it.first(), tramo, plano) }
            if (grupo != null) grupo += tramo else grupos += mutableListOf(tramo)
        }
        return grupos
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
