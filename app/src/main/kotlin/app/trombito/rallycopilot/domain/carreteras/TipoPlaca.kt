package app.trombito.rallycopilot.domain.carreteras

/**
 * Clase de placa de una carretera según su `ref`, con los colores de la señal real (ARGB; no dependen del tema). Los
 * usan la interfaz y los rótulos del vídeo de la repetición.
 */
enum class TipoPlaca(
    val fondoArgb: Int,
    val bordeArgb: Int,
    val textoArgb: Int,
) {
    NARANJA(0xFFF8931D.toInt(), NEGRO, NEGRO),
    AMARILLA(0xFFFFDD00.toInt(), NEGRO, NEGRO),
    AZUL(0xFF024DA1.toInt(), BLANCO, BLANCO),
    ROJA(0xFFC1121F.toInt(), BLANCO, BLANCO),
    NEUTRA(0xFF545B63.toInt(), BLANCO, BLANCO),
}

private const val NEGRO = 0xFF000000.toInt()
private const val BLANCO = 0xFFFFFFFF.toInt()

/** Prefijo, guion opcional, 1-4 cifras y letra opcional: «Ma-19», «A-7», «CV-35», «GIV-5001», «N-340a». */
private val RegexRed = Regex("""^([A-Z]{1,3})-?(\d{1,4})[A-Z]?$""")

/** Las nacionales radiales llevan numeración romana: «N-II», «N-VI». */
private val RegexNacionalRomana = Regex("""^N-?[IVX]{1,5}[A-Z]?$""")

/** Autopistas y autovías (estatales A-, AP- y R-; las autopistas autonómicas gallegas AG-): azul. */
private val PrefijosAzules = setOf("A", "AP", "R", "AG")

private const val CIFRAS_NARANJA_MAX = 2

/**
 * Prefijos de las redes autonómicas, provinciales y de las islas, por comunidades (Baleares: Ma- de Mallorca, Me- de
 * Menorca, Ei- de Ibiza; Andalucía, Aragón, Castilla y León, Castilla-La Mancha, Cataluña, Valencia, Extremadura,
 * Galicia, País Vasco, Canarias...). Solo estos se pintan con placa: un prefijo desconocido (PM-1 de Palma, una calle)
 * se queda neutro. La lista no es exhaustiva. El `ref` no distingue las autovías con prefijo autonómico (M-30, C-32,
 * TF-1): salen naranja o amarilla como el resto de su red.
 */
private val PrefijosAutonomicos: Set<String> =
    """
    MA ME EI
    AL CA CO GR H J SE
    HU TE Z AS RM NA LR M
    CL AV BU LE P SA SG SO VA ZA
    CM AB CR CU GU TO
    C B BV T TV L LV GI GIV
    CV CS V
    EX BA CC
    AC LU OU PO EP
    BI VI
    TF GC LZ FV LP
    """.trimIndent().split(Regex("""\s+""")).toSet()

/**
 * Tipo de placa de un `ref`, sin distinguir mayúsculas ni espacios (con varias referencias, «A-7;AP-7» o «A-7 / N-340»,
 * manda la primera): A-, AP-, R- y AG- = azul (autopistas y autovías); N- (también «N-II») = roja; las autonómicas y
 * provinciales con 1-2 cifras (Ma-19) = naranja y con 3-4 (Ma-2141) = amarilla; cualquier otro prefijo, o sin cifras
 * = neutra.
 */
fun tipoPlaca(ref: String): TipoPlaca {
    val limpio =
        ref
            .substringBefore(';')
            .substringBefore('/')
            .filterNot { it.isWhitespace() }
            .uppercase()
    val partes = RegexRed.matchEntire(limpio)?.groupValues
    return when {
        RegexNacionalRomana.matches(limpio) -> {
            TipoPlaca.ROJA
        }

        partes == null -> {
            TipoPlaca.NEUTRA
        }

        partes[1] == "N" -> {
            TipoPlaca.ROJA
        }

        partes[1] in PrefijosAzules -> {
            TipoPlaca.AZUL
        }

        partes[1] in PrefijosAutonomicos -> {
            if (partes[2].length <= CIFRAS_NARANJA_MAX) TipoPlaca.NARANJA else TipoPlaca.AMARILLA
        }

        else -> {
            TipoPlaca.NEUTRA
        }
    }
}
