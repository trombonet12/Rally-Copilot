package app.trombito.rallycopilot.domain.alertas

import app.trombito.rallycopilot.motor.alertas.Incidencia
import app.trombito.rallycopilot.motor.alertas.TipoIncidencia
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * `true` si la incidencia es una obra programada o planificada a fecha [ahora]: de tipo [TipoIncidencia.OBRAS], sin
 * caducar y con fechas conocidas, es decir, que empieza más adelante ([Incidencia.inicio] futuro) o que ya está en
 * marcha pero con fin previsto ([Incidencia.fin]). Una obra sin fin conocido ni inicio futuro es una actuación puntual
 * en curso: se canta al conducir pero no se avisa por la mañana. El feed de la DGT solo publica obras ya activas (con
 * fin previsto en el 80 % de los casos), así que en la práctica cuentan las que traen fecha de fin.
 */
fun Incidencia.esObraProgramada(ahora: Instant): Boolean {
    val empieza = inicio
    val conFechas = (empieza != null && empieza.isAfter(ahora)) || fin != null
    return tipo == TipoIncidencia.OBRAS && !caducadaEn(ahora) && conFechas
}

/** Los viajes recientes de Joan como trazas: de ahí salen «sus carreteras habituales» para avisar de las obras. */
fun interface TrazasHabituales {
    /** Trazas (puntos en orden de marcha, ya aligeradas) de los últimos viajes; vacío si no hay ninguno. */
    suspend fun recientes(): List<List<PuntoGeo>>
}

/** Ajuste «Avisar de obras programadas por la mañana» (activado por defecto). Sin tabla: va en preferencias. */
interface AjustesObrasProgramadas {
    /** El valor actual y cada cambio. */
    fun observar(): Flow<Boolean>

    /** El valor actual (lee de disco: no llamar en el hilo principal). */
    suspend fun avisar(): Boolean

    suspend fun fijar(activo: Boolean)
}

/** Obras ya avisadas, para no repetir la notificación cada mañana. */
interface AlmacenObrasAvisadas {
    suspend fun avisadas(): Set<String>

    suspend fun guardar(ids: Set<String>)
}

/** Publica la notificación de las [obras] nuevas; `false` si no se pudo (notificaciones apagadas o sin permiso). */
fun interface NotificadorObras {
    fun avisar(obras: List<Incidencia>): Boolean
}
