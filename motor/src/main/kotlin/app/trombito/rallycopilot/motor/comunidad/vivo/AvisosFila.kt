package app.trombito.rallycopilot.motor.comunidad.vivo

/** Avisos de la fila de la sesión (el mismo conjunto que `AvisoSesion` de la app). */
enum class AvisoFila { LIDER_PARADO, REAGRUPAR, ALGUIEN_SIN_SENAL }

/**
 * Evalúa los avisos de la fila a partir de los [CocheMostrado] de [EstadoCoches]. Con estado: recuerda desde cuándo
 * está parado el líder (hora del [reloj]); llamar a [evaluar] con cada refresco. Prioridad si hay varios:
 * [AvisoFila.LIDER_PARADO], [AvisoFila.ALGUIEN_SIN_SENAL], [AvisoFila.REAGRUPAR].
 *
 * - LIDER_PARADO: el líder (con datos, no congelado) lleva más de 20 s a menos de 3 km/h y todos los demás con datos
 *   van en marcha (≥ 3 km/h); hace falta al menos otro coche.
 * - ALGUIEN_SIN_SENAL: algún coche está congelado (más de 60 s sin datos).
 * - REAGRUPAR: el último de la fila (con datos) va a más de 2 min del líder.
 */
class AvisosFila(
    private val reloj: () -> Long,
    lider: String,
) {
    private var paradoDesdeMs: Long? = null

    /** El líder actual: al cambiar (cesión), el «líder parado» empieza a contar de nuevo. */
    var lider: String = lider
        set(valor) {
            if (valor != field) {
                field = valor
                paradoDesdeMs = null
            }
        }

    fun evaluar(coches: List<CocheMostrado>): AvisoFila? {
        val ahora = reloj()
        val parado = liderParado(coches, ahora)
        return when {
            parado -> AvisoFila.LIDER_PARADO
            coches.any { it.congelada } -> AvisoFila.ALGUIEN_SIN_SENAL
            hayQueReagrupar(coches) -> AvisoFila.REAGRUPAR
            else -> null
        }
    }

    private fun liderParado(
        coches: List<CocheMostrado>,
        ahora: Long,
    ): Boolean {
        val cabeza = coches.firstOrNull { it.autor == lider }
        val otros = coches.filter { it.autor != lider && !it.congelada }
        val cumple =
            cabeza != null && !cabeza.congelada && cabeza.kmh < PARADO_KMH &&
                otros.isNotEmpty() && otros.all { it.kmh >= PARADO_KMH }
        if (!cumple) {
            paradoDesdeMs = null
            return false
        }
        val desde = paradoDesdeMs ?: ahora.also { paradoDesdeMs = it }
        return ahora - desde > PARADO_MS
    }

    private fun hayQueReagrupar(coches: List<CocheMostrado>): Boolean {
        val ultimo =
            coches
                .filter { !it.congelada && it.orden != null && it.autor != lider }
                .maxByOrNull { it.orden ?: 0 }
        return (ultimo?.retrasoAlLiderMs ?: 0L) > REAGRUPAR_MS
    }

    companion object {
        const val PARADO_KMH = 3
        const val PARADO_MS = 20_000L
        const val REAGRUPAR_MS = 120_000L
    }
}
