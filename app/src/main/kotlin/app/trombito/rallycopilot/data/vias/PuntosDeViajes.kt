package app.trombito.rallycopilot.data.vias

import app.trombito.rallycopilot.data.recorridos.RepositorioRecorridos
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import java.util.concurrent.ConcurrentHashMap

/**
 * Puntos que bastan para saber qué zonas recorren unos viajes: cada viaje aligerado a un punto cada [pasoM] metros (y
 * el último). Con un margen de al menos [pasoM] metros cubren las mismas teselas de vías que la traza entera. Se
 * guardan por id mientras el viaje siga en la lista, para no releer sus puntos de la base de datos en cada cálculo.
 */
internal class PuntosDeViajes(
    private val recorridos: RepositorioRecorridos,
    private val pasoM: Double = PASO_M,
) {
    private val cache = ConcurrentHashMap<Long, List<PuntoGeo>>()

    /** Los puntos aligerados de todos los viajes de [ids]; olvida los de los viajes que ya no están. */
    suspend fun de(ids: List<Long>): List<PuntoGeo> {
        cache.keys.retainAll(ids.toSet())
        return ids.flatMap { id ->
            cache[id] ?: aligerar(recorridos.puntos(id).map { PuntoGeo(it.lat, it.lon) }).also { cache[id] = it }
        }
    }

    private fun aligerar(puntos: List<PuntoGeo>): List<PuntoGeo> {
        val resultado = ArrayList<PuntoGeo>()
        for (punto in puntos) {
            val ultimo = resultado.lastOrNull()
            if (ultimo == null || ultimo.distanciaA(punto) >= pasoM) resultado += punto
        }
        val cierre = puntos.lastOrNull()
        if (cierre != null && resultado.lastOrNull() != cierre) resultado += cierre
        return resultado
    }

    companion object {
        /** Paso entre puntos y margen mínimo con el que se piden las vías (m). */
        const val PASO_M = 300.0
    }
}

/**
 * Las vías con las que analizar los viajes [ids]: con una sola región instalada, todas ([FuenteVias.datos], como
 * siempre); con varias, solo las teselas que tocan esos viajes ([FuenteVias.datosRuta]), no todas las regiones en RAM.
 */
internal suspend fun FuenteVias.datosDeViajes(
    puntos: PuntosDeViajes,
    ids: List<Long>,
): DatosVias? = if (variasRegiones()) datosRuta(puntos.de(ids), PuntosDeViajes.PASO_M) else datos()
