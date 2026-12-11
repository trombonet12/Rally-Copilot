package app.trombito.rallycopilot.domain.comunidad

import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import kotlinx.coroutines.flow.StateFlow

/** Tope de miembros del grupo con fantasma a la vez en el mapa (cada uno lleva flecha, rótulo y tarjeta). */
const val MAX_MIEMBROS_FANTASMA = 8

/** Un miembro del grupo con pasada en la celda en curso: su [fantasma] y lo que le saco ([deltaMs] < 0) o me saca. */
data class MiembroEnCelda(
    val fantasma: FantasmaEnCurso,
    val deltaMs: Long?,
)

/** Los miembros del grupo con pasada en la celda [celdaId] que recorro, con mi distancia ([distanciaM]) en ella. */
data class MiembrosEnCelda(
    val celdaId: String,
    val distanciaM: Double,
    val miembros: List<MiembroEnCelda>,
)

/** Los fantasmas de TODOS los miembros del grupo con pasada en la celda en curso (no solo el líder o el rival). */
interface ProveedorFantasmasGrupo {
    val miembros: StateFlow<MiembrosEnCelda?>
}
