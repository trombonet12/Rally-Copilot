package app.trombito.rallycopilot.motor.tramos

import kotlin.random.Random

/**
 * Lo que el motor de la charla necesita saber de un instante del tramo. [clave] identifica el trozo cronometrado (al
 * cambiar, la charla empieza de cero); [tiempoMs] es el del cronómetro del tramo y [recorridoM] los metros hechos.
 * [hayRecord] y [hayMedia] dicen si hay pasada con la que correr (existe ese fantasma); los deltas son negativos si el
 * jugador va más rápido que esa pasada (null sin ella). [sectoresCerrados] cuenta los sectores ya cerrados y [meta]
 * indica que se cruzó la meta (los deltas son entonces los finales). [hayAmigo] y [deltaAmigoMs] son lo mismo para el
 * fantasma de un amigo del grupo (la celda de la rejilla que recorres, con su propio reloj).
 */
data class SituacionCharla(
    val clave: String,
    val enMarcha: Boolean,
    val tiempoMs: Long,
    val recorridoM: Double,
    val hayRecord: Boolean,
    val hayMedia: Boolean,
    val deltaRecordMs: Long?,
    val deltaMediaMs: Long?,
    val sectoresCerrados: Int = 0,
    val meta: Boolean = false,
    val hayAmigo: Boolean = false,
    val deltaAmigoMs: Long? = null,
)

/** Lo que dice un fantasma: [quien], [motivo], el [texto] y lo que dura el bocadillo (según lo largo que sea). */
data class Charla(
    val quien: QuienHabla,
    val motivo: MotivoCharla,
    val texto: String,
    val duracionMs: Long = duracionCharlaMs(texto),
)

/** Lo que se ve como mínimo un bocadillo en el mapa. */
const val BASE_CHARLA_MS = 4_500L

/** Tiempo de lectura que se añade por cada carácter del bocadillo. */
const val POR_CARACTER_CHARLA_MS = 60L

/** Tope de lo que se ve un bocadillo, por largo que sea el texto. */
const val TOPE_CHARLA_MS = 8_000L

/** Cuánto se ve el bocadillo de un [texto]: [BASE_CHARLA_MS] más [POR_CARACTER_CHARLA_MS] por carácter, con tope. */
fun duracionCharlaMs(texto: String): Long =
    (BASE_CHARLA_MS + POR_CARACTER_CHARLA_MS * texto.length).coerceAtMost(TOPE_CHARLA_MS)

/**
 * Decide si un fantasma «habla» y qué dice, para los bocadillos del mapa. Se alimenta con la [SituacionCharla] de cada
 * segundo y devuelve como mucho una [Charla] cada vez (nunca hablan los dos a la vez).
 *
 * Eventos, de más a menos importante: meta, salida, adelantamiento (cambio de signo del delta, con una zona muerta
 * para que no parpadee), cierre de sector y, si un fantasma lleva [rellenoM] metros sin hablar, un comentario de
 * relleno. Cada fantasma habla como mucho cada [intervaloMs] (la salida y la meta se saltan ese límite) y tras un
 * bocadillo nadie habla durante [SOLAPE_MS] (la meta sí puede). Las frases ([FrasesCharla]) no repiten la última de ese
 * fantasma. El [azar] se inyecta para que las pruebas sean deterministas.
 */
