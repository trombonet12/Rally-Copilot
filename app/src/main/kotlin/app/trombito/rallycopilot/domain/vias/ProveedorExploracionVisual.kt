package app.trombito.rallycopilot.domain.vias

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.ExploracionVisual

/** Da la [ExploracionVisual] (la animación «buscando camino») de las vías de alrededor de un punto. */
fun interface ProveedorExploracionVisual {
    /** Null si no hay vías instaladas. Un mismo objeto mientras las vías no cambien (puede llamarse a menudo). */
    suspend fun cerca(punto: PuntoGeo): ExploracionVisual?

    /**
     * La exploración con las vías del pasillo de la [ruta] ya calculada (con varias regiones, solo las teselas que
     * toca, no solo las de alrededor del origen). Por defecto, las de alrededor de su primer punto.
     */
    suspend fun delPasillo(ruta: List<PuntoGeo>): ExploracionVisual? = ruta.firstOrNull()?.let { cerca(it) }
}
