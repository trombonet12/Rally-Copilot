package app.trombito.rallycopilot.motor.tramos

/**
 * Quién habla: el fantasma del RÉCORD (el chulo), el de la MEDIA (vacila, pero de buen rollo) o el de un AMIGO del
 * grupo (pique entre colegas; quien lo muestra le añade su nombre).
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

    private val RECORD_SALIDA =
        listOf(
            "¡Chao pescao, que me voy!",
            "Ponte las pilas, abuelo.",
            "Salgo ya. Alcánzame si puedes.",
            "Te espero en la meta, pringao.",
            "Esto va a ser rápido. Para mí.",
            "Ni con ventaja me ganas.",
            "A ver si arrancas hoy.",
        )

    private val MEDIA_SALIDA =
        listOf(
            "¡Vamos allá, campeón!",
            "Yo salgo tranquilo, ¿y tú?",
            "Venga, que tú puedes… o no.",
            "Sígueme, que te enseño el camino.",
            "Tranqui, no pienso correr. Mucho.",
            "A ver quién llega antes, colega.",
            "Arranca ya, que me aburro.",
        )

    private val RECORD_META_GANA =
        listOf(
            "¿Eso es todo, abuelo?",
            "Mi récord sigue intacto.",
            "A este paso llegas mañana.",
            "Hasta luego, pringao.",
            "Otra vez será, campeón.",
            "Practica, que te hace falta.",
            "Te lo dije: chao pescao.",
        )

    private val RECORD_META_PIERDE =
        listOf(
            "Me he dejado el freno de mano.",
            "Hoy no era mi día.",
            "Iba con las ruedas cuadradas.",
            "Vale, esta te la regalo.",
            "Había mucho tráfico. En mi cabeza.",
            "Revancha ya. Sin excusas.",
            "Suerte de principiante.",
            "El coche no arrancaba bien.",
        )

    private val MEDIA_META_GANA =
        listOf(
            "Ni a la media llegas, colega.",
            "Tranqui, otro día será.",
            "Te he ganado… sin querer.",
            "Venga, que casi.",
            "La media te manda un saludo.",
            "Más lento que yo. Es un logro.",
        )

    private val MEDIA_META_PIERDE =
        listOf(
            "¡Vale, me has ganado!",
            "Hoy iba con el piloto automático.",
            "Me he distraído con el paisaje.",
            "Bien, pero no te acostumbres.",
            "Me he parado a por un café.",
            "Anda, que no ibas mal.",
        )

    private val RECORD_TE_ADELANTA =
        listOf(
            "¡Por la izquierda, pringao!",
            "Te veo por el retrovisor.",
            "¡Chao pescao!",
            "Aparta, que tengo prisa.",
            "Hasta luego, Lucas.",
            "¿Eso es todo lo que tienes?",
            "Con permiso… bueno, sin él.",
        )

    private val MEDIA_TE_ADELANTA =
        listOf(
            "Perdona, voy pasando.",
            "Te adelanto, sin rencor.",
            "¡Yuhu! Te paso por la derecha.",
            "Venga, que tú puedes… o no.",
            "Con permiso, colega.",
            "Nos vemos en la meta.",
            "Ahí te quedas, campeón.",
        )

    private val RECORD_LO_ADELANTAS =
        listOf(
            "¡Eh! Se me ha dormido el pie.",
            "Es el viento, no tú.",
            "Me he dejado el freno de mano.",
            "Ahora te cojo, ya verás.",
            "Disfruta, que dura poco.",
            "Hoy me falla el cambio.",
            "Eso ha sido suerte.",
        )

    private val MEDIA_LO_ADELANTAS =
        listOf(
            "¡Vaya! Me dejas atrás.",
            "Anda, que no corres ni nada.",
            "Me despisté con el paisaje.",
            "Bien, pero no te lo creas.",
            "Guay, me has pillado de siesta.",
            "Ahí vas, crack. De momento.",
            "Qué prisas, colega.",
        )

    private val RECORD_SECTOR_PIERDE =
        listOf(
            "Vas por delante. Disfrútalo.",
            "Calentando motores, no te fíes.",
            "El freno de mano, qué despiste.",
            "Es que me he parado a mirar.",
            "Dos curvas y te cojo.",
            "No te emociones, abuelo.",
            "Esto era el calentamiento.",
        )

    private val RECORD_SECTOR_GANA =
        listOf(
            "Te veo por el retrovisor.",
            "A este paso llegas mañana.",
            "¿Frenas o qué? Yo no.",
            "Pierdes tiempo, pringao.",
            "Chao pescao, te dejo atrás.",
            "¿Vas en bici o qué?",
            "Sector mío. Otro más.",
        )

    private val MEDIA_SECTOR_PIERDE =
        listOf(
            "¡Vas por delante, crack!",
            "Buen sector, sigue así.",
            "Así se hace, colega.",
            "Me estás dejando atrás.",
            "Vaya ritmo, ¿eh?",
            "Qué fino vas hoy.",
            "Cuidado, que te me escapas.",
        )

    private val MEDIA_SECTOR_GANA =
        listOf(
            "Venga, que tú puedes… o no.",
            "Aprieta un poquito, colega.",
            "Ánimo, que aún estás a tiempo.",
            "Voy delante, pero sin prisa.",
            "Ese sector, mejorable.",
            "Te espero, que me da pena.",
            "Cuidado, que me estás perdiendo.",
        )

    private val RECORD_RELLENO =
        listOf(
            "¿Aún sigues ahí, abuelo?",
            "Qué carretera tan bonita… para mí.",
            "Sin mirar atrás, que da pena.",
            "Te saludo desde lejos.",
            "Esto es un paseo.",
            "Gas y buena letra, pringao.",
            "Aquí sigo, siendo el mejor.",
        )

    private val MEDIA_RELLENO =
        listOf(
            "Voy a mi ritmo, ¿y tú?",
            "Qué paisaje, colega.",
            "¿Hacemos una carrerita?",
            "Venga, que tú puedes… o no.",
            "Yo, ni prisa ni pausa.",
            "Hoy hace un día para correr.",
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
