package app.trombito.rallycopilot.motor.tramos

/** Frases del fantasma de la MEDIA: buena gente. Anima, felicita y quita hierro, también cuando gana. */
internal object FrasesMedia {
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
            "¡Vamos, que lo tienes!",
            "Tranqui, a tu ritmo. Lo haces bien.",
            "¡Buena suerte, campeón! Vamos allá.",
            "Yo voy tranquilo. Disfruta el tramo.",
            "Sígueme, que te marco el ritmo.",
            "Sin prisas, que la carretera es larga.",
            "¡Ánimo, que hoy sale!",
            "Vamos allá, que lo vas a bordar.",
            "Respira hondo y disfruta, ¿vale?",
            "Hoy es un buen día para correr.",
            "Sin agobios: a pasarlo bien.",
            "Voy contigo, no estás solo.",
            "Aprieta cuando quieras; yo espero.",
            "Que sea un tramo bonito para los dos.",
            "Confío en ti. ¡A por ello!",
            "Todo listo, campeón: ¡adelante!",
            "Salgo contigo, a tu lado.",
            "Tú mandas el ritmo, yo te sigo.",
            "Una sonrisa y a rodar.",
            "¡Qué ganas de tramo, amigo!",
            "Despacio y con buena letra.",
            "Hoy sale, ya verás.",
            "Venga, que la carretera nos espera.",
            "Con calma y con ganas. ¡Vamos!",
            "¡Qué bien empezamos!",
        )

    private val META_GANA =
        listOf(
            "Esta vez gano yo, pero tú vas bien.",
            "Por poco, colega. Buen trabajo.",
            "Te gano por poco. ¡Sigue así!",
            "Tranqui, otro día será. Lo harás.",
            "Buena carrera. Me quedo con esta.",
            "Casi me pillas. ¡Muy bien!",
            "Ánimo, que la próxima es tuya.",
            "Buen intento, la próxima cae.",
            "Has ido muy bien. Solo faltó un poco.",
            "Esta vez me llevo yo la tarta.",
            "Ánimo, que ya estás cerquísima.",
            "Aprendiendo se llega lejos.",
            "Cada tramo es una lección. ¡Bien!",
            "Mejoras cada día, de verdad.",
            "Por décimas, ¡qué emoción!",
            "No pasa nada, repetimos.",
            "Hay curvas que tienen su truco.",
            "Sigue así y me ganas pronto.",
            "Gran esfuerzo, colega.",
            "Lo importante es disfrutarlo.",
            "La próxima me la quitas, seguro.",
            "Muy bien, de verdad. A seguir.",
            "Un día lo clavas, ya verás.",
            "Chócala, que ha estado bien.",
        )

    private val META_PIERDE =
        listOf(
            "¡Enhorabuena, me has ganado!",
            "¡Qué bien lo has hecho, campeón!",
            "Me alegro un montón, ¡genial!",
            "Bien hecho. Hoy eres tú el crack.",
            "Me he parado a por un café. Nada grave.",
            "¡Eres una máquina! Felicidades.",
            "Hoy te lo has ganado. ¡Vamos!",
            "¡Bravo! Me has superado con estilo.",
            "¡Eso es! Hoy volabas.",
            "Mereces un aplauso, campeón.",
            "Qué orgullo verte así de bien.",
            "Me quito el sombrero, de verdad.",
            "Brindo por esa gran carrera.",
            "¡Así se hace! Qué ritmo.",
            "Yo me despisté, y tú, tremendo.",
            "Eres imparable hoy. ¡Chócala!",
            "Qué bien lo has bordado.",
            "Increíble, de verdad. Enhorabuena.",
            "Esta victoria sabe a gloria.",
            "Hoy eres tú el que manda.",
            "Ahora sí, a presumir un rato.",
            "¡Lo has conseguido! Qué alegría.",
            "Qué pasada de tramo, colega.",
            "Me has dejado sin palabras.",
        )

    private val TE_ADELANTA =
        listOf(
            "Perdona, voy pasando. ¡Tú sigue!",
            "Te paso sin rencor. ¡Ánimo!",
            "Con permiso, que tú vas genial.",
            "Te adelanto, pero no te rindas.",
            "Nos vemos en la meta. ¡Tú puedes!",
            "Ánimo, que aún hay carretera.",
            "Te paso, pero aún te toca a ti.",
            "Voy pasando; ¡tú sigue así!",
            "Un adelantamiento amistoso, nada más.",
            "Te adelanto, pero estoy contigo.",
            "Ahora delante yo, pero no te rindas.",
            "Mira, mira: aún puedes cazarme.",
            "Pasaré rápido, sin rencor.",
            "Ahí voy, ¡a por mí si puedes!",
            "Con cariño, te paso por la izquierda.",
            "Te guardo un sitio en la meta.",
            "Ve tranquilo, que aún hay tramo.",
            "Es solo un ratito, ¡ánimo!",
            "Un empujoncito y me alcanzas.",
            "Voy delante porque tú me dejas.",
            "Sigue mi ritmo y estarás bien.",
            "Gracias por la compañía, colega.",
            "Pasando, y a ti te animo.",
            "Te cedo el sitio enseguida, ¿eh?",
        )

    private val LO_ADELANTAS =
        listOf(
            "¡Vaya, me dejas atrás! Bien hecho.",
            "¡Qué bien vas, campeón! Sigue.",
            "Me has pillado. Te felicito.",
            "¡Vas fino! Me alegro un montón.",
            "Me has pillado despistado. ¡Genial!",
            "Ahí vas, crack. ¡Así se hace!",
            "¡Sigue así, que vas de lujo!",
            "¡Bien por ti! Me has pasado.",
            "Ahí vas, qué buen ritmo llevas.",
            "Qué pasada de adelantamiento.",
            "Con elegancia, me has dejado atrás.",
            "Te sigo de cerca, a ver si aprendo.",
            "Eso es, sin miedo y con ganas.",
            "Me gusta cómo vas, ¡sigue!",
            "Qué fino, ¡qué limpio!",
            "Delante tú, y me alegro por ti.",
            "¡Vaya adelantamiento! Aplausos.",
            "Sigue así y no mires atrás.",
            "Un placer verte así de bien.",
            "Perfecto. Yo te voy a la zaga.",
            "Muy bien, campeón, ¡a por más!",
            "Vas fantástico, de verdad.",
            "Me has dejado sin freno. ¡Genial!",
            "Pásalo bien, que lo mereces.",
        )

    private val SECTOR_PIERDE =
        listOf(
            "¡Vas por delante, crack! ¡Genial!",
            "Buen sector, sigue así.",
            "Así se hace, colega. ¡Vamos!",
            "Me estás dejando atrás. Bien hecho.",
            "Vaya ritmo, ¡me encanta!",
            "Qué fino vas hoy. ¡Ánimo!",
            "Cuidado, que te me escapas. ¡Bravo!",
            "¡Sector tuyo! ¡Qué bien!",
            "Eso es mejorar un sector, ¡chapó!",
            "Me has sacado ventaja, ¡a seguir!",
            "Qué sector más limpio, ¡bravo!",
            "Cada vez más rápido, ¡genial!",
            "Se nota que le has cogido el truco.",
            "Así sí, ¡mantén ese ritmo!",
            "Vas por muy buen camino.",
            "Qué trazadas, de manual.",
            "Me encanta cómo lo haces.",
            "Sector ganado y bien merecido.",
            "Qué fluidez, ¡sigue!",
            "Estás en racha, ¡a por el siguiente!",
            "Se nota el esfuerzo, ¡felicidades!",
            "Muy bien, muy bien. Así.",
            "Mantén la calma y el ritmo.",
            "Ya me has ganado esa parte, ¡genial!",
        )

    private val SECTOR_GANA =
        listOf(
            "Venga, que tú puedes, ¡a por ello!",
            "Aprieta un poquito, que lo tienes.",
            "Ánimo, que aún estás a tiempo.",
            "Voy delante, pero tú vas a remontar.",
            "Ese sector se puede mejorar. ¡Vamos!",
            "Te espero, no te preocupes.",
            "No te agobies, que vas bien.",
            "Ese sector era difícil, ¡ánimo!",
            "No pasa nada, ahora lo recuperas.",
            "Un poquito más y lo tienes.",
            "Respira y vuelve a empezar.",
            "Quedan muchos metros, ¡tú puedes!",
            "Aquí perdí yo antes que tú.",
            "Es normal, aún te falta calentar.",
            "Voy un poco por delante, ¡a por mí!",
            "Hay trozos más complicados que otros.",
            "Sin agobios, tienes tiempo.",
            "Mantente fino, que vas bien.",
            "Por décimas, no te preocupes.",
            "Vamos juntos, ¡sin prisa!",
            "Un sector no define el tramo.",
            "Puedes recuperarlo a la próxima.",
            "Estás cerca, ¡empuja!",
            "Confío en ti, ¡dale!",
        )

    private val RELLENO =
        listOf(
            "Voy a mi ritmo, ¿y tú qué tal?",
            "¡Qué paisaje! Disfruta, colega.",
            "¿Hacemos una carrerita? Sin presión.",
            "Venga, que lo tienes, ¡sigue!",
            "Yo, sin prisa. Tú a tu ritmo.",
            "Hoy hace un día genial para correr.",
            "Aquí estoy, haciéndote compañía.",
            "¿Qué tal vas? Yo, muy contento.",
            "Qué día más bonito para conducir.",
            "Respira, relaja los hombros y disfruta.",
            "Qué buena compañía eres.",
            "Vamos de lujo, ¿verdad?",
            "Esto es lo bueno de rodar juntos.",
            "Mira el paisaje, que es precioso.",
            "Hoy hasta el asfalto sonríe.",
            "Si te apetece, charlamos un rato.",
            "Voy tarareando, ¿me acompañas?",
            "Qué relax, qué paz, qué carretera.",
            "Aquí seguimos, sin prisa y con ganas.",
            "Tranqui, que lo estás haciendo muy bien.",
            "Con buena música esto es un planazo.",
            "Cada kilómetro es una alegría.",
            "Un día perfecto para estar aquí.",
            "¿Un poquito más de gas? Si quieres.",
        )

    private val CURVA =
        listOf(
            "Con calma en la curva, ¡muy bien!",
            "Mira por dentro, que sale redonda.",
            "Suave con el volante, así.",
            "Curva a curva, ¡qué bonito!",
            "Mira lejos, hasta el final de la curva.",
            "Buen giro, ¡así se hace!",
            "Sin prisa, la trazada manda.",
            "Sigue la línea, sin tensión.",
            "Con elegancia, ¡qué curva!",
            "Ya casi la tienes, ¡adelante!",
            "No frenes de golpe, suavito.",
            "Esa curva ha sido de nota.",
            "Qué bien se te da girar.",
            "Despacito por dentro, ¡genial!",
        )

    private val RECTA =
        listOf(
            "Un buen tramo para respirar.",
            "Recta libre: ¡disfruta!",
            "Aquí se coge ritmo, ¡con calma!",
            "Para relajar las manos del volante.",
            "Qué rectita tan agradecida.",
            "Mira el paisaje un segundín.",
            "Ahora sí, a mantener el ritmo.",
            "Un poquito de gas, sin exagerar.",
            "Perfecto, así de estable.",
            "Recta larga, mente tranquila.",
            "Aprovecha y ordena las ideas.",
            "Vamos de crucero, ¡qué gusto!",
            "La recta nos da un respiro.",
            "Tranquilidad total en este trozo.",
        )

    private val FRENADA =
        listOf(
            "¡Bien frenado, con mucho control!",
            "Frenada suave, ¡qué finura!",
            "Eso ha sido un frenazo de maestro.",
            "Con cuidado, que todo va bien.",
            "Frena tranquilo, no pasa nada.",
            "Qué bien has dosificado el freno.",
            "Gran frenada, ¡sigue así!",
            "Respira, que ya pasó la curva.",
            "Un frenazo con mucha cabeza.",
            "Con el pie suave se llega lejos.",
            "Qué susto, pero lo has controlado.",
            "Bien, bien: frenar es de sabios.",
            "Perfecto, ahora a acelerar suave.",
            "Así se frena en un tramo así.",
        )

    private val VELOCIDAD_ALTA =
        listOf(
            "¡Qué ritmo, vamos como un tiro!",
            "Vamos muy rápido, ¡con cabeza!",
            "Mira cómo vuela esto, ¡con control!",
            "A buen ritmo, y bien sujetos.",
            "Qué velocidad, ¡pero con cuidado!",
            "Esto va muy fino, ¿verdad?",
            "Todo bajo control, ¡qué gusto!",
            "Rápido pero seguro, ¡así se hace!",
            "Sin pasarse, ¿eh? ¡Qué bien!",
            "Vamos de cine, ¡pero sin riesgos!",
            "A mucha velocidad y muy fino.",
            "Gran ritmo, pero ojo con el límite.",
            "Qué rápido, qué elegante.",
            "Esto es velocidad con cabeza.",
        )

    private val VELOCIDAD_BAJA =
        listOf(
            "Despacio también se disfruta.",
            "Sin prisa, que lo bueno se hace esperar.",
            "Vamos tranquilos, ¡genial!",
            "Un ritmo cómodo, qué gusto.",
            "Aprovecha para mirar el paisaje.",
            "Con calma llegaremos lejos.",
            "Poquito a poco, y buena letra.",
            "Hoy toca un paseíto, ¿verdad?",
            "No hay prisa, ¡todo bien!",
            "Ritmo suave, mente relajada.",
            "Tomándonos el tramo con filosofía.",
            "Así se disfruta el camino.",
            "Vamos a nuestro aire, ¡perfecto!",
            "Con tranquilidad, ¡qué bien!",
        )

    private val POR_DELANTE =
        listOf(
            "Vas por delante, ¡qué bien!",
            "Delante vas tú, y me alegro.",
            "Qué buen ritmo llevas, campeón.",
            "Sigue así, que me gusta mucho.",
            "Mantén la ventaja, ¡vas fenomenal!",
            "Ya me has sacado un buen trozo.",
            "Qué orgullo, vas delante.",
            "Estás en cabeza, ¡a por todas!",
            "Vas por delante y se nota el cariño.",
            "Así, así, no aflojes.",
            "Delante tú, yo te sigo contento.",
            "Disfruta de ir primero, ¡lo mereces!",
            "Con esta ventaja, ¡a por la meta!",
            "Vas de lujo, ¡sigue así!",
        )

    private val POR_DETRAS =
        listOf(
            "Vas un pelín por detrás, ¡ánimo!",
            "Estás a tiro, ¡aprieta un poco!",
            "Un empujón más y me alcanzas.",
            "No te agobies, aún hay tramo.",
            "Detrás, pero con mucha ilusión.",
            "Todavía puedes remontar, ¡vamos!",
            "Mantén la calma, que sale.",
            "Ven a por mí, ¡yo te espero!",
            "La diferencia es poca, ¡a por ello!",
            "Tú puedes con todo, ¡ánimo!",
            "Un par de curvas buenas y me coges.",
            "Sin agobios, ¡pero con ganas!",
            "Estás cerca, ¡no lo dudes!",
            "Respira, concéntrate y a por mí.",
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
