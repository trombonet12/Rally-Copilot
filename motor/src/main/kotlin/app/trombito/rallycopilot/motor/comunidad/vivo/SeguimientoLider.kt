package app.trombito.rallycopilot.motor.comunidad.vivo

import app.trombito.rallycopilot.motor.geo.PuntoGeo

/**
 * Cuándo recalcular la ruta del seguidor hacia el coche del líder (DECISIONES § v2.2), con reloj inyectado. La ruta
 * calculada acaba donde estaba el líder al calcularla, así que la distancia de esa posición a la actual mide cuánto se
 * ha alejado de ella.
 *
 * - Primera vez (o tras [reiniciar]): siempre.
 * - Nunca antes de [minimoMs] desde el último cálculo (límite de frecuencia, también si el cálculo falló).
 * - Después: si el líder se ha alejado más de [desvioM] de la ruta calculada, o han pasado [periodoMs] y se ha movido
 *   al menos [movimientoMinM] (parado no hay nada que recalcular).
 *
 * Con estado; usar desde un solo hilo.
 */
class SeguimientoLider(
    private val reloj: () -> Long,
    private val periodoMs: Long = PERIODO_MS,
    private val minimoMs: Long = MINIMO_MS,
    private val desvioM: Double = DESVIO_M,
    private val movimientoMinM: Double = MOVIMIENTO_MIN_M,
) {
    private var ultimoPunto: PuntoGeo? = null
    private var ultimoMs: Long = 0L

    /** true si toca recalcular hacia [lider] (su posición ahora). */
    fun debeRecalcular(lider: PuntoGeo): Boolean {
        val previo = ultimoPunto ?: return true
        val transcurridoMs = reloj() - ultimoMs
        if (transcurridoMs < minimoMs) return false
        val movidoM = previo.distanciaA(lider)
        return movidoM > desvioM || (transcurridoMs >= periodoMs && movidoM >= movimientoMinM)
    }

    /** Se acaba de calcular (o intentar) la ruta hacia [lider]. */
    fun registrar(lider: PuntoGeo) {
        ultimoPunto = lider
        ultimoMs = reloj()
    }

    /** Se deja de seguir: la próxima vez se calcula en cuanto haya posición del líder. */
    fun reiniciar() {
        ultimoPunto = null
    }

    companion object {
        const val PERIODO_MS = 30_000L
        const val MINIMO_MS = 15_000L
        const val DESVIO_M = 300.0
        const val MOVIMIENTO_MIN_M = 30.0
    }
}
