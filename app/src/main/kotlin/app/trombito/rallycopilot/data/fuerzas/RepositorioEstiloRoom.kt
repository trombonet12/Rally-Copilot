package app.trombito.rallycopilot.data.fuerzas

import app.trombito.rallycopilot.data.db.EstiloDao
import app.trombito.rallycopilot.domain.fuerzas.EstiloConduccion
import app.trombito.rallycopilot.domain.fuerzas.RepositorioEstilo
import app.trombito.rallycopilot.motor.fuerzas.ResumenEstilo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Estilo de conducción en Room (`estilo_recorrido`, una fila por recorrido). [total] suma todos los viajes con
 * [ResumenEstilo.combinar] (eventos y tiempos sumados, máximos de todos, suavidad ponderada por distancia); un viaje
 * borrado deja de contar (la fila cae en cascada con su recorrido).
 */
@Singleton
class RepositorioEstiloRoom
    @Inject
    constructor(
        private val dao: EstiloDao,
    ) : RepositorioEstilo {
        override fun total(): Flow<EstiloConduccion?> =
            dao.observarTodos().map { filas -> ResumenEstilo.combinar(filas.map { it.aResumen() })?.aDominio() }

        override fun delViaje(idRecorrido: Long): Flow<EstiloConduccion?> =
            dao.observar(idRecorrido).map { it?.aResumen()?.aDominio() }

        /** Guarda (o reemplaza) el estilo del recorrido terminado [idRecorrido]. */
        suspend fun guardar(
            idRecorrido: Long,
            resumen: ResumenEstilo,
        ) {
            dao.guardar(resumen.aEntidad(idRecorrido))
        }
    }
