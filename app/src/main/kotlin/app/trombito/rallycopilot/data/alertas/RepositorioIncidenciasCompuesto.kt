package app.trombito.rallycopilot.data.alertas

import app.trombito.rallycopilot.domain.alertas.EstadoFuenteIncidencias
import app.trombito.rallycopilot.domain.alertas.IncidenciasVigentes
import app.trombito.rallycopilot.domain.alertas.RepositorioIncidencias
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex

/** Una fuente de incidencias con su repositorio y el aviso de si toca pedirla ahora (según las regiones instaladas). */
internal class FuenteActivable(
    val fuente: FuenteIncidencias,
    val repositorio: RepositorioIncidencias,
    val activa: () -> Boolean,
)

/**
 * Las incidencias de todas las fuentes activas juntas. En cada [refrescar] pide en paralelo las fuentes que hoy
 * corresponden (la DGT siempre; el SCT con `es-ct` instalada; Trafikoa con `es-pv`), cada una con su caché, su
 * intervalo y su error: que falle una no toca a las demás. Las que dejan de estar activas desaparecen del resultado.
 * [IncidenciasVigentes.obtenidasEn] es la antigüedad de la copia más vieja y [IncidenciasVigentes.fuentes] el detalle.
 */
class RepositorioIncidenciasCompuesto internal constructor(
    private val fuentes: List<FuenteActivable>,
) : RepositorioIncidencias {
    private val estado = MutableStateFlow(IncidenciasVigentes())
    override val incidencias: StateFlow<IncidenciasVigentes> = estado.asStateFlow()

    private val ocupado = Mutex()

    override suspend fun refrescar() {
        if (!ocupado.tryLock()) return
        val activas = fuentes.filter { it.activa() }
        try {
            coroutineScope { activas.map { async { it.repositorio.refrescar() } }.awaitAll() }
        } finally {
            publicar(activas)
            ocupado.unlock()
        }
    }

    private fun publicar(activas: List<FuenteActivable>) {
        val estados = activas.map { it.fuente to it.repositorio.incidencias.value }
        estado.value =
            IncidenciasVigentes(
                incidencias = estados.flatMap { (_, vigentes) -> vigentes.incidencias },
                obtenidasEn = estados.mapNotNull { (_, vigentes) -> vigentes.obtenidasEn }.minOrNull(),
                errorUltimo = estados.firstNotNullOfOrNull { (_, vigentes) -> vigentes.errorUltimo },
                fuentes =
                    estados.map { (fuente, vigentes) ->
                        EstadoFuenteIncidencias(fuente.nombre, vigentes.obtenidasEn, vigentes.errorUltimo)
                    },
            )
    }
}
