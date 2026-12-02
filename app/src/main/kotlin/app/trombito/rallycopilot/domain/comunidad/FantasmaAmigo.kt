package app.trombito.rallycopilot.domain.comunidad

import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import kotlinx.coroutines.flow.StateFlow

/**
 * El fantasma de un amigo del grupo en la celda [celdaId] que se está recorriendo (H46): [fantasma] (de tipo AMIGO, con
 * su color y su nombre) es dónde iba él cuando llevaba el mismo tiempo parcial que yo. [deltaMs] es lo que me saca él
 * (positivo) o le saco yo (negativo) a esta misma distancia, null si su curva no la cubre. [distanciaM], [longitudM] y
 * [parcialMs] son los de mi celda en curso, para que quien lo comente (la charla) tenga su propio reloj.
 */
data class AmigoEnCelda(
    val celdaId: String,
    val fantasma: FantasmaEnCurso,
    val deltaMs: Long?,
    val distanciaM: Double,
    val longitudM: Double,
    val parcialMs: Long,
)

/**
 * El fantasma del amigo contra el que corro en la celda en curso: por defecto el líder del grupo en esa celda (si no
 * soy yo) o el rival que haya fijado en la ficha. Null sin celda en curso, sin grupos o si quien toca no tiene curva.
 */
interface ProveedorFantasmaAmigo {
    val amigo: StateFlow<AmigoEnCelda?>
}

/**
 * Rivales fijados por el usuario («Correr contra él», H46): por cada pareja celda y grupo, el autor del miembro contra el
 * que se corre en lugar del líder. Se guardan en el móvil.
 */
interface RivalesFijados {
    /** Autor fijado por cada [claveRival]; sin entrada, el rival es el líder. */
    val fijados: StateFlow<Map<String, String>>

    /** Fija a [autor] como rival en [celdaId] dentro de [grupoId]; con null se vuelve al líder. */
    fun fijar(
        celdaId: String,
        grupoId: String,
        autor: String?,
    )
}

/** Clave de [RivalesFijados.fijados] para una celda en un grupo. */
fun claveRival(
    celdaId: String,
    grupoId: String,
): String = "$celdaId|$grupoId"