class CharlaFantasma(
    private val azar: Random = Random.Default,
    private val intervaloMs: Long = INTERVALO_FANTASMA_MS,
    private val rellenoM: Double = RELLENO_M,
) {
    private class Memoria {
        var hablaEnMs: Long? = null
        var hablaEnM: Double = 0.0
        var ultimaFrase: String? = null
        var lado: Int = 0
    }

    private data class Candidato(
        val quien: QuienHabla,
        val motivo: MotivoCharla,
        val tuFavor: Boolean,
    )

    private val memorias = QuienHabla.entries.associateWith { Memoria() }
    private var clave: String? = null
    private var libreDesdeMs = Long.MIN_VALUE

    /** Empieza de cero (nuevo tramo o nueva pasada). */
    fun reiniciar() {
        clave = null
        libreDesdeMs = Long.MIN_VALUE
        memorias.values.forEach {
            it.hablaEnMs = null
            it.ultimaFrase = null
            it.lado = 0
        }
    }

    /** Qué dice (si algo) un fantasma al pasar de [previa] a [actual]; null si nadie habla. */
    fun decidir(
        previa: SituacionCharla?,
        actual: SituacionCharla,
    ): Charla? {
        val anterior = previa?.takeIf { it.clave == actual.clave && it.tiempoMs <= actual.tiempoMs }
        if (anterior == null) arrancar(actual)
        val cruces = actualizarLados(actual)
        return candidatos(anterior, actual, cruces).firstOrNull { permitido(it, actual) }?.let { hablar(it, actual) }
    }

    private fun arrancar(actual: SituacionCharla) {
        reiniciar()
        clave = actual.clave
        memorias.values.forEach { it.hablaEnM = actual.recorridoM }
    }

    /** Actualiza de qué lado va el jugador de cada fantasma y devuelve los que han cruzado (con el motivo). */
    private fun actualizarLados(actual: SituacionCharla): List<Candidato> =
        QuienHabla.entries.mapNotNull { quien ->
            val delta = actual.delta(quien) ?: return@mapNotNull null
            val memoria = memorias.getValue(quien)
            val nuevo =
                when {
                    delta < -ZONA_MUERTA_MS -> LADO_DELANTE
                    delta > ZONA_MUERTA_MS -> LADO_DETRAS
                    else -> memoria.lado
                }
            val anterior = memoria.lado
            memoria.lado = nuevo
            when {
                anterior == 0 || anterior == nuevo -> null
                nuevo == LADO_DETRAS -> Candidato(quien, MotivoCharla.TE_ADELANTA, tuFavor = false)
                else -> Candidato(quien, MotivoCharla.LO_ADELANTAS, tuFavor = true)
            }
        }

    private fun candidatos(
        anterior: SituacionCharla?,
        actual: SituacionCharla,
        cruces: List<Candidato>,
    ): List<Candidato> {
        val hablantes = QuienHabla.entries.filter { actual.hay(it) }
        return when {
            hablantes.isEmpty() -> emptyList()
            actual.meta -> if (anterior?.meta == false) listOf(deMeta(actual, hablantes)) else emptyList()
            !actual.enMarcha -> emptyList()
            anterior?.enMarcha == false -> listOf(Candidato(hablantes.first(), MotivoCharla.SALIDA, tuFavor = false))
            else -> cruces + deSector(anterior, actual, hablantes) + deRelleno(actual, hablantes)
        }
    }

    /** Quién habla en la meta: el récord, salvo que el jugador le haya perdido pero ganado a la media. */
    private fun deMeta(
        actual: SituacionCharla,
        hablantes: List<QuienHabla>,
    ): Candidato {
        val record = actual.deltaRecordMs
        val media = actual.deltaMediaMs
        val consuelo =
            QuienHabla.MEDIA in hablantes && QuienHabla.RECORD in hablantes &&
                record != null && record > 0 && media != null && media < 0
        val quien = if (consuelo) QuienHabla.MEDIA else hablantes.first()
        return Candidato(quien, MotivoCharla.META, tuFavor = (actual.delta(quien) ?: 0L) < 0)
    }

    private fun deSector(
        anterior: SituacionCharla?,
        actual: SituacionCharla,
        hablantes: List<QuienHabla>,
    ): List<Candidato> {
        val nuevos = anterior != null && actual.sectoresCerrados > anterior.sectoresCerrados
        if (!nuevos) return emptyList()
        return hablantes.mapNotNull { quien ->
            actual.delta(quien)?.let { Candidato(quien, MotivoCharla.SECTOR, tuFavor = it <= 0) }
        }
    }

    /** Comentarios de relleno: los fantasmas que llevan [rellenoM] sin hablar, el más callado primero. */
    private fun deRelleno(
        actual: SituacionCharla,
        hablantes: List<QuienHabla>,
    ): List<Candidato> =
        hablantes
            .filter { actual.recorridoM - memorias.getValue(it).hablaEnM >= rellenoM }
            .sortedBy { memorias.getValue(it).hablaEnM }
            .map { Candidato(it, MotivoCharla.RELLENO, tuFavor = false) }

    private fun permitido(
        candidato: Candidato,
        actual: SituacionCharla,
    ): Boolean {
        if (candidato.motivo == MotivoCharla.META) return true
        val libre = actual.tiempoMs >= libreDesdeMs
        val desde = memorias.getValue(candidato.quien).hablaEnMs
        val descansado = desde == null || actual.tiempoMs - desde >= intervaloMs
        return libre && (candidato.motivo == MotivoCharla.SALIDA || descansado)
    }

    private fun hablar(
        candidato: Candidato,
        actual: SituacionCharla,
    ): Charla {
        val memoria = memorias.getValue(candidato.quien)
        val frases = FrasesCharla.de(candidato.quien, candidato.motivo, candidato.tuFavor)
        val elegibles = frases.filter { it != memoria.ultimaFrase }
        val texto = elegibles[azar.nextInt(elegibles.size)]
        memoria.ultimaFrase = texto
        memoria.hablaEnMs = actual.tiempoMs
        memoria.hablaEnM = actual.recorridoM
        libreDesdeMs = actual.tiempoMs + SOLAPE_MS
        return Charla(candidato.quien, candidato.motivo, texto)
    }

    companion object {
        /** Un mismo fantasma habla como mucho cada tanto. */
        const val INTERVALO_FANTASMA_MS = 20_000L

        /** Tras un bocadillo no habla nadie durante esto (lo que se ve más un respiro). */
        const val SOLAPE_MS = 4_000L

        /** Metros sin hablar tras los que un fantasma suelta un comentario de relleno. */
        const val RELLENO_M = 3_000.0

        /** Por debajo de esta diferencia no se considera que el jugador esté por delante o por detrás. */
        const val ZONA_MUERTA_MS = 150L

        private const val LADO_DELANTE = -1
        private const val LADO_DETRAS = 1
    }
}

