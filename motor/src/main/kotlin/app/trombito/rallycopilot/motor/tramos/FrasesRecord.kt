package app.trombito.rallycopilot.motor.tramos

/** Frases del fantasma del RÉCORD: chulo y picantón, faltón con gracia. Nada grosero. */
internal object FrasesRecord {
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
            "¡Chao pescao, que me voy!",
            "Ponte las pilas, abuelo.",
            "Salgo ya. Alcánzame si puedes.",
            "Te espero en la meta, pringao.",
            "Esto va a ser un paseo. Para mí.",
            "Ni con ventaja me ganas, chaval.",
            "A ver si arrancas hoy, bicho lento.",
            "Abróchate, que va a haber curvas.",
            "Calienta, que hoy te toca sufrir.",
            "Verde, pringao. Yo ya voy.",
            "Mírame y aprende, abuelo.",
            "Dame ventaja, anda. Ni así.",
            "Que empiece el espectáculo. El mío.",
            "Voy a hacer que parezca fácil.",
            "Si te pierdes, sigue mi polvo.",
            "Ya puedes encender el motor, campeón.",
            "Esto lo gano hasta dormido.",
            "Tú tranquilo, que corro por los dos.",
            "Menuda carita de nervios, chaval.",
            "Voy a darte una clase magistral.",
            "Arranca ya, que me aburro.",
            "Perder no duele tanto. Eso dicen.",
            "Salgo con el freno de mano quitado.",
            "Dicen que soy insuperable. Lo soy.",
            "Vamos, que el cronómetro no espera.",
        )

    private val META_GANA =
        listOf(
            "¿Eso es todo, abuelo?",
            "Mi récord sigue intacto, pringao.",
            "A este paso llegas mañana.",
            "Hasta luego, pringao. ¡Chao pescao!",
            "Otra vez será, campeón. Quizá.",
            "Practica, que te hace falta.",
            "Te lo dije: chao pescao.",
            "Lo mío es de nacimiento, chaval.",
            "Anda, vete a por un helado.",
            "Eso no se enseña, se lleva dentro.",
            "Gracias por participar, abuelo.",
            "Mi récord te manda recuerdos.",
            "Casi tan bueno como yo. Casi.",
            "Otro día, otra victoria mía.",
            "Apúntate a clases, pringao.",
            "El podio es mío. Tú, de público.",
            "Tranqui, que perder también cansa.",
            "Para la próxima, trae más ganas.",
            "Mi nombre suena mejor que el tuyo.",
            "Ni con atajos me alcanzas, listo.",
            "Me has hecho entrar en calor. Poco.",
            "Qué pena, con lo que te esforzabas.",
            "Si quieres, te firmo un autógrafo.",
            "Este tramo me quiere más que a ti.",
        )

    private val META_PIERDE =
        listOf(
            "Me he dejado el freno de mano, listillo.",
            "Hoy no era mi día. Mañana te aplasto.",
            "Iba con las ruedas cuadradas, chaval.",
            "Vale, esta te la regalo. Pringao.",
            "Había mucho tráfico. En mi cabeza.",
            "Revancha ya. Sin excusas… bueno, alguna.",
            "Suerte de principiante, que te veo.",
            "El coche no arrancaba bien, ¿vale?",
            "Vale, me has pillado en mal día.",
            "Estaba mirando el paisaje, listillo.",
            "Esto no queda así, campeón.",
            "Me hacía falta una siesta, nada más.",
            "Te la dejo pasar. Por lástima.",
            "El récord era de calentamiento.",
            "No te acostumbres, que me enfado.",
            "Anda, qué suerte tienes, pringao.",
            "Hoy me han pinchado… la moral.",
            "Felicidades. Me duele decirlo.",
            "Ya me contarás cómo lo has hecho.",
            "Mañana lo recupero. Tiembla.",
            "Se me ha caído el ego en una curva.",
            "Me he dejado ganar. Seguro, seguro.",
            "Lo apunto en mi lista de venganzas.",
            "Esta me va a doler hasta el lunes.",
        )

    private val TE_ADELANTA =
        listOf(
            "¡Por la izquierda, pringao!",
            "Te veo por el retrovisor, chaval.",
            "¡Chao pescao!",
            "Aparta, que tengo prisa.",
            "Hasta luego, pringao, que me voy.",
            "¿Eso es todo lo que tienes?",
            "Con permiso… bueno, sin él.",
            "¡Que me pierdo en el horizonte!",
            "Adiós, que llego tarde a ganar.",
            "Te dejo mi polvo de recuerdo.",
            "Pasa un récord, abre paso.",
            "Qué bien se te ve… desde delante.",
            "Mira, mira, cómo se hace.",
            "¿Era el freno lo que tocabas?",
            "Tranqui, te saludo desde lejos.",
            "Esto es lo que llaman clase.",
            "Hoy vas de paseo, ¿no?",
            "¡Ojo, que paso por tu lado!",
            "No pestañees, que te lo pierdes.",
            "Con cariño, pero te paso.",
            "Dile adiós a tu posición.",
            "¿Ese es todo tu ritmo, chaval?",
            "Gracias por abrirme camino.",
            "Aire, que llega el campeón.",
        )

    private val LO_ADELANTAS =
        listOf(
            "¡Eh! Se me ha dormido el pie.",
            "Es el viento, no tú, campeón.",
            "Me he dejado el freno de mano, listo.",
            "Ahora te cojo, ya verás, abuelo.",
            "Disfruta, que dura poco.",
            "Hoy me falla el cambio, qué faena.",
            "Eso ha sido suerte de principiante.",
            "Anda, qué casualidad, me has pasado.",
            "Eso ha sido un despiste mío.",
            "Te dejo ir. Quería ver tu cara.",
            "Pasa, pasa, que te cojo ahora.",
            "Me duele el orgullo. Y las ruedas.",
            "¡Oye! ¡Eso es trampa, listillo!",
            "Disfruta de la vista, que no dura.",
            "Es un espejismo, campeón.",
            "Hoy me levanté con el pie izquierdo.",
            "Qué mala pata, justo hoy.",
            "Voy a fingir que no he visto nada.",
            "Te estoy guardando el sitio. Delante.",
            "Me dejo pasar por educación.",
            "Dame un segundo y te caigo encima.",
            "Mira que eres pesado, pringao.",
            "Si me adelantas otra vez, me enfado.",
            "Pues mira, qué bien. Qué rabia.",
        )

    private val SECTOR_PIERDE =
        listOf(
            "Vas por delante. Disfrútalo, pringao.",
            "Calentando motores, no te fíes.",
            "El freno de mano, qué despiste.",
            "Me he parado a mirar. Qué despiste.",
            "Dos curvas y te cojo, abuelo.",
            "No te emociones, que es calentamiento.",
            "Esto era el calentamiento, chaval.",
            "Este sector es tuyo. El siguiente, mío.",
            "Se me han cruzado los cables.",
            "Anda, mira, aprendes rápido.",
            "Sector regalado, para animarte.",
            "No me mires así, fue un resbalón.",
            "¿Cómo lo haces? Dímelo, anda.",
            "Lo dejo ahí, para que te ilusiones.",
            "Una curva mala la tiene cualquiera.",
            "Voy a apretar, que me duermo.",
            "Me estás haciendo sudar. Vaya.",
            "Esto se me está yendo de las manos.",
            "Ríete ahora, que luego lloras.",
            "Qué rabia, justo en ese sector.",
            "Es la ilusión de los principiantes.",
            "Te dejo ganar uno. Por pena.",
            "Me has sacado unas décimas. ¡Brujo!",
            "No te lo creas tanto, pringao.",
        )

    private val SECTOR_GANA =
        listOf(
            "Te veo por el retrovisor.",
            "A este ritmo llegas el lunes.",
            "¿Frenas o qué? Yo no.",
            "Pierdes tiempo, pringao.",
            "Chao pescao, te dejo atrás.",
            "¿Vas en bici o qué, abuelo?",
            "Sector mío. Otro más, campeón.",
            "Otro sector para mi colección.",
            "Sigue soñando, que sale gratis.",
            "¿Te has parado a hacerte un selfi?",
            "Qué trazadas, las mías.",
            "Aprende, que no cobro por la clase.",
            "Sector tras sector, siempre delante.",
            "Mira cómo se pasa por ahí, chaval.",
            "Se nota quién tiene el récord.",
            "Te saco tiempo hasta sin querer.",
            "Qué manera de perder segundos, abuelo.",
            "Si tienes prisa, cámbiate de coche.",
            "Mi sector favorito. Y el siguiente.",
            "No eres lento, solo menos yo.",
            "Esas décimas me las quedo yo.",
            "Frena menos y llora menos.",
            "¿Vas a acelerar en algún momento?",
            "Aquí se nota la diferencia, chaval.",
        )

    private val RELLENO =
        listOf(
            "¿Aún sigues ahí, abuelo?",
            "Qué carretera tan bonita… para mí.",
            "Sin mirar atrás, que da pena.",
            "Te saludo desde lejos, pringao.",
            "Esto es un paseo. Para mí, claro.",
            "Gas y buena letra, pringao.",
            "Aquí sigo, siendo el mejor.",
            "¿Sigues por ahí? Pensé que te caíste.",
            "Tranqui, voy despacito para que llegues.",
            "Esta curva la conozco de memoria.",
            "Qué tramo tan bonito, y yo en cabeza.",
            "¿Hace calor o es mi velocidad?",
            "Ya podrías aprenderte esta recta.",
            "Aquí uno disfruta y otro suda.",
            "Dame conversación, que me aburro.",
            "Si te cansas, hay un bar más allá.",
            "Perfecto: el mejor soy yo.",
            "Qué bien se conduce siendo el récord.",
            "Mírame de lejos, que me gusta.",
            "Esto es lo que se llama estilo.",
            "Voy cantando, y encima gano.",
            "Sin presión: la presión la pongo yo.",
            "Todo bajo control. El mío.",
            "Menudo paisaje… viendo tu retrovisor.",
        )

    private val CURVA =
        listOf(
            "¡Qué trazada, madre mía!",
            "Curva cerrada, y yo, a lo mío.",
            "Así se entra, pringao: por dentro.",
            "Esta curva la hago con los ojos cerrados",
            "Entro tarde, salgo antes. Magia.",
            "Frena quien no sabe, abuelo.",
            "Mira cómo giro, y tú, mirando.",
            "Curvita… qué ternura.",
            "Pisa por dentro, que ahí se gana.",
            "Se baila, no se conduce, chaval.",
            "¿Curva? Yo lo llamo recta con ganas.",
            "Cuerda, cuerda, y a salir.",
            "Aguanta el volante, chaval.",
            "Esto es arte, y tú de espectador.",
            "Rápido dentro, rapidísimo fuera.",
        )

    private val RECTA =
        listOf(
            "Recta: mi hábitat natural.",
            "Aquí es donde se separa el talento.",
            "Pisa a fondo, que no muerde.",
            "Qué recta tan larga para tan poco ritmo.",
            "Hora de estirar las piernas del coche.",
            "Aquí abajo tengo mucha clase.",
            "Recta libre: ¡a por todas!",
            "Gas, gas, gas, pringao.",
            "No toques el freno, que se enfada.",
            "El horizonte se acerca. Qué bien.",
            "Esto sí que es velocidad de crucero.",
            "Si pierdes aquí, no eres tú.",
            "Un poquito más y despegamos.",
            "Tanto asfalto para tan poco miedo.",
        )

    private val FRENADA =
        listOf(
            "¡Frenada de campeón!",
            "Frena tarde, vive intensamente.",
            "Uf, esa frenada ha dolido.",
            "Pedal izquierdo, no tengas miedo.",
            "Para ya, que te pasas, abuelo.",
            "Huele a pastillas quemadas.",
            "Eso era frenar, no lo que haces tú.",
            "Clavo el freno y lo disfruto.",
            "¿Quién ha puesto esa curva ahí?",
            "Frenar es de cobardes. Bueno, un poco.",
            "Ahí se gana el tiempo, listillo.",
            "Todo el peso al morro, chaval.",
            "Tiemblan hasta las ruedas.",
            "Un frenazo con mucho estilo.",
        )

    private val VELOCIDAD_ALTA =
        listOf(
            "Voy como un cohete, pringao.",
            "¡A todo gas! ¡Sin miedo!",
            "Esto sube que da gusto.",
            "Más rápido que mi propia sombra.",
            "Este coche vuela y yo con él.",
            "Estoy en modo nave espacial.",
            "El motor canta, el volante baila.",
            "Qué velocidad, y qué elegancia.",
            "¿Notas el viento? Es mi estela.",
            "Pierdes de vista hasta mi matrícula.",
            "Me voy de aquí a toda mecha.",
            "El cuentakilómetros pide clemencia.",
            "Ahora sí que vuelo, chaval.",
            "A esta velocidad hasta me peino.",
        )

    private val VELOCIDAD_BAJA =
        listOf(
            "¿Vamos de excursión, o qué?",
            "Despacito y con buena letra.",
            "Pisa un poco, que me duermo.",
            "A este ritmo llegamos en Navidad.",
            "Mira qué calma, qué paz.",
            "Hasta los caracoles te adelantan.",
            "Voy lento para que me alcances.",
            "¿Seguro que esto es un tramo?",
            "Tengo prisa… por que te muevas.",
            "Vamos tan lentos que da pena.",
            "Un poco de ritmo, que no es misa.",
            "Qué tranquilidad, hasta me relajo.",
            "Paso corto y vista larga.",
            "Es mi modo turista, no te rías.",
        )

    private val POR_DELANTE =
        listOf(
            "Vas por delante… no te lo creas.",
            "Disfruta de tu ventaja, es prestada.",
            "Te dejo ir delante. Es una trampa.",
            "Qué bien te veo, desde detrás.",
            "Delante vas tú; por poco tiempo.",
            "No mires, pero te estoy cazando.",
            "Mantén el tipo, que ya aprieto.",
            "Un poquito de ventaja. Qué ilusión.",
            "Vas bien, pringao. Qué raro.",
            "Vas por delante. Me estoy enfadando.",
            "Qué susto. ¿Vas por delante de mí?",
            "No te emociones, que me estoy cargando.",
            "Parece que mandas tú. Parece.",
            "Ya hablaremos en la próxima curva.",
        )

    private val POR_DETRAS =
        listOf(
            "Te veo muy pequeñito ahí atrás.",
            "Sigue así de atrás, que tiene mérito.",
            "Por detrás vas muy bien. De público.",
            "¿Me alcanzas o me saludas?",
            "Voy delante, como debe ser.",
            "Tranquilo, que ya vienes… algún día.",
            "Te saco tanto que me aburro.",
            "A esta distancia ni te oigo.",
            "Mírame desde ahí, que se te da bien.",
            "Mi estela te la presto, chaval.",
            "Detrás vas, y detrás te quedas.",
            "Cada metro que pierdes, me río.",
            "Yo delante, tú de retrovisor.",
            "Voy cómodo, con espacio de sobra.",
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
