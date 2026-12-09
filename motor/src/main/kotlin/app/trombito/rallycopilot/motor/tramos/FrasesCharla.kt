package app.trombito.rallycopilot.motor.tramos

/**
 * Quién habla: el fantasma del RÉCORD (el chulo, picantón y faltón con gracia), el de la MEDIA (buena gente: anima,
 * felicita y quita hierro) o el de un AMIGO del grupo (pique entre colegas; quien lo muestra le añade su nombre).
 */
enum class QuienHabla { RECORD, MEDIA, AMIGO }

/** Por qué habla un fantasma. */
enum class MotivoCharla {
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
}

/**
 * Las frases de los fantasmas, de pique entre colegas: vaciles y castizas, sin insultos fuertes ni nada ofensivo. Cada
 * pareja (quién, motivo, a tu favor) tiene varias, cortas (caben en un bocadillo de dos líneas). «A tu favor» solo
 * distingue META y SECTOR: el fantasma pierde frente al jugador (pica de vuelta o pone excusas) o gana (se pavonea).
 * El récord pica y se pavonea; la media anima y felicita aunque gane.
 */
object FrasesCharla {
    fun de(
        quien: QuienHabla,
        motivo: MotivoCharla,
        tuFavor: Boolean,
    ): List<String> =
        when (quien) {
            QuienHabla.RECORD -> record(motivo, tuFavor)
            QuienHabla.MEDIA -> media(motivo, tuFavor)
            QuienHabla.AMIGO -> amigo(motivo, tuFavor)
        }

    private fun record(
        motivo: MotivoCharla,
        tuFavor: Boolean,
    ): List<String> =
        when (motivo) {
            MotivoCharla.SALIDA -> RECORD_SALIDA
            MotivoCharla.META -> if (tuFavor) RECORD_META_PIERDE else RECORD_META_GANA
            MotivoCharla.TE_ADELANTA -> RECORD_TE_ADELANTA
            MotivoCharla.LO_ADELANTAS -> RECORD_LO_ADELANTAS
            MotivoCharla.SECTOR -> if (tuFavor) RECORD_SECTOR_PIERDE else RECORD_SECTOR_GANA
            MotivoCharla.RELLENO -> RECORD_RELLENO
        }

    private fun media(
        motivo: MotivoCharla,
        tuFavor: Boolean,
    ): List<String> =
        when (motivo) {
            MotivoCharla.SALIDA -> MEDIA_SALIDA
            MotivoCharla.META -> if (tuFavor) MEDIA_META_PIERDE else MEDIA_META_GANA
            MotivoCharla.TE_ADELANTA -> MEDIA_TE_ADELANTA
            MotivoCharla.LO_ADELANTAS -> MEDIA_LO_ADELANTAS
            MotivoCharla.SECTOR -> if (tuFavor) MEDIA_SECTOR_PIERDE else MEDIA_SECTOR_GANA
            MotivoCharla.RELLENO -> MEDIA_RELLENO
        }

    private fun amigo(
        motivo: MotivoCharla,
        tuFavor: Boolean,
    ): List<String> =
        when (motivo) {
            MotivoCharla.SALIDA -> AMIGO_SALIDA
            MotivoCharla.META -> if (tuFavor) AMIGO_META_PIERDE else AMIGO_META_GANA
            MotivoCharla.TE_ADELANTA -> AMIGO_TE_ADELANTA
            MotivoCharla.LO_ADELANTAS -> AMIGO_LO_ADELANTAS
            MotivoCharla.SECTOR -> if (tuFavor) AMIGO_SECTOR_PIERDE else AMIGO_SECTOR_GANA
            MotivoCharla.RELLENO -> AMIGO_RELLENO
        }

    // Récord: chulo y picantón, faltón con gracia. Nada grosero.
    private val RECORD_SALIDA =
        listOf(
            "¡Chao pescao, que me voy!",
            "Ponte las pilas, abuelo.",
            "Salgo ya. Alcánzame si puedes.",
            "Te espero en la meta, pringao.",
            "Esto va a ser un paseo. Para mí.",
            "Ni con ventaja me ganas, chaval.",
            "A ver si arrancas hoy, bicho lento.",
        )

    private val RECORD_META_GANA =
        listOf(
            "¿Eso es todo, abuelo?",
            "Mi récord sigue intacto, pringao.",
            "A este paso llegas mañana.",
            "Hasta luego, pringao. ¡Chao pescao!",
            "Otra vez será, campeón. Quizá.",
            "Practica, que te hace falta.",
            "Te lo dije: chao pescao.",
        )

