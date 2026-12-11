package app.trombito.rallycopilot.domain.tramos

import app.trombito.rallycopilot.motor.tramos.Pasada
import app.trombito.rallycopilot.motor.tramos.Tramo

/** Las pasadas guardadas de un tramo, de la más rápida a la más lenta (la primera es el récord). */
data class PasadasDeTramo(
    val tramo: Tramo,
    val pasadas: List<Pasada>,
)

/** De dónde sacan las pasadas de un tramo vivo quienes las necesitan todas a la vez (el modo caos). */
interface FuentePasadasCaos {
    /** Las pasadas de [tramoId] (como mucho [maximo]); null si el tramo no está guardado o no tiene ninguna. */
    suspend fun de(
        tramoId: String,
        maximo: Int,
    ): PasadasDeTramo?
}

/** Tope de fantasmas del modo caos. */
const val MAX_PASADAS_CAOS = 12