private fun SituacionCharla.hay(quien: QuienHabla) =
    when (quien) {
        QuienHabla.RECORD -> hayRecord
        QuienHabla.MEDIA -> hayMedia
        QuienHabla.AMIGO -> hayAmigo
    }

private fun SituacionCharla.delta(quien: QuienHabla) =
    when (quien) {
        QuienHabla.RECORD -> deltaRecordMs
        QuienHabla.MEDIA -> deltaMediaMs
        QuienHabla.AMIGO -> deltaAmigoMs
    }

/** Lo que se ve como mínimo un bocadillo del modo caos: cortos y seguidos, no hay tiempo para leer más. */
const val BASE_CAOS_MS = 1_800L

/** Tiempo de lectura que se añade por cada carácter del bocadillo del modo caos. */
const val POR_CARACTER_CAOS_MS = 45L

/** Tope de lo que se ve un bocadillo del modo caos. */
const val TOPE_CAOS_MS = 3_200L

/** Cuánto se ve el bocadillo de caos de un [texto]: [BASE_CAOS_MS] más [POR_CARACTER_CAOS_MS] por carácter. */
fun duracionCaosMs(texto: String): Long =
    (BASE_CAOS_MS + POR_CARACTER_CAOS_MS * texto.length).coerceAtMost(TOPE_CAOS_MS)

/**
 * Las frases de los fantasmas en el modo caos (easter egg): revoltosos, gamberros y de risa, sin insultos ni nada
 * ofensivo. Muy cortas, para que se lean de un vistazo aunque se solapen unas con otras.
 */
