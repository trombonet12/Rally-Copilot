package app.trombito.rallycopilot.motor.tramos

/**
 * Quién habla: el fantasma del RÉCORD (el chulo, picantón y faltón con gracia), el de la MEDIA (buena gente: anima,
 * felicita y quita hierro) o el de un AMIGO del grupo (pique entre colegas; quien lo muestra le añade su nombre).
 */
enum class QuienHabla { RECORD, MEDIA, AMIGO }

/** Mínimo entre dos comentarios del mismo tipo de un mismo fantasma (los eventos no lo usan). */
private const val ENFRIA_CURVA_MS = 40_000L
private const val ENFRIA_RECTA_MS = 60_000L
private const val ENFRIA_FRENADA_MS = 45_000L
private const val ENFRIA_VELOCIDAD_MS = 60_000L
private const val ENFRIA_LADO_MS = 60_000L

/**
 * Por qué habla un fantasma. [enfriamientoMs] es el tiempo mínimo entre dos comentarios del mismo motivo de un mismo
 * fantasma: los motivos de situación (curva, recta, frenada, velocidad, ir por delante o por detrás) se repetirían
 * cada pocos segundos sin él; los eventos (salida, meta, adelantamiento, sector) no lo necesitan (0).
 */
enum class MotivoCharla(
    val enfriamientoMs: Long = 0L,
) {
    /** Se da la salida. */
    SALIDA,

    /** Se cruza la meta. */
    META,

    /** El fantasma pasa al jugador (el delta cambia de negativo a positivo). */
    TE_ADELANTA,

    /** El jugador pasa al fantasma (el delta cambia de positivo a negativo). */
    LO_ADELANTAS,

    /** Se cierra un sector. */
    SECTOR,

    /** Lleva un rato callado. */
    RELLENO,

    /** El fantasma está tomando una curva. */
    CURVA(ENFRIA_CURVA_MS),

    /** El fantasma lleva un buen rato en recta. */
    RECTA(ENFRIA_RECTA_MS),

    /** El fantasma acaba de hacer una frenada fuerte. */
    FRENADA(ENFRIA_FRENADA_MS),

    /** El fantasma va muy rápido. */
    VELOCIDAD_ALTA(ENFRIA_VELOCIDAD_MS),

    /** El fantasma va despacio. */
    VELOCIDAD_BAJA(ENFRIA_VELOCIDAD_MS),

    /** El jugador lleva un rato por delante del fantasma. */
    POR_DELANTE(ENFRIA_LADO_MS),

    /** El jugador lleva un rato por detrás del fantasma. */
    POR_DETRAS(ENFRIA_LADO_MS),
}

/**
 * Las frases de los fantasmas, de pique entre colegas: vaciles y castizas, sin insultos fuertes ni nada ofensivo. Cada
 * pareja (quién, motivo, a tu favor) tiene muchas (de 14 a 25), cortas (caben en un bocadillo de dos líneas), para que
 * no se repitan en un buen rato. «A tu favor» solo distingue META y SECTOR: el fantasma pierde frente al jugador (pica
 * de vuelta o pone excusas) o gana (se pavonea). El récord pica y se pavonea; la media anima y felicita aunque gane; el
 * amigo es gamberro pero de colega (frases aún más cortas: el bocadillo lleva además su nombre). Las listas viven en
 * [FrasesRecord], [FrasesMedia] y [FrasesAmigo].
 */
object FrasesCharla {
    fun de(
        quien: QuienHabla,
        motivo: MotivoCharla,
        tuFavor: Boolean,
    ): List<String> =
        when (quien) {
            QuienHabla.RECORD -> FrasesRecord.de(motivo, tuFavor)
            QuienHabla.MEDIA -> FrasesMedia.de(motivo, tuFavor)
            QuienHabla.AMIGO -> FrasesAmigo.de(motivo, tuFavor)
        }
}
