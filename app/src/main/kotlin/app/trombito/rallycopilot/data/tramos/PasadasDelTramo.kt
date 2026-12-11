package app.trombito.rallycopilot.data.tramos

import app.trombito.rallycopilot.data.db.TramosDao
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.domain.tramos.FuentePasadasCaos
import app.trombito.rallycopilot.domain.tramos.PasadasDeTramo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Consulta de solo lectura: todas las pasadas guardadas de un tramo, sin sus puntos (solo las marcas de tiempo). Una
 * pasada dañada o sin marcas suficientes se ignora; si hay más de [maximo] se quedan las más rápidas.
 */
@Singleton
class PasadasDelTramo
    @Inject
    constructor(
        private val dao: TramosDao,
        @DispatcherIo private val dispatcher: CoroutineDispatcher,
    ) : FuentePasadasCaos {
        override suspend fun de(
            tramoId: String,
            maximo: Int,
        ): PasadasDeTramo? =
            withContext(dispatcher) {
                val tramo = dao.tramo(tramoId)?.aTramo() ?: return@withContext null
                val cortes = tramo.cortesExactosM()
                val pasadas =
                    dao
                        .pasadas(tramoId)
                        .mapNotNull { it.aPasada(cortes) }
                        .filter { it.tiempos.size >= 2 }
                        .sortedBy { it.totalMs }
                        .take(maximo)
                if (pasadas.isEmpty()) null else PasadasDeTramo(tramo, pasadas)
            }
    }
