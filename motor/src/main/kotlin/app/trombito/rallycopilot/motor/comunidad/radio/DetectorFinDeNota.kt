package app.trombito.rallycopilot.motor.comunidad.radio

/** Por qué acaba una grabación de la radio disparada por voz. */
enum class FinDeNota {
    /** Se sigue grabando. */
    SIGUE,

    /** Se habló y luego hubo silencio: la nota está completa. */
    SILENCIO,

    /** No se habló nada en la espera inicial: no hay nota que enviar. */
    SIN_VOZ,

    /** Se llegó al máximo de [LimitesRadio.MAX_DURACION_MS]. */
    MAXIMO,
}

/**
 * Decide cuándo acaba la nota que se graba tras «Copiloto, radio» (H47: hasta 10 s o hasta silencio) a partir de la
 * amplitud que va midiendo el grabador (0–32767, la de `MediaRecorder.getMaxAmplitude`) y del tiempo. Sin Android ni
 * reloj propio: quien llama pasa el tiempo transcurrido.
 *
 * - Habla = amplitud ≥ [umbral]. Hasta que alguien habla no hay silencio que contar; si pasan [esperaVozMs] sin voz,
 *   [FinDeNota.SIN_VOZ] (se descarta).
 * - Con voz detectada, [silencioMs] seguidos por debajo del umbral dan [FinDeNota.SILENCIO].
 * - A los [maximoMs] siempre [FinDeNota.MAXIMO].
 */
class DetectorFinDeNota(
    private val umbral: Int = UMBRAL,
    private val silencioMs: Long = SILENCIO_MS,
    private val esperaVozMs: Long = ESPERA_VOZ_MS,
    private val maximoMs: Long = LimitesRadio.MAX_DURACION_MS.toLong(),
) {
    private var hablo = false
    private var ultimaVozMs = 0L

    /** Registra la [amplitud] medida cuando llevamos [transcurridoMs] grabando y dice si hay que parar. */
    fun medir(
        amplitud: Int,
        transcurridoMs: Long,
    ): FinDeNota {
        if (amplitud >= umbral) {
            hablo = true
            ultimaVozMs = transcurridoMs
        }
        return when {
            transcurridoMs >= maximoMs -> FinDeNota.MAXIMO
            hablo && transcurridoMs - ultimaVozMs >= silencioMs -> FinDeNota.SILENCIO
            !hablo && transcurridoMs >= esperaVozMs -> FinDeNota.SIN_VOZ
            else -> FinDeNota.SIGUE
        }
    }

    /** `true` si ya se detectó voz. */
    val conVoz: Boolean get() = hablo

    companion object {
        /** Amplitud de pico (de 32767) a partir de la que hay voz: por encima del ruido de fondo de un coche o una moto. */
        const val UMBRAL = 1_800
        const val SILENCIO_MS = 1_500L
        const val ESPERA_VOZ_MS = 3_000L
    }
}
