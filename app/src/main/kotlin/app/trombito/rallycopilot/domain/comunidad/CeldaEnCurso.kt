package app.trombito.rallycopilot.domain.comunidad

import kotlinx.coroutines.flow.StateFlow

/**
 * La celda de la rejilla que se está recorriendo ahora (H41), cronometrada por debajo de los tramos locales: solo
 * existe desde que se da la salida del cronómetro (nunca en reconocimiento) y hasta cruzar su meta o desviarse.
 * [distanciaM] son los metros hechos desde su salida, [longitudM] la longitud oficial de la celda y [parcialMs] el
 * tiempo desde que se cruzó su salida.
 */
data class CeldaEnCurso(
    val celdaId: String,
    val nombre: String?,
    val distanciaM: Double,
    val longitudM: Double,
    val parcialMs: Long,
)

/** Celda en curso de la conducción actual; null si no se recorre ninguna. La lee la sesión en vivo para publicarla. */
interface ProveedorCeldaEnCurso {
    val celda: StateFlow<CeldaEnCurso?>
}

/**
 * Dónde voy ahora en el grupo [grupo] si acabara la celda [celdaId] a este ritmo: [puesto] entre [participantes] (yo
 * incluido) y [diferenciaLiderMs] con el mejor en este punto, [lider] (positivo = voy detrás, negativo = voy delante).
 */
data class PuestoProvisional(
    val celdaId: String,
    val grupo: String,
    val puesto: Int,
    val participantes: Int,
    val diferenciaLiderMs: Long,
    val lider: Miembro,
)

/** Puesto provisional en el grupo de la celda en curso; null si no hay grupos, celda o rivales con tiempo ahí. */
interface ProveedorPuestoProvisional {
    val puesto: StateFlow<PuestoProvisional?>
}
