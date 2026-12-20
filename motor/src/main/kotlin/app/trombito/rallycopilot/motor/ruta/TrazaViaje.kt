package app.trombito.rallycopilot.motor.ruta

import app.trombito.rallycopilot.motor.geo.PuntoGeo

/** Traza de un viaje ya hecho: su [id] y los puntos GPS en orden (cuanto más densa, mejor se compara). */
data class TrazaViaje(
    val id: Long,
    val puntos: List<PuntoGeo>,
)
