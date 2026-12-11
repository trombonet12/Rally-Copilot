package app.trombito.rallycopilot.data.vias

import app.trombito.rallycopilot.domain.vias.ProveedorExploracionVisual
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.ExploracionVisual
import javax.inject.Inject
import javax.inject.Singleton

/**
 * La [ExploracionVisual] de las vías de [FuenteVias] alrededor del punto: un solo objeto por conjunto de vías (región
 * o zona), que solo se rehace cuando [FuenteVias] entrega otras.
 */
@Singleton
class ProveedorExploracionVisualOsm
    @Inject
    constructor(
        private val vias: FuenteVias,
    ) : ProveedorExploracionVisual {
        @Volatile
        private var cache: Pair<DatosVias, ExploracionVisual>? = null

        override suspend fun cerca(punto: PuntoGeo): ExploracionVisual? =
            vias.datosParaSeguir(punto)?.let { datos ->
                cache?.takeIf { it.first === datos }?.second
                    ?: ExploracionVisual(datos.indice, datos.grafo).also { cache = datos to it }
            }
    }
