package app.trombito.rallycopilot.domain.ruta

/**
 * El rumbo con que se pide una ruta desde la posición actual: solo si el coche va en marcha (más de [VELOCIDAD_MIN_MS])
 * y hay un rumbo finito. Parado el rumbo del GPS no vale y Valhalla no debe limitar la salida. El rumbo que llega ya
 * es el fiable (el del receptor cuando es bueno y, si no, el del movimiento entre fijaciones).
 */
object RumboDeSalida {
    const val VELOCIDAD_MIN_MS = 2.0

    fun de(
        velocidadMs: Double?,
        rumboGrados: Double?,
    ): Double? = rumboGrados?.takeIf { it.isFinite() && velocidadMs != null && velocidadMs > VELOCIDAD_MIN_MS }
}
