package app.trombito.rallycopilot.motor.tramos

/**
 * Frases de un AMIGO del grupo: gamberro pero de colega. Muy cortas (de 30 caracteres como mucho): el bocadillo lleva
 * además su nombre, «¡Vamos! —Pep».
 */
internal object FrasesAmigo {
    fun de(
        motivo: MotivoCharla,
        tuFavor: Boolean,
    ): List<String> =
        when (motivo) {
            MotivoCharla.META -> if (tuFavor) META_PIERDE else META_GANA
            MotivoCharla.SECTOR -> if (tuFavor) SECTOR_PIERDE else SECTOR_GANA
            else -> DEL_MOTIVO.getValue(motivo)
        }

    private val SALIDA =
        listOf(
            "¡Te espero en la meta!",
            "¡Vamos, que te pillo!",
            "Sígueme si puedes.",
            "Hoy te gano, ya verás.",
            "¡Allá voy, colega!",
            "A ver quién llega antes.",
            "¡Gas, que nos vamos!",
            "Hoy me toca ganar, crack.",
            "¿Listo? ¡Yo más!",
            "Pica, pica, que arranco.",
            "Que empiece la fiesta.",
            "Apuesto una caña a que gano.",
            "Cuidado, que salgo volando.",
            "¡Vamos, tronco, que es hoy!",
            "Ni lo sueñes, colega.",
            "A por todas, que lo flipas.",
            "Ya estoy aquí, ¡a rodar!",
            "Te voy a hacer sudar.",
            "Voy a darte guerra, ¿eh?",
            "¡Arrancando, campeón!",
        )

    private val META_GANA =
        listOf(
            "¡Te he ganado, colega!",
            "Llegué antes. Otra vez será.",
            "Te invito a un café.",
            "Casi, pero no.",
            "¡Revancha cuando quieras!",
            "Hoy me ha salido redonda.",
            "Me debes una caña, crack.",
            "Primero, y sin sudar.",
            "La próxima, un poco más.",
            "Anda, no llores, colega.",
            "Te toca invitar, campeón.",
            "Un día lo consigues, ¿eh?",
            "¡Qué gustazo ganarte!",
            "Cuenta hasta tres y revancha.",
            "Me quedo con la gloria.",
            "¡Y yo que pensaba perder!",
            "Esto se merece una foto.",
            "Ha estado reñido, ¿eh?",
            "Hoy mandaba yo, colega.",
            "Qué bonito ha sido ganar.",
        )

    private val META_PIERDE =
        listOf(
            "¡Me has ganado, crack!",
            "Hoy no era mi día.",
            "Bien hecho, colega.",
            "Revancha ya mismo.",
            "Me he despistado, lo juro.",
            "Vaya ritmo llevas, colega.",
            "¡Qué máquina! Me rindo.",
            "Te debo una caña, crack.",
            "Me has dado un baño.",
            "Vale, esta es tuya.",
            "Se me ha dormido el pie.",
            "Enhorabuena, bicho.",
            "¡Y yo que me veía ganador!",
            "Mañana te la devuelvo.",
            "Tú has volado, colega.",
            "Esto pide revancha ya.",
            "Me callas la boca, ¡bravo!",
            "Hoy te lo has ganado.",
            "Qué envidia me das.",
            "Que conste que me dejé.",
        )

    private val TE_ADELANTA =
        listOf(
            "¡Por la izquierda!",
            "Ahí te quedas, colega.",
            "Con permiso, voy pasando.",
            "¡Te veo en la meta!",
            "Venga, que me escapo.",
            "Me toca mandar un rato.",
            "¡Ahí te dejo, campeón!",
            "Pasando, pasando, ¡ciao!",
            "¡Hasta luego, Lucas!",
            "Mírame desde atrás, ¿eh?",
            "¡Cuidado, que paso!",
            "¡Sitio, que llego!",
            "Te pillo y te paso.",
            "No me sigas, que te pierdes.",
            "Qué rico se ve desde aquí.",
            "Hoy vuelo, colega.",
            "Gracias por el sitio.",
            "Te saludo desde delante.",
            "Apártate, que llevo prisa.",
            "¿Me dejas pasar? ¡Gracias!",
        )

