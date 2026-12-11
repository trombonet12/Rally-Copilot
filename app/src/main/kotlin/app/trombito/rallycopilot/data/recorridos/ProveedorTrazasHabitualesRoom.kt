package app.trombito.rallycopilot.data.recorridos

import app.trombito.rallycopilot.domain.ruta.ProveedorTrazasHabituales
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Las trazas de los recorridos recientes que pasan cerca de un punto, leídas de [RepositorioRecorridos.trazasPorZona].
 * La consulta recorre los puntos grabados, así que se guarda el último resultado y se reutiliza mientras el coche
 * siga a menos de [REUSO_M] del punto donde se leyó (se lee a [RADIO_M]) y no pasen más de [CADUCIDAD_MS].
 */
@Singleton
class ProveedorTrazasHabitualesRoom internal constructor(
    private val recorridos: RepositorioRecorridos,
    private val reloj: () -> Long,
) : ProveedorTrazasHabituales {
    @Inject
    constructor(recorridos: RepositorioRecorridos) : this(recorridos, System::currentTimeMillis)

    private class Lectura(
        val centro: PuntoGeo,
        val leidaEnMs: Long,
        val trazas: List<List<PuntoGeo>>,
    )

    @Volatile
    private var ultima: Lectura? = null

    override suspend fun cerca(punto: PuntoGeo): List<List<PuntoGeo>> {
        val ahora = reloj()
        val previa = ultima
        if (previa != null && ahora - previa.leidaEnMs < CADUCIDAD_MS && previa.centro.distanciaA(punto) < REUSO_M) {
            return previa.trazas
        }
        val trazas = recorridos.trazasPorZona(punto, RADIO_M).map { it.puntos }
        ultima = Lectura(punto, ahora, trazas)
        return trazas
    }

    companion object {
        const val RADIO_M = 1_500.0
        const val REUSO_M = 500.0
        const val CADUCIDAD_MS = 300_000L
    }
}
