package app.trombito.rallycopilot.data.alertas

import app.trombito.rallycopilot.domain.alertas.AjustesObrasProgramadas
import app.trombito.rallycopilot.domain.alertas.AlmacenObrasAvisadas
import app.trombito.rallycopilot.domain.alertas.NotificadorObras
import app.trombito.rallycopilot.domain.alertas.RepositorioIncidencias
import app.trombito.rallycopilot.domain.alertas.TrazasHabituales
import app.trombito.rallycopilot.domain.alertas.esObraProgramada
import app.trombito.rallycopilot.motor.alertas.Incidencia
import java.time.Instant
import java.time.ZoneId

/** Qué pasó en una pasada de [RevisorObrasProgramadas]. */
enum class ResultadoRevision {
    /** El refresco falló (sin red, servidor o datos) y aún quedan intentos: conviene reintentar con backoff. */
    REINTENTAR,

    /** El ajuste «Avisar de obras programadas» está apagado: solo se refrescó. */
    DESACTIVADO,

    /** Es de noche ([HORA_PRIMERA]–[HORA_ULTIMA] sí avisa): se deja el aviso para la próxima pasada. */
    FUERA_DE_HORA,

    /** Ninguna obra programada nueva en las carreteras de Joan. */
    SIN_OBRAS,

    /** Se publicó la notificación y las obras quedaron anotadas como avisadas. */
    AVISADO,

    /** Había obras nuevas pero no se pudo notificar (sin permiso o notificaciones apagadas); se reintenta mañana. */
    NO_NOTIFICADO,
    ;

    companion object {
        /** Primera hora local (incluida) a la que se avisa. */
        const val HORA_PRIMERA = 6

        /** Última hora local (incluida) a la que se avisa. */
        const val HORA_ULTIMA = 21
    }
}

/**
 * La pasada diaria de las obras programadas (la lanza [TrabajoObrasProgramadas] cada 24 h): refresca las incidencias,
 * toma las obras programadas ([esObraProgramada]) que caen en los viajes recientes de Joan ([TrazasHabituales]) y no
 * se han avisado ya, y publica una sola notificación con ellas. Las avisadas se recuerdan por id (y se olvidan cuando
 * el feed deja de traerlas) para no repetir el aviso cada día. No avisa de noche; si la notificación no sale, no
 * anota nada y se vuelve a intentar en la próxima pasada. Nunca lanza por red ni datos malos.
 *
 * [reloj] da el instante actual y [zona] la hora local para la ventana de aviso.
 */
@Suppress("LongParameterList") // cada colaborador se sustituye por un doble en las pruebas
class RevisorObrasProgramadas(
    private val incidencias: RepositorioIncidencias,
    private val trazas: TrazasHabituales,
    private val notificador: NotificadorObras,
    private val ajustes: AjustesObrasProgramadas,
    private val almacen: AlmacenObrasAvisadas,
    private val reloj: () -> Instant = Instant::now,
    private val zona: ZoneId = ZoneId.systemDefault(),
) {
    /** [intento]: número de intento de WorkManager (0 el primero); tras [MAX_REINTENTOS] se sigue con lo que haya. */
    suspend fun revisar(intento: Int = 0): ResultadoRevision {
        incidencias.refrescar()
        val vigentes = incidencias.incidencias.value
        return when {
            vigentes.errorUltimo != null && intento < MAX_REINTENTOS -> ResultadoRevision.REINTENTAR
            !ajustes.avisar() -> ResultadoRevision.DESACTIVADO
            !enHoraDeAvisar() -> ResultadoRevision.FUERA_DE_HORA
            else -> avisarNuevas(vigentes.incidencias)
        }
    }

    private fun enHoraDeAvisar(): Boolean =
        reloj().atZone(zona).hour in ResultadoRevision.HORA_PRIMERA..ResultadoRevision.HORA_ULTIMA

    private suspend fun avisarNuevas(vigentes: List<Incidencia>): ResultadoRevision {
        val ahora = reloj()
        val programadas = vigentes.filter { it.esObraProgramada(ahora) }
        if (programadas.isEmpty()) return ResultadoRevision.SIN_OBRAS
        val habituales = trazas.recientes()
        val avisadas = almacen.avisadas()
        val nuevas = FiltroObrasProgramadas(habituales).afectan(programadas, ahora).filter { it.id !in avisadas }
        // Las ya avisadas que el feed sigue trayendo se conservan; las que desaparecieron se olvidan.
        val vigentesIds = programadas.map { it.id }.toSet()
        return when {
            nuevas.isEmpty() -> {
                almacen.guardar(avisadas intersect vigentesIds)
                ResultadoRevision.SIN_OBRAS
            }

            notificador.avisar(nuevas) -> {
                almacen.guardar((avisadas intersect vigentesIds) + nuevas.map { it.id })
                ResultadoRevision.AVISADO
            }

            else -> {
                ResultadoRevision.NO_NOTIFICADO
            }
        }
    }

    companion object {
        /** Reintentos de WorkManager tras un fallo de red antes de conformarse con la copia en disco. */
        const val MAX_REINTENTOS = 3
    }
}
