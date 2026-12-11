package app.trombito.rallycopilot.ui.fuerzas

import app.trombito.rallycopilot.domain.fuerzas.EstiloConduccion
import app.trombito.rallycopilot.domain.fuerzas.FuerzaG
import app.trombito.rallycopilot.domain.fuerzas.FuerzasEnVivo
import app.trombito.rallycopilot.domain.fuerzas.RepositorioEstilo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Fuerza G en memoria: lo que se ponga en [flujo] es lo que ve el medidor. */
class FuerzasEnVivoFalso(
    inicial: FuerzaG? = null,
) : FuerzasEnVivo {
    val flujo = MutableStateFlow(inicial)
    override val actual: StateFlow<FuerzaG?> = flujo
}

/** Estilo en memoria: el total y el de cada viaje (por id) son flujos que se pueden cambiar en el test. */
class RepositorioEstiloFalso(
    total: EstiloConduccion? = null,
    porViaje: Map<Long, EstiloConduccion?> = emptyMap(),
) : RepositorioEstilo {
    val totalFlujo = MutableStateFlow(total)
    private val viajes = porViaje.mapValues { MutableStateFlow(it.value) }
    val pedidos = mutableListOf<Long>()

    override fun total(): Flow<EstiloConduccion?> = totalFlujo

    /** Viajes con estilo: por defecto 1 si hay total y 0 si no; se puede fijar en el test. */
    val viajesConEstiloFlujo = MutableStateFlow(if (total != null) 1 else 0)

    override fun viajesConEstilo(): Flow<Int> = viajesConEstiloFlujo

    override fun delViaje(idRecorrido: Long): Flow<EstiloConduccion?> {
        pedidos += idRecorrido
        return viajes[idRecorrido] ?: MutableStateFlow(null)
    }
}

/** Un estilo de ejemplo: 250 km, con 5 frenadas, 2 aceleraciones y 10 curvas bruscas y el 12 % sobre el límite. */
fun estiloDePrueba(
    suavidad: Int = 82,
    fraccionSobreLimite: Float = 0.12f,
) = EstiloConduccion(
    segundos = 10_000L,
    distanciaM = 250_000.0,
    maxFrenadaG = 0.52f,
    maxAceleracionG = 0.31f,
    maxLateralG = 0.6f,
    frenadasBruscas = 5,
    aceleracionesBruscas = 2,
    curvasBruscas = 10,
    fraccionSobreLimite = fraccionSobreLimite,
    excesoMedioKmh = 7.4f,
    suavidad = suavidad,
)
