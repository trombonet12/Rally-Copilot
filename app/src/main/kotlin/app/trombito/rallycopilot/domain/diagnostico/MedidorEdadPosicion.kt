package app.trombito.rallycopilot.domain.diagnostico

/**
 * Anota cuánto ha tardado una fijación en llegar a donde se usa (ahora menos su `elapsedRealtimeNanos`, en ms) para
 * resumirlo en el registro de diagnóstico. Nunca recibe posiciones.
 */
fun interface MedidorEdadPosicion {
    fun anotar(edadMs: Long)

    /** No mide nada (valor por defecto de quien lo recibe opcionalmente y de las pruebas). */
    object Nulo : MedidorEdadPosicion {
        override fun anotar(edadMs: Long) = Unit
    }
}
