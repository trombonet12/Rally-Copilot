package app.trombito.rallycopilot.domain.perfil

import app.trombito.rallycopilot.motor.perfil.EstadoMedalla
import app.trombito.rallycopilot.motor.perfil.ResumenConduccion

/**
 * Cómo conduce el piloto: el [resumen] de estadísticas (por dónde conduce, tiempos, estilo) y las [medallas] que salen
 * de él (conseguidas o no, solo las que se han podido evaluar).
 */
data class ConduccionPerfil(
    val resumen: ResumenConduccion,
    val medallas: List<EstadoMedalla>,
)
