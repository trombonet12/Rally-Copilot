package app.trombito.rallycopilot.data.alertas

import app.trombito.rallycopilot.domain.alertas.esObraProgramada
import app.trombito.rallycopilot.motor.alertas.FiltroIncidencias
import app.trombito.rallycopilot.motor.alertas.Incidencia
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import java.time.Instant

/**
 * Las obras programadas ([esObraProgramada]) que caen en las [trazas] (la ruta que se va a hacer o los viajes
 * recientes, que dan las carreteras habituales). Usa el mismo criterio que el aviso de incidencias «de la ruta»
 * ([FiltroIncidencias.DISTANCIA_RUTA_M]: algún punto de la obra a 50 m o menos de la traza), sin la noción de «por
 * delante». Función pura: sin red, disco ni reloj.
 */
class FiltroObrasProgramadas(
    private val trazas: List<List<PuntoGeo>>,
) {
    /** Las obras de [incidencias] que cumplen lo anterior a fecha [ahora], sin repetir ids y en el orden dado. */
    fun afectan(
        incidencias: List<Incidencia>,
        ahora: Instant,
    ): List<Incidencia> {
        val obras = incidencias.filter { it.esObraProgramada(ahora) }
        if (obras.isEmpty()) return emptyList()
        val ids = HashSet<String>()
        for (traza in trazas.filter { it.size >= 2 }) {
            FiltroIncidencias(obras, traza, ahora)
                .relevantes(traza.first(), 0.0)
                .filter { it.enRuta }
                .forEach { ids.add(it.incidencia.id) }
        }
        return obras.filter { it.id in ids }.distinctBy { it.id }
    }
}
