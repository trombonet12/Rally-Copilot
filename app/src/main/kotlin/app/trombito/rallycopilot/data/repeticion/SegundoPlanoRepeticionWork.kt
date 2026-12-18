package app.trombito.rallycopilot.data.repeticion

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import app.trombito.rallycopilot.domain.repeticion.EstadoTrabajoRepeticion
import app.trombito.rallycopilot.domain.repeticion.SegundoPlanoRepeticion
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * La generación del vídeo con WorkManager: un trabajo único `repeticion-video-<id>` por recorrido, acelerado
 * (expedited, en primer plano), sin restricciones de red (el generador decide con la red que haya). El pedido
 * ([PedidoRepeticion]) viaja serializado, y en `filesDir/repeticion-pedidos/` si no cabe en los datos del trabajo.
 */
@Singleton
class SegundoPlanoRepeticionWork
    @Inject
    constructor(
        @ApplicationContext private val contexto: Context,
        private val workManager: WorkManager,
    ) : SegundoPlanoRepeticion {
        override fun lanzar(
            idRecorrido: Long,
            opciones: OpcionesRepeticion,
            permitirDatosMoviles: Boolean,
        ) {
            val directorio = File(contexto.filesDir, DIRECTORIO_PEDIDOS)
            PedidoRepeticion.limpiarAntiguos(directorio, System.currentTimeMillis(), ANTIGUEDAD_HUERFANOS_MS)
            val datos = PedidoRepeticion(idRecorrido, opciones, permitirDatosMoviles).aDatos(directorio)
            val peticion =
                OneTimeWorkRequestBuilder<TrabajoRepeticionVideo>()
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .setInputData(datos)
                    .build()
            // KEEP: si ya hay uno en cola o en marcha para este recorrido, no hace nada (uno por recorrido).
            workManager.enqueueUniqueWork(nombreTrabajo(idRecorrido), ExistingWorkPolicy.KEEP, peticion)
        }

        override fun cancelar(idRecorrido: Long) {
            workManager.cancelUniqueWork(nombreTrabajo(idRecorrido))
        }

        override fun observar(idRecorrido: Long): Flow<EstadoTrabajoRepeticion> =
            workManager
                .getWorkInfosForUniqueWorkFlow(nombreTrabajo(idRecorrido))
                .map { trabajos -> MapeoTrabajoRepeticion.estadoDe(trabajos) }
                .distinctUntilChanged()

        companion object {
            private const val DIRECTORIO_PEDIDOS = "repeticion-pedidos"
            private const val ANTIGUEDAD_HUERFANOS_MS = 24L * 60 * 60 * 1000

            /** Nombre del trabajo único del recorrido [idRecorrido]. */
            fun nombreTrabajo(idRecorrido: Long): String = "repeticion-video-$idRecorrido"
        }
    }