    private val LO_ADELANTAS =
        listOf(
            "¡Eh, qué ritmo!",
            "Ahora te cojo, ya verás.",
            "¡Vaya, me pasas!",
            "Anda, que no vas fino.",
            "Disfruta mientras dure.",
            "Me has pillado de siesta.",
            "¡Eso es trampa, colega!",
            "¡Qué bestia, me has pasado!",
            "Ahora vuelvo a por ti.",
            "Menuda estela me dejas.",
            "¡Vamos, que te sigo!",
            "Me has sorprendido, crack.",
            "¡Eh, espera, que voy!",
            "Guárdame el sitio, tronco.",
            "Qué rápido, qué fiera.",
            "No te relajes, ¿eh?",
            "Me dejo, que lo sepas.",
            "¡Esto no se queda así!",
            "Guay, ahora te persigo.",
            "Muy bien, ¡pero ya voy!",
        )

    private val SECTOR_PIERDE =
        listOf(
            "¡Vas por delante!",
            "Buen sector, colega.",
            "Así se hace, sigue.",
            "Qué fino vas hoy.",
            "Cuidado, que me dejas.",
            "Me estás sacando tiempo.",
            "Ese sector, para ti.",
            "¡Qué manera de rodar!",
            "Anda, qué bien vas.",
            "Me has dejado atrás ahí.",
            "Eres un crack, ¡sigue!",
            "Vale, uno para ti.",
            "Mira que eres bueno.",
            "Qué trazadas, colega.",
            "No te flipes, que voy.",
            "Me has hecho sudar.",
            "Buen ritmo, tronco.",
            "Esto se pone interesante.",
            "A ver el siguiente, ¿eh?",
            "Te lo has ganado.",
        )

    private val SECTOR_GANA =
        listOf(
            "Aprieta un poquito.",
            "Voy delante, ¿eh?",
            "Ánimo, que aún llegas.",
            "Ese sector, mejorable.",
            "Te espero, que me da pena.",
            "No te quedes atrás.",
            "Ese sector, mío.",
            "¿Te has dormido, colega?",
            "Venga, que no muerdo.",
            "Te saco ventaja, ¡pica!",
            "¡Más gas, hombre!",
            "Qué fácil me lo pones.",
            "Voy cómodo, ¿y tú?",
            "Un poco de ritmo, ¿no?",
            "Así no me alcanzas.",
            "Yo aquí, tú por allá.",
            "Mira cómo se hace.",
            "Ven a por mí, crack.",
            "¡Que no llegas, colega!",
            "Ánimo, que se puede.",
        )

    private val RELLENO =
        listOf(
            "¿Todo bien por ahí?",
            "Qué carretera, colega.",
            "Voy a mi ritmo.",
            "¡Sigue, que vas bien!",
            "Aquí sigo, haciéndote hueco.",
            "Qué paisaje, ¿eh?",
            "¿Ya te has cansado?",
            "Qué rico se conduce hoy.",
            "Esto es vida, colega.",
            "¿Qué tal el coche?",
            "Menudo tramo, ¿eh?",
            "Me suenan las tripas.",
            "¿Paramos por un bocata?",
            "Canta conmigo, crack.",
            "Hoy la carretera es nuestra.",
            "Dale caña, que te veo.",
            "Qué buena compañía, tronco.",
            "Pasándolo en grande.",
            "Vaya día más bueno.",
            "Voy con música, ¿y tú?",
        )

    private val CURVA =
        listOf(
            "¡Curva, curva, agárrate!",
            "Esta me la sé de memoria.",
            "¡Qué trazada, colega!",
            "Por dentro, por dentro.",
            "A ver cómo entras tú.",
            "Giro de campeón, ¿eh?",
            "Mira cómo cierro.",
            "Curvita fácil, tronco.",
            "¡Uy, qué cerrada!",
            "Cuidado, que patina.",
            "Abre ojos, que se tuerce.",
            "Dale al volante, crack.",
            "¡Ahí va! Cerrando.",
            "Qué bien se gira hoy.",
        )

    private val RECTA =
        listOf(
            "Recta, ¡a disfrutar, colega!",
            "¡Gas! Que no hay curvas.",
            "Esto es una pista, ¿no?",
            "Qué rectón, madre mía.",
            "Mira cómo vuela, tronco.",
            "A estirar las piernas.",
            "Pisando fuerte, ¿eh?",
            "Larga y sin trampa.",
            "Aquí se separa el talento.",
            "Qué aburrida, ¿verdad?",
            "Hora de la canción, colega.",
            "Recta: modo avión activado.",
            "Acelera, que no pasa nada.",
            "Qué gusto de recta.",
        )

