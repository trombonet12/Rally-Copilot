package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.runtime.Immutable
import app.trombito.rallycopilot.domain.comunidad.EstadoSesion
import app.trombito.rallycopilot.domain.comunidad.Miembro
import java.util.Collections

/** Un participante de la salida tal como lo enseña el panel del mapa: yo y los otros coches, en el orden de la fila. */
@Immutable
data class ParticipanteSesion(
    val miembro: Miembro,
    val esYo: Boolean,
    val esLider: Boolean,
    /** Puesto en la fila (1 = líder); null en una salida libre, sin ruta. */
    val orden: Int?,
    /** Tiempo hasta el coche de delante (null para el primero o sin ruta). */
    val intervaloMs: Long?,
    val estimada: Boolean,
    /** Segundos sin datos si el coche está congelado; null si no. */
    val congeladaS: Int?,
)

/**
 * Los participantes en el orden de la fila. [EstadoSesion.Activa.coches] solo trae los otros coches: mi puesto es el
 * número que falta entre 1 y el total. Sin ruta (o si los puestos no cuadran) no hay orden: yo primero y luego los
 * demás como vengan.
 */
fun filaDeSesion(activa: EstadoSesion.Activa): List<ParticipanteSesion> {
    val otros =
        activa.coches.map {
            ParticipanteSesion(
                miembro = it.miembro,
                esYo = false,
                esLider = it.miembro.autor == activa.liderActual.autor,
                orden = it.orden,
                intervaloMs = it.intervaloMs,
                estimada = it.estimada,
                congeladaS = if (it.congelada) (it.edadMs / MS_SEGUNDO).toInt() else null,
            )
        }
    val miOrden = miPuesto(activa)
    val yo =
        ParticipanteSesion(
            miembro = activa.yo,
            esYo = true,
            esLider = activa.yo.autor == activa.liderActual.autor,
            orden = miOrden,
            intervaloMs = null,
            estimada = false,
            congeladaS = null,
        )
    return if (miOrden == null) {
        listOf(yo) + otros.map { it.copy(orden = null, intervaloMs = null) }
    } else {
        (otros + yo).sortedBy { it.orden }
    }
}

/** Mi puesto en la fila, o null si la salida va sin ruta o los puestos de los otros no son 1..n sin repetir. */
private fun miPuesto(activa: EstadoSesion.Activa): Int? {
    val ordenes = activa.coches.map { it.orden }
    val usados = ordenes.filterNotNull()
    val total = usados.size + 1
    val validos =
        activa.rutaPolyline != null &&
            usados.size == ordenes.size &&
            usados.distinct().size == usados.size &&
            usados.all { it in 1..total }
    return if (validos) (1..total).first { it !in usados } else null
}

/**
 * Los autores de la fila tras mover a [autor] un puesto ([delta] = -1 sube, +1 baja); null si no está o ya no puede
 * moverse más en esa dirección.
 */
fun filaMovida(
    fila: List<ParticipanteSesion>,
    autor: String,
    delta: Int,
): List<String>? {
    val desde = fila.indexOfFirst { it.miembro.autor == autor }
    val hasta = desde + delta
    if (desde < 0 || hasta !in fila.indices) return null
    return fila.map { it.miembro.autor }.toMutableList().also { Collections.swap(it, desde, hasta) }
}

private const val MS_SEGUNDO = 1_000L
