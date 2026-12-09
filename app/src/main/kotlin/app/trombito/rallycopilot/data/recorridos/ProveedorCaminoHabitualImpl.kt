package app.trombito.rallycopilot.data.recorridos

import app.trombito.rallycopilot.di.DispatcherDefault
import app.trombito.rallycopilot.domain.ruta.ProveedorCaminoHabitual
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.CaminoHabitual
import app.trombito.rallycopilot.motor.ruta.RutaHabitual
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * «Tu camino» sobre los recorridos de Room: solo lee los que acaban cerca del destino
 * ([RepositorioRecorridos.trazasHacia]) y deja la comparación de trazas a [RutaHabitual] en [trabajo].
 */
@Singleton
class ProveedorCaminoHabitualImpl
    @Inject
    constructor(
        private val recorridos: RepositorioRecorridos,
        @DispatcherDefault private val trabajo: CoroutineDispatcher,
    ) : ProveedorCaminoHabitual {
        override suspend fun camino(
            origen: PuntoGeo,
            destino: PuntoGeo,
            rapida: List<PuntoGeo>?,
        ): CaminoHabitual? {
            val trazas = recorridos.trazasHacia(destino, RutaHabitual.RADIO_DESTINO_M)
            if (trazas.size < RutaHabitual.MIN_VIAJES) return null
            return withContext(trabajo) { RutaHabitual.buscar(trazas, origen, destino, rapida) }
        }
    }
