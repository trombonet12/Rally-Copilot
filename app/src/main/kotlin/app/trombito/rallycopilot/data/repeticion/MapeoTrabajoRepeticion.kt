package app.trombito.rallycopilot.data.repeticion

import androidx.work.Data
import androidx.work.WorkInfo
import androidx.work.workDataOf
import app.trombito.rallycopilot.domain.repeticion.EstadoTrabajoRepeticion
import app.trombito.rallycopilot.domain.repeticion.MotivoFalloRepeticion
import app.trombito.rallycopilot.domain.repeticion.ProgresoRepeticion
import app.trombito.rallycopilot.motor.repeticion.FormatoRender

/**
 * Traducciones puras entre el generador, los [Data] de WorkManager y el estado que ve la pantalla. Sin Android más
 * allá de los tipos de WorkManager, para probarlas en la JVM.
 */
internal object MapeoTrabajoRepeticion {
    const val CLAVE_TIPO = "p-tipo"
    const val CLAVE_PORCENTAJE = "p-porcentaje"
    const val CLAVE_MEGABYTES = "p-megabytes"
    const val CLAVE_FORMATO = "p-formato"
    const val CLAVE_INDICE = "p-indice"
    const val CLAVE_TOTAL = "p-total"
    const val CLAVE_RUTAS = "salida-rutas"
    const val CLAVE_MOTIVO = "salida-motivo"

    private const val TIPO_DESCARGANDO = "descargando"
    private const val TIPO_RENDERIZANDO = "renderizando"

    /**
     * Progreso intermedio como datos de WorkManager. [ProgresoRepeticion.Preparando] va vacío; los finales
     * ([ProgresoRepeticion.Terminado] y [ProgresoRepeticion.Fallo]) no son progreso sino salida del trabajo (ver
     * [salidaExito] y [salidaFallo]) y también dan datos vacíos.
     */
    fun progresoADatos(progreso: ProgresoRepeticion): Data =
        when (progreso) {
            is ProgresoRepeticion.Descargando -> {
                workDataOf(
                    CLAVE_TIPO to TIPO_DESCARGANDO,
                    CLAVE_PORCENTAJE to progreso.porcentaje,
                    CLAVE_MEGABYTES to progreso.megabytesRestantes,
                )
            }

            is ProgresoRepeticion.Renderizando -> {
                workDataOf(
                    CLAVE_TIPO to TIPO_RENDERIZANDO,
                    CLAVE_PORCENTAJE to progreso.porcentaje,
                    CLAVE_FORMATO to progreso.formato.name,
                    CLAVE_INDICE to progreso.indice,
                    CLAVE_TOTAL to progreso.total,
                )
            }

            ProgresoRepeticion.Preparando,
            is ProgresoRepeticion.Terminado,
            is ProgresoRepeticion.Fallo,
            -> {
                Data.EMPTY
            }
        }

    /** Reconstruye el progreso de unos [datos]; sin datos (o desconocidos) es [ProgresoRepeticion.Preparando]. */
    fun datosAProgreso(datos: Data): ProgresoRepeticion =
        when (datos.getString(CLAVE_TIPO)) {
            TIPO_DESCARGANDO -> {
                ProgresoRepeticion.Descargando(
                    porcentaje = datos.getInt(CLAVE_PORCENTAJE, 0),
                    megabytesRestantes = datos.getInt(CLAVE_MEGABYTES, 0),
                )
            }

            TIPO_RENDERIZANDO -> {
                ProgresoRepeticion.Renderizando(
                    porcentaje = datos.getInt(CLAVE_PORCENTAJE, 0),
                    formato =
                        FormatoRender.entries.firstOrNull { it.name == datos.getString(CLAVE_FORMATO) }
                            ?: FormatoRender.VERTICAL_9_16,
                    indice = datos.getInt(CLAVE_INDICE, 1),
                    total = datos.getInt(CLAVE_TOTAL, 1),
                )
            }

            else -> {
                ProgresoRepeticion.Preparando
            }
        }

    fun salidaExito(rutas: List<String>): Data = workDataOf(CLAVE_RUTAS to rutas.toTypedArray())

    fun salidaFallo(motivo: MotivoFalloRepeticion): Data = workDataOf(CLAVE_MOTIVO to motivo.name)

    /** Estado del trabajo único: el que sigue vivo si lo hay y, si no, el último (normalmente solo hay uno). */
    fun estadoDe(trabajos: List<WorkInfo>): EstadoTrabajoRepeticion {
        val trabajo = trabajos.firstOrNull { !it.state.isFinished } ?: trabajos.lastOrNull()
        return if (trabajo == null) {
            EstadoTrabajoRepeticion.Inactivo
        } else {
            estadoDe(trabajo.state, trabajo.progress, trabajo.outputData)
        }
    }

    fun estadoDe(
        estado: WorkInfo.State,
        progreso: Data,
        salida: Data,
    ): EstadoTrabajoRepeticion =
        when (estado) {
            WorkInfo.State.ENQUEUED,
            WorkInfo.State.RUNNING,
            WorkInfo.State.BLOCKED,
            -> {
                EstadoTrabajoRepeticion.EnCurso(datosAProgreso(progreso))
            }

            WorkInfo.State.SUCCEEDED -> {
                EstadoTrabajoRepeticion.Terminado(salida.getStringArray(CLAVE_RUTAS).orEmpty().toList())
            }

            WorkInfo.State.FAILED -> {
                EstadoTrabajoRepeticion.Fallido(motivoDe(salida))
            }

            WorkInfo.State.CANCELLED -> {
                EstadoTrabajoRepeticion.Cancelado
            }
        }

    private fun motivoDe(salida: Data): MotivoFalloRepeticion =
        MotivoFalloRepeticion.entries.firstOrNull { it.name == salida.getString(CLAVE_MOTIVO) }
            ?: MotivoFalloRepeticion.DESCONOCIDO
}
