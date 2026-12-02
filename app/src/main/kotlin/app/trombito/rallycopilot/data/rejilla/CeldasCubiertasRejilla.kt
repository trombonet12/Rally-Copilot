package app.trombito.rallycopilot.data.rejilla

import app.trombito.rallycopilot.data.db.RejillaDao
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.domain.comunidad.CeldasCubiertas
import app.trombito.rallycopilot.domain.tramos.RepositorioTramos
import app.trombito.rallycopilot.motor.tramos.Tramo
import app.trombito.rallycopilot.motor.tramos.TramosEnCamino
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Qué celdas de la rejilla cubre un tramo guardado o un viaje, para pedir al grupo su clasificación.
 *
 * - [deTramo]: las celdas que la traza del tramo recorre completas (de su salida a su meta) y en su sentido
 *   ([TramosEnCamino] sobre las celdas como tramos); las que solo toca en parte no cuentan. El resultado se guarda por
 *   tramo mientras no cambie la rejilla ni la geometría del tramo (un tramo de vía puede crecer).
 * - [deViaje]: las celdas con pasada propia en ese viaje (las que [GuardadorCeldas] guardó al cerrarlo).
 *
 * Sin la rejilla descargada devuelve null en ambos casos.
 */
@Singleton
class CeldasCubiertasRejilla internal constructor(
    private val rejilla: FuenteRejilla,
    private val dao: RejillaDao,
    private val tramoDe: suspend (String) -> Tramo?,
    private val dispatcher: CoroutineDispatcher,
) : CeldasCubiertas {
    @Inject
    constructor(
        rejilla: FuenteRejilla,
        dao: RejillaDao,
        repositorio: RepositorioTramos,
        @DispatcherIo dispatcher: CoroutineDispatcher,
    ) : this(rejilla, dao, repositorio::tramo, dispatcher)

    private class Guardado(
        val longitudM: Double,
        val puntos: Int,
        val celdas: List<String>,
    )

    private val mutex = Mutex()
    private var versionRejilla: String? = null
    private var buscador: TramosEnCamino? = null
    private val porTramo = HashMap<String, Guardado>()

    override suspend fun deTramo(tramoId: String): List<String>? {
        val datos = rejilla.datos()
        val tramo = if (datos == null) null else tramoDe(tramoId)
        return when {
            datos == null -> {
                null
            }

            tramo == null -> {
                emptyList()
            }

            else -> {
                mutex.withLock {
                    if (versionRejilla != datos.version) {
                        versionRejilla = datos.version
                        buscador = null
                        porTramo.clear()
                    }
                    val guardado = porTramo[tramoId]
                    if (guardado != null && guardado.longitudM == tramo.longitudM &&
                        guardado.puntos == tramo.traza.size
                    ) {
                        guardado.celdas
                    } else {
                        val celdas = withContext(dispatcher) { calcular(datos, tramo) }
                        porTramo[tramoId] = Guardado(tramo.longitudM, tramo.traza.size, celdas)
                        celdas
                    }
                }
            }
        }
    }

    override suspend fun deViaje(recorridoId: Long): List<String>? {
        if (rejilla.datos() == null) return null
        return withContext(dispatcher) { dao.pasadasDeRecorrido(recorridoId).map { it.celdaId }.distinct() }
    }

    private fun calcular(
        datos: DatosRejilla,
        tramo: Tramo,
    ): List<String> {
        val encamino = buscador ?: TramosEnCamino(datos.celdas.map { it.comoTramo() }).also { buscador = it }
        return encamino
            .sobre(tramo.traza)
            .filter { it.empiezaEnSalida && it.acabaEnMeta }
            .map { it.tramoId }
            .distinct()
    }
}
