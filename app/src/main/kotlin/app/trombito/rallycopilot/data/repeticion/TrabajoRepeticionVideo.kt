package app.trombito.rallycopilot.data.repeticion

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkInfo
import androidx.work.WorkerParameters
import app.trombito.rallycopilot.domain.repeticion.GeneradorRepeticion
import app.trombito.rallycopilot.domain.repeticion.MotivoFalloRepeticion
import app.trombito.rallycopilot.domain.repeticion.ProgresoRepeticion
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.reflect.KClass

/**
 * Genera el vídeo de repetición como trabajo en primer plano (tipo `dataSync`, el que ya declara el manifiesto para
 * `SystemForegroundService`), así sigue con la pantalla apagada, en otra app o con la pantalla cerrada. Lleva una
 * notificación de progreso con «Cancelar» y, al acabar, otra de fin en su propio canal ([NotificacionesRepeticion]).
 * Los datos de entrada son un [PedidoRepeticion]; la salida, las rutas de los MP4 o el motivo del fallo
 * ([MapeoTrabajoRepeticion]).
 */
@HiltWorker
class TrabajoRepeticionVideo
    @AssistedInject
    constructor(
        @Assisted contexto: Context,
        @Assisted parametros: WorkerParameters,
        private val generador: GeneradorRepeticion,
    ) : CoroutineWorker(contexto, parametros) {
        private val notificaciones = NotificacionesRepeticion(contexto)
        private var ultimoAviso = 0L
        private var ultimaFase: KClass<out ProgresoRepeticion>? = null

        override suspend fun doWork(): Result {
            val pedido = PedidoRepeticion.deDatos(inputData)
            val cierre: ProgresoRepeticion =
                if (pedido == null) {
                    ProgresoRepeticion.Fallo(MotivoFalloRepeticion.DESCONOCIDO)
                } else {
                    generar(pedido)
                }
            PedidoRepeticion.borrarArchivo(inputData)
            return concluir(cierre)
        }

        override suspend fun getForegroundInfo(): ForegroundInfo =
            notificaciones.primerPlano(id, ProgresoRepeticion.Preparando)

        /**
         * Recoge el generador hasta su paso final. Si el trabajo se cancela (notificación, app o sistema) aborta el
         * generador, que borra los temporales, y relanza la cancelación.
         */
        @Suppress("TooGenericExceptionCaught") // un fallo imprevisto del render acaba en notificación, no en silencio
        private suspend fun generar(pedido: PedidoRepeticion): ProgresoRepeticion {
            var cierre: ProgresoRepeticion = ProgresoRepeticion.Fallo(MotivoFalloRepeticion.DESCONOCIDO)
            try {
                publicar(ProgresoRepeticion.Preparando)
                val pasos = generador.generar(pedido.idRecorrido, pedido.opciones, pedido.permitirDatosMoviles)
                pasos.collect { progreso ->
                    when (progreso) {
                        is ProgresoRepeticion.Terminado, is ProgresoRepeticion.Fallo -> cierre = progreso
                        else -> publicar(progreso)
                    }
                }
            } catch (e: CancellationException) {
                generador.cancelar()
                // Si lo paró el sistema (p. ej. tiempo máximo del servicio en primer plano) WorkManager lo reintenta
                // y necesita el pedido; si lo canceló la app o el usuario, ya no hace falta.
                if (!seReintentara()) PedidoRepeticion.borrarArchivo(inputData)
                throw e
            } catch (e: Exception) {
                Log.e(ETIQUETA_LOG, "La generación del vídeo falló de forma imprevista", e)
                generador.cancelar()
                cierre = ProgresoRepeticion.Fallo(MotivoFalloRepeticion.DESCONOCIDO)
            }
            return cierre
        }

        /**
         * Con API 31+ se distingue quién lo paró; antes no se puede saber y se conserva el pedido (un archivo pequeño,
         * que se borra al terminar la siguiente ejecución) para no perder el trabajo si lo paró el sistema.
         */
        private fun seReintentara(): Boolean =
            isStopped &&
                (
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                        (
                            stopReason != WorkInfo.STOP_REASON_CANCELLED_BY_APP &&
                                stopReason != WorkInfo.STOP_REASON_NOT_STOPPED
                        )
                )

        private fun concluir(cierre: ProgresoRepeticion): Result =
            if (cierre is ProgresoRepeticion.Terminado) {
                notificaciones.avisarListo(cierre.rutas.size)
                Result.success(MapeoTrabajoRepeticion.salidaExito(cierre.rutas))
            } else {
                val motivo = (cierre as? ProgresoRepeticion.Fallo)?.motivo ?: MotivoFalloRepeticion.DESCONOCIDO
                notificaciones.avisarError(motivo)
                Result.failure(MapeoTrabajoRepeticion.salidaFallo(motivo))
            }

        /** Publica el progreso y la notificación como mucho cada 500 ms (siempre al cambiar de fase). */
        private suspend fun publicar(progreso: ProgresoRepeticion) {
            val ahora = System.currentTimeMillis()
            val fase = progreso::class
            if (fase == ultimaFase && ahora - ultimoAviso < INTERVALO_AVISO_MS) return
            ultimoAviso = ahora
            ultimaFase = fase
            setProgress(MapeoTrabajoRepeticion.progresoADatos(progreso))
            try {
                setForeground(notificaciones.primerPlano(id, progreso))
            } catch (_: IllegalStateException) {
                // Android 12+ no deja pasar a primer plano desde segundo plano: el vídeo sigue sin notificación.
            } catch (_: SecurityException) {
                // Sin permiso para el tipo de servicio en primer plano: igual, el vídeo sigue.
            }
        }

        companion object {
            private const val ETIQUETA_LOG = "TrabajoRepeticionVideo"
            private const val INTERVALO_AVISO_MS = 500L
        }
    }
