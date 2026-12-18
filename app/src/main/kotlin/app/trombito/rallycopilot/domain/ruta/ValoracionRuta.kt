package app.trombito.rallycopilot.domain.ruta

import app.trombito.rallycopilot.domain.ritmo.tiempoEstimadoS
import app.trombito.rallycopilot.motor.ruta.PerfilRitmo
import app.trombito.rallycopilot.motor.ruta.Ruta

/**
 * El tiempo personal total de una ruta (ritmo, factor, esperas en paradas e incidencias): la cifra con la que se elige
 * entre candidatas y la que se enseña en la vista previa, en «Tu camino» y al guiar.
 */
fun interface ValoracionRuta {
    suspend fun tiempoPersonalS(
        ruta: Ruta,
        perfil: PerfilRitmo,
    ): Double
}

/** Solo el ritmo y el factor personal, sin paradas ni incidencias (valor por defecto de quien no recibe otra). */
object SoloRitmo : ValoracionRuta {
    override suspend fun tiempoPersonalS(
        ruta: Ruta,
        perfil: PerfilRitmo,
    ): Double = ruta.tiempoEstimadoS(perfil)
}
