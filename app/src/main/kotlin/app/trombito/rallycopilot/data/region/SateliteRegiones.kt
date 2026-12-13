package app.trombito.rallycopilot.data.region

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.await
import app.trombito.rallycopilot.data.datosmapa.ConfigDatosMapa
import app.trombito.rallycopilot.data.datosmapa.aDominio
import app.trombito.rallycopilot.data.db.AjustesMapasDao
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.domain.datos.AjustesMapas
import app.trombito.rallycopilot.motor.region.NivelSatelite
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Progreso de la descarga de satélite de una comunidad: teselas hechas y totales, y si espera red. */
data class ProgresoSatelite(
    val hechas: Int,
    val totales: Int,
    val esperando: Boolean,
)

/** Lo que consta del satélite de una comunidad: el nivel completo, lo que ocupa y la descarga en curso. */
data class EstadoSateliteRegion(
    val nivel: NivelSatelite = NivelSatelite.NINGUNO,
    val bytes: Long = 0L,
    val progreso: ProgresoSatelite? = null,
)

/**
 * El satélite de todas las comunidades y el espacio que queda para bajar más: lo que respeta el límite de Mapas
 * offline. [espacioDisponible] es lo menor entre el límite menos lo que ocupa la carpeta del mapa y el espacio libre.
 */
data class EstadoSatelite(
    val porRegion: Map<String, EstadoSateliteRegion> = emptyMap(),
    val espacioDisponible: Long = Long.MAX_VALUE,
)

/**
 * Satélite PNOA bajo demanda de las comunidades (no hay satélite publicado por región): un trabajo único por
 * comunidad (`satelite-region-<id>`) con [TrabajoSateliteRegion]. Pide WiFi (red sin tarifa) si «Solo con WiFi» de
 * Mapas offline está activado; si no, cualquier red (la pantalla pide confirmar antes de una descarga grande). Se puede
 * ampliar de general a detallado sin repetir teselas, y quitar.
 */
@Singleton
class SateliteRegiones
    @Inject
    constructor(
        private val workManager: WorkManager,
        private val config: ConfigDatosMapa,
        private val ajustesDao: AjustesMapasDao,
        @DispatcherIo private val dispatcher: CoroutineDispatcher,
    ) {
        private val carpeta: File get() = config.directorioMapa
        private val cambios = MutableStateFlow(0)

        /** El satélite instalado y en descarga de cada comunidad, más el espacio disponible. */
        val estado: Flow<EstadoSatelite> =
            combine(workManager.getWorkInfosByTagFlow(TrabajoSateliteRegion.ETIQUETA), cambios) { trabajos, _ ->
                trabajos
            }.map { trabajos -> construirEstado(trabajos) }.flowOn(dispatcher)

        /** Encola la descarga de [id] hasta [nivel]; si ya hay una en marcha la sustituye. */
        suspend fun pedir(
            id: String,
            nivel: NivelSatelite,
        ) {
            if (nivel == NivelSatelite.NINGUNO) return
            val soloWifi = (ajustesDao.ajustes()?.aDominio() ?: AjustesMapas()).soloWifi
            val peticion =
                OneTimeWorkRequestBuilder<TrabajoSateliteRegion>()
                    .setConstraints(
                        Constraints
                            .Builder()
                            .setRequiredNetworkType(if (soloWifi) NetworkType.UNMETERED else NetworkType.CONNECTED)
                            .build(),
                    ).setBackoffCriteria(BackoffPolicy.LINEAR, BACKOFF_MINUTOS, TimeUnit.MINUTES)
                    .setInputData(TrabajoSateliteRegion.datos(id, nivel))
                    .addTag(TrabajoSateliteRegion.ETIQUETA)
                    .addTag(TrabajoSateliteRegion.PREFIJO_ETIQUETA_ID + id)
                    .build()
            val nombre = TrabajoSateliteRegion.PREFIJO_NOMBRE + id
            workManager.enqueueUniqueWork(nombre, ExistingWorkPolicy.REPLACE, peticion)
        }

        /** Para la descarga de [id]; lo bajado se conserva y volver a pedirla reanuda. */
        fun cancelar(id: String) {
            workManager.cancelUniqueWork(TrabajoSateliteRegion.PREFIJO_NOMBRE + id)
        }

        /** Para la descarga de [id] y borra su satélite. */
        suspend fun quitar(id: String) {
            workManager.cancelUniqueWork(TrabajoSateliteRegion.PREFIJO_NOMBRE + id).await()
            withContext(dispatcher) { SateliteRegionArchivos.borrar(carpeta, id) }
            cambios.value++
        }

        private suspend fun construirEstado(trabajos: List<WorkInfo>): EstadoSatelite {
            val enCurso =
                trabajos
                    .filter { !it.state.isFinished }
                    .mapNotNull { info ->
                        val id = info.tags.firstOrNull { it.startsWith(TrabajoSateliteRegion.PREFIJO_ETIQUETA_ID) }
                        id?.removePrefix(TrabajoSateliteRegion.PREFIJO_ETIQUETA_ID)?.let { it to info }
                    }.toMap()
            val ids = SateliteRegionArchivos.instalados(carpeta).map { it.id }.toSet() + enCurso.keys
            val porRegion =
                ids.associateWith { id ->
                    EstadoSateliteRegion(
                        nivel = SateliteRegionArchivos.nivelInstalado(carpeta, id),
                        bytes = SateliteRegionArchivos.bytes(carpeta, id),
                        progreso = enCurso[id]?.aProgreso(),
                    )
                }
            return EstadoSatelite(porRegion, espacioDisponible())
        }

        /** Lo que cabe: el límite de Mapas offline menos lo que ocupa la carpeta del mapa, sin pasar de lo libre. */
        private suspend fun espacioDisponible(): Long {
            val limite = (ajustesDao.ajustes()?.aDominio() ?: AjustesMapas()).limiteBytes
            val usado = carpeta.listFiles { f -> f.isFile }.orEmpty().sumOf { it.length() }
            return minOf((limite - usado).coerceAtLeast(0L), config.bytesLibres())
        }

        private fun WorkInfo.aProgreso() =
            ProgresoSatelite(
                hechas = progress.getInt(TrabajoSateliteRegion.CLAVE_HECHAS, 0),
                totales = progress.getInt(TrabajoSateliteRegion.CLAVE_TOTALES, 0),
                esperando = state != WorkInfo.State.RUNNING,
            )

        private companion object {
            const val BACKOFF_MINUTOS = 15L
        }
    }
