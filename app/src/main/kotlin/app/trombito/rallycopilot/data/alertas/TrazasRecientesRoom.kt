package app.trombito.rallycopilot.data.alertas

import app.trombito.rallycopilot.data.recorridos.RepositorioRecorridos
import app.trombito.rallycopilot.domain.alertas.TrazasHabituales
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Las trazas de los últimos [MAX_VIAJES] viajes terminados, aligeradas a un punto cada [PASO_M] metros: las carreteras
 * que Joan hace de verdad, que es donde le importa una obra programada. Lee los puntos de Room: puede tardar.
 */
class TrazasRecientesRoom
    @Inject
    constructor(
        private val recorridos: RepositorioRecorridos,
    ) : TrazasHabituales {
        override suspend fun recientes(): List<List<PuntoGeo>> =
            recorridos
                .listar()
                .first()
                .take(MAX_VIAJES)
                .map { viaje -> aligerar(recorridos.puntos(viaje.id).map { PuntoGeo(it.lat, it.lon) }) }
                .filter { it.size >= 2 }

        companion object {
            const val MAX_VIAJES = 15
            const val PASO_M = 30.0

            /** Un punto cada [PASO_M] metros (siempre el primero y el último): basta para medir a 50 m de una obra. */
            internal fun aligerar(puntos: List<PuntoGeo>): List<PuntoGeo> {
                if (puntos.size < 2) return puntos
                val salida = ArrayList<PuntoGeo>()
                salida.add(puntos.first())
                for (punto in puntos.subList(1, puntos.size - 1)) {
                    if (salida.last().distanciaA(punto) >= PASO_M) salida.add(punto)
                }
                salida.add(puntos.last())
                return salida
            }
        }
    }
