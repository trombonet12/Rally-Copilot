package app.trombito.rallycopilot.domain.alertas

import app.trombito.rallycopilot.motor.alertas.Incidencia
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant

/** Por qué falló el último intento de refrescar las incidencias. */
enum class ErrorIncidencias {
    /** No se pudo conectar o la conexión se cortó. */
    SIN_RED,

    /** El servidor respondió con un código distinto de 200. */
    SERVIDOR,

    /** La respuesta no es un DATEX II legible. */
    DATOS,

    /** La respuesta pasa del tope de tamaño. */
    DEMASIADO_GRANDE,
}

/** Estado de una fuente (DGT, SCT, Trafikoa): su nombre, cuándo se descargó su copia y su último error. */
data class EstadoFuenteIncidencias(
    val fuente: String,
    val obtenidasEn: Instant? = null,
    val error: ErrorIncidencias? = null,
)

/**
 * Incidencias de tráfico no caducadas, de la última copia buena de cada fuente activa. [obtenidasEn] es el instante en
 * que se descargó la copia más antigua (`null` si ninguna fuente tiene copia: la antigüedad se calcula con él);
 * [errorUltimo] es el primer fallo del último intento de refresco, o `null` si salió bien (o aún no se intentó).
 * [fuentes] da el detalle de cada una (vacío en los repositorios de una sola fuente) para poder decir «SCT hace 3 min».
 */
data class IncidenciasVigentes(
    val incidencias: List<Incidencia> = emptyList(),
    val obtenidasEn: Instant? = null,
    val errorUltimo: ErrorIncidencias? = null,
    val fuentes: List<EstadoFuenteIncidencias> = emptyList(),
)

/**
 * Incidencias de tráfico (DGT y, según las regiones instaladas, SCT y Trafikoa): una copia en disco por fuente que se
 * refresca al abrir la app, al empezar una ruta y cada pocos minutos mientras se conduce.
 */
interface RepositorioIncidencias {
    val incidencias: StateFlow<IncidenciasVigentes>

    /**
     * Carga la copia en disco la primera vez y descarga una nueva de cada fuente si hace más de 5 minutos de su último
     * intento (1 minuto si falló). Sin red deja la copia y anota el error en [IncidenciasVigentes.errorUltimo]. Si ya
     * hay un refresco en marcha, vuelve sin hacer nada. Nunca lanza por datos o red malos.
     */
    suspend fun refrescar()
}