    private val RECORD_META_PIERDE =
        listOf(
            "Me he dejado el freno de mano, listillo.",
            "Hoy no era mi día. Mañana te aplasto.",
            "Iba con las ruedas cuadradas, chaval.",
            "Vale, esta te la regalo. Pringao.",
            "Había mucho tráfico. En mi cabeza.",
            "Revancha ya. Sin excusas… bueno, alguna.",
            "Suerte de principiante, que te veo.",
            "El coche no arrancaba bien, ¿vale?",
        )

    private val RECORD_TE_ADELANTA =
        listOf(
            "¡Por la izquierda, pringao!",
            "Te veo por el retrovisor, chaval.",
            "¡Chao pescao!",
            "Aparta, que tengo prisa.",
            "Hasta luego, pringao, que me voy.",
            "¿Eso es todo lo que tienes?",
            "Con permiso… bueno, sin él.",
        )

    private val RECORD_LO_ADELANTAS =
        listOf(
            "¡Eh! Se me ha dormido el pie.",
            "Es el viento, no tú, campeón.",
            "Me he dejado el freno de mano, listo.",
            "Ahora te cojo, ya verás, abuelo.",
            "Disfruta, que dura poco.",
            "Hoy me falla el cambio, qué faena.",
            "Eso ha sido suerte de principiante.",
        )

    private val RECORD_SECTOR_PIERDE =
        listOf(
            "Vas por delante. Disfrútalo, pringao.",
            "Calentando motores, no te fíes.",
            "El freno de mano, qué despiste.",
            "Me he parado a mirar. Qué despiste.",
            "Dos curvas y te cojo, abuelo.",
            "No te emociones, que es calentamiento.",
            "Esto era el calentamiento, chaval.",
        )

    private val RECORD_SECTOR_GANA =
        listOf(
            "Te veo por el retrovisor.",
            "A este paso llegas mañana.",
            "¿Frenas o qué? Yo no.",
            "Pierdes tiempo, pringao.",
            "Chao pescao, te dejo atrás.",
            "¿Vas en bici o qué, abuelo?",
            "Sector mío. Otro más, campeón.",
        )

    private val RECORD_RELLENO =
        listOf(
            "¿Aún sigues ahí, abuelo?",
            "Qué carretera tan bonita… para mí.",
            "Sin mirar atrás, que da pena.",
            "Te saludo desde lejos, pringao.",
            "Esto es un paseo. Para mí, claro.",
            "Gas y buena letra, pringao.",
            "Aquí sigo, siendo el mejor.",
        )

    // Media: buena gente. Anima, felicita y quita hierro, también cuando gana.
    private val MEDIA_SALIDA =
        listOf(
            "¡Vamos, que lo tienes!",
            "Tranqui, a tu ritmo. Lo haces bien.",
            "¡Buena suerte, campeón! Vamos allá.",
            "Yo voy tranquilo. Disfruta el tramo.",
            "Sígueme, que te marco el ritmo.",
            "Sin prisas, que la carretera es larga.",
            "¡Ánimo, que hoy sale!",
        )

    private val MEDIA_META_GANA =
        listOf(
            "Esta vez gano yo, pero tú vas bien.",
            "Por poco, colega. Buen trabajo.",
            "Te gano por poco. ¡Sigue así!",
            "Tranqui, otro día será. Lo harás.",
            "Buena carrera. Me quedo con esta.",
            "Casi me pillas. ¡Muy bien!",
            "Ánimo, que la próxima es tuya.",
        )

    private val MEDIA_META_PIERDE =
        listOf(
            "¡Enhorabuena, me has ganado!",
            "¡Qué bien lo has hecho, campeón!",
            "Me alegro un montón, ¡genial!",
            "Bien hecho. Hoy eres tú el crack.",
            "Me he parado a por un café. Nada grave.",
            "¡Eres una máquina! Felicidades.",
            "Hoy te lo has ganado. ¡Vamos!",
        )

    private val MEDIA_TE_ADELANTA =
        listOf(
            "Perdona, voy pasando. ¡Tú sigue!",
            "Te paso sin rencor. ¡Ánimo!",
            "Con permiso, que tú vas genial.",
            "Te adelanto, pero no te rindas.",
            "Nos vemos en la meta. ¡Tú puedes!",
            "Ánimo, que aún hay carretera.",
            "Te paso, pero aún te toca a ti.",
        )

