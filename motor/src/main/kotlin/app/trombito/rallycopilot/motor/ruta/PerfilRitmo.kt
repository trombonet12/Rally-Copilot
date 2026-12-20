package app.trombito.rallycopilot.motor.ruta

/** Identidad de una vía para el histórico de ritmo: su ref (`Ma-13`), su nombre o un id; cualquier texto estable. */
@JvmInline
value class IdVia(
    val valor: String,
)

/** Ritmo real medido en una vía: [velocidadMediaKmh] en marcha, [pasadas] por ella y [km] recorridos en total. */
data class RitmoVia(
    val velocidadMediaKmh: Double,
    val pasadas: Int,
    val km: Double,
) {
    /** Hay histórico suficiente para fiarse: 2 pasadas o más, o 3 km recorridos o más. */
    val suficiente: Boolean get() = velocidadMediaKmh > 0.0 && (pasadas >= PASADAS_MIN || km >= KM_MIN)

    private companion object {
        const val PASADAS_MIN = 2
        const val KM_MIN = 3.0
    }
}

/** Viaje pasado: tiempo real y, si se conocía, el previsto (Valhalla) con el que se compara. */
data class ViajeHistorico(
    val realS: Double,
    val previstoS: Double?,
    /** Inicio del viaje (epoch ms): los más recientes mandan en el factor. */
    val inicioMs: Long = 0L,
)

/**
 * Lo que la app sabe del ritmo de Joan: [vias] con su velocidad media real y el [factorPersonal] global (real/previsto)
 * que se aplica al tiempo de Valhalla donde no hay histórico de la vía.
 */
data class PerfilRitmo(
    val vias: Map<IdVia, RitmoVia> = emptyMap(),
    val factorPersonal: Double = FACTOR_PERSONAL_DEFECTO,
) {
    companion object {
        /** Sin historial el factor es 1: se enseña el tiempo tal cual (decisión de Joan, 2026-12-20). */
        const val FACTOR_PERSONAL_DEFECTO = 1.0
        const val FACTOR_PERSONAL_MIN = 0.8
        const val FACTOR_PERSONAL_MAX = 1.5
        const val VIAJES_MIN = 3

        /** Cuántos viajes recientes cuentan en la mediana. */
        const val VIAJES_VENTANA = 10

        /** Razón real/previsto fuera de 0,5–2,0: parada larga, bucle o viaje que no es el previsto; no cuenta. */
        const val RAZON_MIN = 0.5
        const val RAZON_MAX = 2.0

        /**
         * Factor personal desde el histórico: mediana de real/previsto de los [VIAJES_VENTANA] viajes más recientes
         * con previsto conocido y razón entre [RAZON_MIN] y [RAZON_MAX], acotada a 0,8–1,5. Con menos de [VIAJES_MIN]
         * viajes utilizables, el defecto (1,0).
         */
        fun factorDesdeHistorico(viajes: List<ViajeHistorico>): Double {
            val razones =
                viajes
                    .sortedByDescending { it.inicioMs }
                    .mapNotNull { v -> v.previstoS?.takeIf { it > 0.0 && v.realS > 0.0 }?.let { v.realS / it } }
                    .filter { it in RAZON_MIN..RAZON_MAX }
                    .take(VIAJES_VENTANA)
                    .sorted()
            if (razones.size < VIAJES_MIN) return FACTOR_PERSONAL_DEFECTO
            val mitad = razones.size / 2
            val mediana = if (razones.size % 2 == 1) razones[mitad] else (razones[mitad - 1] + razones[mitad]) / 2
            return mediana.coerceIn(FACTOR_PERSONAL_MIN, FACTOR_PERSONAL_MAX)
        }
    }
}
