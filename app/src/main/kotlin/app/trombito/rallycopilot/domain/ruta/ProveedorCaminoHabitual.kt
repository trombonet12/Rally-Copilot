package app.trombito.rallycopilot.domain.ruta

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.CaminoHabitual

/**
 * De dónde sale «Tu camino»: el camino que Joan suele hacer hacia un destino según los recorridos guardados
 * ([app.trombito.rallycopilot.motor.ruta.RutaHabitual]).
 */
interface ProveedorCaminoHabitual {
    /**
     * El camino habitual de [origen] a [destino], o null si no hay (menos de 3 viajes por el mismo camino, o ninguno
     * pasa cerca del origen). [rapida] es la ruta más rápida, si se conoce: los puntos de paso se ponen donde el
     * camino se aparta de ella. Lee la base de datos: puede tardar.
     */
    suspend fun camino(
        origen: PuntoGeo,
        destino: PuntoGeo,
        rapida: List<PuntoGeo>? = null,
    ): CaminoHabitual?
}

/** Sin recorridos guardados: nunca hay camino habitual. */
object SinCaminoHabitual : ProveedorCaminoHabitual {
    override suspend fun camino(
        origen: PuntoGeo,
        destino: PuntoGeo,
        rapida: List<PuntoGeo>?,
    ): CaminoHabitual? = null
}