    private val FRENADA =
        listOf(
            "¡Uf, qué frenazo!",
            "Frenando, ¡que viene!",
            "¡Cuidado con las ruedas!",
            "Pie al freno, tronco.",
            "¡Qué frenada, colega!",
            "Casi me paso, ¿eh?",
            "Pisa, que viene curva.",
            "Huele a goma quemada.",
            "¡Clavo el freno ya!",
            "Eso ha sido justito.",
            "Menudo susto, crack.",
            "Frenada de campeón.",
            "Con freno y con arte.",
            "¡Ay, ay, ay, qué curva!",
        )

    private val VELOCIDAD_ALTA =
        listOf(
            "¡Esto vuela, colega!",
            "Voy como una bala.",
            "¡Hasta me despeino!",
            "Qué velocidad, tronco.",
            "A tope, ¡y sin miedo!",
            "Esto va solo, ¿eh?",
            "Ni mi sombra me alcanza.",
            "Mírame, que me escapo.",
            "¡Viento en la cara!",
            "Qué gustazo ir así.",
            "El coche pide más.",
            "Vamos como el rayo.",
            "Más rápido que el WiFi.",
            "Vuelo, ¡pero con cabeza!",
        )

    private val VELOCIDAD_BAJA =
        listOf(
            "¿Vamos de paseo, tronco?",
            "Qué calma, colega.",
            "Voy a paso de tortuga.",
            "Despacito, que no hay prisa.",
            "Ritmo vermut, amigo.",
            "Esto es un paseo.",
            "Hasta un tractor me pasa.",
            "Tranquilo, sin prisa.",
            "Disfrutando del paisaje.",
            "Voy lento, ¿qué pasa?",
            "A mi ritmo, y a lo mío.",
            "Hoy toca ir tranquilo.",
            "Ni una prisa, crack.",
            "Modo domingo activado.",
        )

    private val POR_DELANTE =
        listOf(
            "Vas delante, ¡qué crack!",
            "Qué bien vas, tronco.",
            "Primero tú, ¡pero ya voy!",
            "Te sigo de cerca.",
            "Vas fino, colega.",
            "Te tengo en el punto de mira.",
            "Dale, dale, ¡que vas bien!",
            "Delante vas, no aflojes.",
            "Aguanta, que te aprieto.",
            "Mantén la ventaja, ¿eh?",
            "Qué rabia, vas por delante.",
            "Ni un paso atrás, crack.",
            "Me tienes sudando, tronco.",
            "Hoy vuelas, colega.",
        )

    private val POR_DETRAS =
        listOf(
            "Te veo ahí detrás, colega.",
            "¿Dónde andas, crack?",
            "Cuando quieras, te espero.",
            "Venga, que no estás lejos.",
            "Delante voy, ¡alcánzame!",
            "Mírame, que no me ves.",
            "Qué solo me siento.",
            "¡Tú puedes, tronco!",
            "Aprieta, que me escapo.",
            "Hoy te toca perseguirme.",
            "Voy cómodo aquí delante.",
            "Ven a por mí.",
            "Un poquito más y llegas.",
            "No me pierdas de vista.",
        )

    /** Las frases de los motivos que no dependen de a favor de quién se dicen. */
    private val DEL_MOTIVO =
        mapOf(
            MotivoCharla.SALIDA to SALIDA,
            MotivoCharla.TE_ADELANTA to TE_ADELANTA,
            MotivoCharla.LO_ADELANTAS to LO_ADELANTAS,
            MotivoCharla.RELLENO to RELLENO,
            MotivoCharla.CURVA to CURVA,
            MotivoCharla.RECTA to RECTA,
            MotivoCharla.FRENADA to FRENADA,
            MotivoCharla.VELOCIDAD_ALTA to VELOCIDAD_ALTA,
            MotivoCharla.VELOCIDAD_BAJA to VELOCIDAD_BAJA,
            MotivoCharla.POR_DELANTE to POR_DELANTE,
            MotivoCharla.POR_DETRAS to POR_DETRAS,
        )
}
