package app.trombito.rallycopilot.domain.fuerzas

import app.trombito.rallycopilot.motor.fuerzas.PicoG
import app.trombito.rallycopilot.motor.fuerzas.RosaG
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Fuerza G en los ejes del coche en [instanteMs]: [longitudinalG] positiva al acelerar y negativa al frenar;
 * [lateralG] positiva hacia la derecha (curva a la izquierda empuja a la derecha) y negativa hacia la izquierda.
 */
data class FuerzaG(
    val longitudinalG: Float,
    val lateralG: Float,
    val instanteMs: Long,
)

/**
 * Estilo de conducción de un viaje o de todos: picos de fuerza, maniobras bruscas por umbral, respeto del límite de
 * velocidad y una nota de suavidad de 0 (muy brusco) a 100 (muy suave). [rosa] es el tiempo por dirección e intensidad
 * de la fuerza G (`null`: viajes anteriores a la v30) y [picos] los mayores picos con su posición, de mayor a menor
 * (vacío: sin picos guardados; en el total, los mejores de todos los viajes).
 */
data class EstiloConduccion(
    val segundos: Long,
    val distanciaM: Double,
    val maxFrenadaG: Float,
    val maxAceleracionG: Float,
    val maxLateralG: Float,
    val frenadasBruscas: Int,
    val aceleracionesBruscas: Int,
    val curvasBruscas: Int,
    /** Fracción (0–1) del tiempo con límite conocido en que se iba por encima del límite + margen. */
    val fraccionSobreLimite: Float,
    /** Exceso medio (km/h) sobre el límite mientras se iba por encima. */
    val excesoMedioKmh: Float,
    val suavidad: Int,
    val rosa: RosaG? = null,
    val picos: List<PicoG> = emptyList(),
)

/** La fuerza G de ahora mientras se conduce (`null` sin conducción o sin datos suficientes). */
interface FuerzasEnVivo {
    val actual: StateFlow<FuerzaG?>
}

/** Estilo de conducción guardado: el total de todos los viajes y el de cada viaje. */
interface RepositorioEstilo {
    fun total(): Flow<EstiloConduccion?>

    fun delViaje(idRecorrido: Long): Flow<EstiloConduccion?>

    /** Cuántos viajes tienen estilo guardado (datos de fuerzas G): los que cuentan en la suavidad y los picos. */
    fun viajesConEstilo(): Flow<Int>
}
