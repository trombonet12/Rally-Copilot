package app.trombito.rallycopilot.data.escucha

import app.trombito.rallycopilot.domain.escucha.EdicionPendiente
import app.trombito.rallycopilot.domain.escucha.EdicionSinTramo
import app.trombito.rallycopilot.domain.escucha.RepositorioEdiciones
import app.trombito.rallycopilot.motor.edicion.NotasEditadas
import app.trombito.rallycopilot.motor.tramos.Tramo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map

/** Recoge lo que se publica; el resto del repositorio no hace nada. */
class EdicionesFalsas : RepositorioEdiciones {
    val publicadas = mutableListOf<EdicionPendiente>()
    private val visibles = MutableStateFlow<List<NotasEditadas>>(emptyList())
    val guardadas: List<NotasEditadas> get() = visibles.value
    val sinTramo = mutableListOf<EdicionSinTramo>()

    override suspend fun publicar(edicion: EdicionPendiente) {
        publicadas += edicion
    }

    override suspend fun guardar(edicion: NotasEditadas) {
        visibles.value = visibles.value + edicion
    }

    override suspend fun guardarSinTramo(edicion: EdicionSinTramo) {
        sinTramo += edicion
    }

    override fun observarDeTramo(tramoId: String): Flow<List<NotasEditadas>> =
        visibles.map { l -> l.filter { it.tramoId == tramoId } }

    override fun observarPendientes(): Flow<List<EdicionSinTramo>> = emptyFlow()

    override suspend fun borrarDeTramo(tramoId: String) {
        visibles.value = visibles.value.filterNot { it.tramoId == tramoId }
    }

    // Como el DAO: la de mayor marca de tiempo del tramo (a igualdad, la guardada más tarde).
    override suspend fun borrarUltimaDeTramo(tramoId: String): Boolean {
        val ultima =
            visibles.value
                .withIndex()
                .filter { it.value.tramoId == tramoId }
                .maxWithOrNull(compareBy({ it.value.marcaTiempoMs }, { it.index }))
                ?: return false
        visibles.value = visibles.value.filterIndexed { i, _ -> i != ultima.index }
        return true
    }

    override suspend fun borrarUltimaSinTramo(): Boolean {
        val ultima =
            sinTramo.withIndex().maxWithOrNull(compareBy({ it.value.marcaTiempoMs }, { it.index })) ?: return false
        sinTramo.removeAt(ultima.index)
        return true
    }

    /** Los tramos a los que se pidió anclar las pendientes (null = descartarlas). */
    val anclajes = mutableListOf<String?>()

    override suspend fun anclarPendientes(tramo: Tramo?) {
        anclajes += tramo?.id
    }
}
