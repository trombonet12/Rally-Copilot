package app.trombito.rallycopilot.domain.ruta

import app.trombito.rallycopilot.motor.ruta.ParadaEnRuta
import app.trombito.rallycopilot.motor.ruta.Ruta

/**
 * De dónde salen las paradas (semáforos, stops, cedas y rotondas) que hay por delante en una [Ruta], para sumar su
 * tiempo esperado a la llegada ([app.trombito.rallycopilot.motor.ruta.PenalizacionParadas]).
 */
interface ProveedorParadasRuta {
    /**
     * Las paradas de [ruta], con su posición en metros desde el inicio de la ruta, ordenadas. Vacío si no hay datos de
     * las vías (entonces la estimación se queda como estaba). Puede tardar: quien no pueda esperar debe acotarla.
     */
    suspend fun paradas(ruta: Ruta): List<ParadaEnRuta>
}

/** Sin datos de vías: no se conoce ninguna parada. */
object SinParadasRuta : ProveedorParadasRuta {
    override suspend fun paradas(ruta: Ruta): List<ParadaEnRuta> = emptyList()
}
