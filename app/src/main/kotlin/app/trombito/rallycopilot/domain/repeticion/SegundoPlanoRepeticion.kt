package app.trombito.rallycopilot.domain.repeticion

import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import kotlinx.coroutines.flow.Flow

/** Estado de la generación de un vídeo de repetición que corre fuera de la pantalla (servicio en primer plano). */
sealed interface EstadoTrabajoRepeticion {
    /** No hay ninguna generación en curso ni en cola para el recorrido. */
    data object Inactivo : EstadoTrabajoRepeticion

    /** Generando (o en cola) con el último [progreso] conocido. */
    data class EnCurso(
        val progreso: ProgresoRepeticion,
    ) : EstadoTrabajoRepeticion

    /** Acabó bien: rutas absolutas de los MP4. */
    data class Terminado(
        val rutas: List<String>,
    ) : EstadoTrabajoRepeticion

    /** No se pudo generar. */
    data class Fallido(
        val motivo: MotivoFalloRepeticion,
    ) : EstadoTrabajoRepeticion

    /** El usuario lo canceló (pantalla o notificación). */
    data object Cancelado : EstadoTrabajoRepeticion
}

/**
 * Lanza la generación de la repetición como trabajo en primer plano (con notificación de progreso y de fin) para que
 * siga con la pantalla apagada, en otra app o con la pantalla cerrada. Un solo trabajo por recorrido: lanzar otra vez
 * mientras corre no hace nada. La pantalla solo observa; salir de ella NO cancela.
 */
interface SegundoPlanoRepeticion {
    /** Encola la generación del recorrido [idRecorrido]; las [opciones] sobreviven a la muerte del proceso. */
    fun lanzar(
        idRecorrido: Long,
        opciones: OpcionesRepeticion,
        permitirDatosMoviles: Boolean,
    )

    /** Cancela la generación del recorrido (el generador borra los temporales). */
    fun cancelar(idRecorrido: Long)

    /** Estado actual y cambios del trabajo del recorrido; emite enseguida el estado vigente al suscribirse. */
    fun observar(idRecorrido: Long): Flow<EstadoTrabajoRepeticion>
}
