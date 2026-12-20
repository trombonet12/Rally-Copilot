package app.trombito.rallycopilot.domain.ruta

import app.trombito.rallycopilot.motor.geo.PuntoGeo

/**
 * Las trazas de los recorridos recientes que pasan cerca de un punto: de ahí sale el camino que Joan suele seguir en
 * conducción libre (el «camino probable» de la animación del mapa).
 */
fun interface ProveedorTrazasHabituales {
    /** Trazas (puntos en orden de marcha) de los recorridos recientes que pasan a ~1 km de [punto]; vacío si no hay. */
    suspend fun cerca(punto: PuntoGeo): List<List<PuntoGeo>>
}