object FrasesCaos {
    val todas: List<String> =
        listOf(
            "¡Hey!",
            "¡Hola, qué tal!",
            "¡Que te pillo!",
            "¡Pita, pita!",
            "¡Yo voy primero!",
            "¡Aparta, que paso!",
            "¡Gas, gas, gas!",
            "¡Mira, mamá, sin manos!",
            "¡Eh, tú, el lento!",
            "¡Cuidado con la curva!",
            "¡A ver quién llega antes!",
            "¡Me adelanto!",
            "¡Hasta luego, Lucas!",
            "¡Vamos, vamos, vamos!",
            "¡Que no llego a la cena!",
            "¿Eso es todo lo que tienes?",
            "¡Chincha, rabiña!",
            "¡Eres un figura!",
            "¡Pisa, pisa!",
            "¡Yo ya pasé por aquí ayer!",
            "¡Me he dejado el freno en casa!",
            "¡Qué bonito el paisaje!",
            "¡Cuidado, ovejas!",
            "¿Y mi bocata?",
            "¡Un selfi, rápido!",
            "¡Chócala!",
            "¡Todos a la vez!",
            "¡Esta es mi carretera!",
            "¡Más rápido, tortuga!",
            "¡Pon el intermitente!",
            "¡Yuhuuu!",
            "¡Corre, corre!",
            "¡Sigue mis luces!",
            "¡Qué mareo llevo!",
            "¿Paramos a por un café?",
            "¡Vaya ritmo, chavales!",
            "¡Soy el mejor de todos!",
            "¡No me empujes!",
            "¡Sitio, que voy lanzado!",
            "¡Esto es un caos!",
            "¡Eh, que me quedo sin gasolina!",
            "¡Pasadme la tortilla!",
            "¡Brum, brum!",
            "¡Qué pasada de curva!",
            "¡Adiós, adiós!",
            "¡Prrrrr!",
        )
}

/** Lo que dice el fantasma número [indice] (desde 0) en el modo caos, hasta el instante [hastaMs]. */
data class DichoCaos(
    val indice: Int,
    val texto: String,
    val hastaMs: Long,
)

/**
 * La charla del modo caos (easter egg): todos los fantasmas hablan a la vez y sin parar, solapándose. En cada
 * [turno] cada fantasma callado se anima a hablar con una [probabilidad]; nunca se queda el mapa en silencio (si nadie
 * habla, uno lo hace) y un fantasma no repite su última frase ni la de otro bocadillo a la vista. El [azar] se
 * inyecta para que las pruebas sean deterministas.
 */
class CharlaCaos(
    private val azar: Random = Random.Default,
    private val probabilidad: Double = PROBABILIDAD_CAOS,
    private val frases: List<String> = FrasesCaos.todas,
) {
    private val vigentes = HashMap<Int, DichoCaos>()
    private val ultimas = HashMap<Int, String>()

    init {
        require(frases.size >= 2) { "Hacen falta al menos dos frases" }
    }

    /** Empieza de cero (se activa el modo o cambia el tramo). */
    fun reiniciar() {
        vigentes.clear()
        ultimas.clear()
    }

    /**
     * Quién está hablando en el instante [ahoraMs] entre [fantasmas] fantasmas (índices de 0 a `fantasmas - 1`): los
     * bocadillos que siguen a la vista más los nuevos de este turno, ordenados por fantasma.
     */
    fun turno(
        ahoraMs: Long,
        fantasmas: Int,
    ): List<DichoCaos> {
        vigentes.values.removeAll { it.hastaMs <= ahoraMs || it.indice >= fantasmas }
        for (i in 0 until fantasmas) {
            if (i !in vigentes && azar.nextDouble() < probabilidad) hablar(i, ahoraMs)
        }
        if (vigentes.isEmpty() && fantasmas > 0) hablar(azar.nextInt(fantasmas), ahoraMs)
        return vigentes.values.sortedBy { it.indice }
    }

    private fun hablar(
        indice: Int,
        ahoraMs: Long,
    ) {
        val enPantalla = vigentes.values.mapTo(HashSet()) { it.texto }
        val elegibles = frases.filter { it != ultimas[indice] && it !in enPantalla }.ifEmpty { frases }
        val texto = elegibles[azar.nextInt(elegibles.size)]
        ultimas[indice] = texto
        vigentes[indice] = DichoCaos(indice, texto, ahoraMs + duracionCaosMs(texto))
    }

    companion object {
        /** Probabilidad de que un fantasma callado hable en cada turno (unos 0,6 s): charlan casi sin respirar. */
        const val PROBABILIDAD_CAOS = 0.35
    }
}