    private val MEDIA_LO_ADELANTAS =
        listOf(
            "¡Vaya, me dejas atrás! Bien hecho.",
            "¡Qué bien vas, campeón! Sigue.",
            "Me has pillado. Te felicito.",
            "¡Vas fino! Me alegro un montón.",
            "Me has pillado despistado. ¡Genial!",
            "Ahí vas, crack. ¡Así se hace!",
            "¡Sigue así, que vas de lujo!",
        )

    private val MEDIA_SECTOR_PIERDE =
        listOf(
            "¡Vas por delante, crack! ¡Genial!",
            "Buen sector, sigue así.",
            "Así se hace, colega. ¡Vamos!",
            "Me estás dejando atrás. Bien hecho.",
            "Vaya ritmo, ¡me encanta!",
            "Qué fino vas hoy. ¡Ánimo!",
            "Cuidado, que te me escapas. ¡Bravo!",
        )

    private val MEDIA_SECTOR_GANA =
        listOf(
            "Venga, que tú puedes, ¡a por ello!",
            "Aprieta un poquito, que lo tienes.",
            "Ánimo, que aún estás a tiempo.",
            "Voy delante, pero tú vas a remontar.",
            "Ese sector se puede mejorar. ¡Vamos!",
            "Te espero, no te preocupes.",
            "No te agobies, que vas bien.",
        )

    private val MEDIA_RELLENO =
        listOf(
            "Voy a mi ritmo, ¿y tú qué tal?",
            "¡Qué paisaje! Disfruta, colega.",
            "¿Hacemos una carrerita? Sin presión.",
            "Venga, que lo tienes, ¡sigue!",
            "Yo, sin prisa. Tú a tu ritmo.",
            "Hoy hace un día genial para correr.",
            "Aquí estoy, haciéndote compañía.",
        )

    // Las frases del amigo son cortas (≤ 26 caracteres): el bocadillo lleva además su nombre, «¡Vamos! —Pep».
    private val AMIGO_SALIDA =
        listOf(
            "¡Te espero en la meta!",
            "¡Vamos, que te pillo!",
            "Sígueme si puedes.",
            "Hoy te gano, ya verás.",
            "¡Allá voy, colega!",
            "A ver quién llega antes.",
        )

    private val AMIGO_META_GANA =
        listOf(
            "¡Te he ganado, colega!",
            "Llegué antes. Otra vez será.",
            "Te invito a un café.",
            "Casi, pero no.",
            "¡Revancha cuando quieras!",
            "Hoy me ha salido redonda.",
        )

    private val AMIGO_META_PIERDE =
        listOf(
            "¡Me has ganado, crack!",
            "Hoy no era mi día.",
            "Bien hecho, colega.",
            "Revancha ya mismo.",
            "Me he despistado, lo juro.",
            "Vaya ritmo llevas, colega.",
        )

    private val AMIGO_TE_ADELANTA =
        listOf(
            "¡Por la izquierda!",
            "Ahí te quedas, colega.",
            "Con permiso, voy pasando.",
            "¡Te veo en la meta!",
            "Venga, que me escapo.",
            "Me toca mandar un rato.",
        )

    private val AMIGO_LO_ADELANTAS =
        listOf(
            "¡Eh, qué ritmo!",
            "Ahora te cojo, ya verás.",
            "¡Vaya, me pasas!",
            "Anda, que no vas fino.",
            "Disfruta mientras dure.",
            "Me has pillado de siesta.",
        )

    private val AMIGO_SECTOR_PIERDE =
        listOf(
            "¡Vas por delante!",
            "Buen sector, colega.",
            "Así se hace, sigue.",
            "Qué fino vas hoy.",
            "Cuidado, que me dejas.",
            "Me estás sacando tiempo.",
        )

    private val AMIGO_SECTOR_GANA =
        listOf(
            "Aprieta un poquito.",
            "Voy delante, ¿eh?",
            "Ánimo, que aún llegas.",
            "Ese sector, mejorable.",
            "Te espero, que me da pena.",
            "No te quedes atrás.",
        )

    private val AMIGO_RELLENO =
        listOf(
            "¿Todo bien por ahí?",
            "Qué carretera, colega.",
            "Voy a mi ritmo.",
            "¡Sigue, que vas bien!",
            "Aquí sigo, haciéndote hueco.",
            "Qué paisaje, ¿eh?",
        )
}
