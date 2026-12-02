package app.trombito.rallycopilot.ui.comun

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R

/** Etiqueta de prueba de cada placa. */
const val ETIQUETA_PLACA = "placa-carretera"

/** Clase de placa según el `ref` de la vía (color de la señal de las redes de carreteras de España). */
enum class TipoPlaca { NARANJA, AMARILLA, AZUL, ROJA, NEUTRA }

// Colores de la señal real, no del tema.
internal val NaranjaPlaca = Color(0xFFF8931D)
internal val AmarilloPlaca = Color(0xFFFFDD00)
internal val AzulPlaca = Color(0xFF024DA1)
internal val RojoPlaca = Color(0xFFC1121F)
internal val GrisPlaca = Color(0xFF545B63)

/** Prefijo, guion opcional, 1-4 cifras y letra opcional: «Ma-19», «A-7», «CV-35», «GIV-5001», «N-340a». */
private val RegexRed = Regex("""^([A-Z]{1,3})-?(\d{1,4})[A-Z]?$""")

/** Las nacionales radiales llevan numeración romana: «N-II», «N-VI». */
private val RegexNacionalRomana = Regex("""^N-?[IVX]{1,5}[A-Z]?$""")

/** Autopistas y autovías (estatales A-, AP- y R-; las autopistas autonómicas gallegas AG-): azul. */
private val PrefijosAzules = setOf("A", "AP", "R", "AG")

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
internal fun tipoPlaca(ref: String): TipoPlaca {
    val limpio =
        ref
            .substringBefore(';')
            .substringBefore('/')
            .filterNot { it.isWhitespace() }
            .uppercase()
    val partes = RegexRed.matchEntire(limpio)?.groupValues
    return when {
        RegexNacionalRomana.matches(limpio) -> TipoPlaca.ROJA
        partes == null -> TipoPlaca.NEUTRA
        partes[1] == "N" -> TipoPlaca.ROJA
        partes[1] in PrefijosAzules -> TipoPlaca.AZUL
        partes[1] in PrefijosAutonomicos -> if (partes[2].length <= 2) TipoPlaca.NARANJA else TipoPlaca.AMARILLA
        else -> TipoPlaca.NEUTRA
    }
}

/** Colores de una placa: relleno, borde y texto. */
internal data class ColoresPlaca(
    val fondo: Color,
    val borde: Color,
    val texto: Color,
)

internal fun TipoPlaca.colores(): ColoresPlaca =
    when (this) {
        TipoPlaca.NARANJA -> ColoresPlaca(NaranjaPlaca, Color.Black, Color.Black)
        TipoPlaca.AMARILLA -> ColoresPlaca(AmarilloPlaca, Color.Black, Color.Black)
        TipoPlaca.AZUL -> ColoresPlaca(AzulPlaca, Color.White, Color.White)
        TipoPlaca.ROJA -> ColoresPlaca(RojoPlaca, Color.White, Color.White)
        TipoPlaca.NEUTRA -> ColoresPlaca(GrisPlaca, Color.White, Color.White)
    }

/** Tamaños de la placa: [PEQUENA] para el banner de maniobras, [NORMAL] para el panel de velocidad. */
enum class TamanoPlaca(
    val fuente: TextUnit,
    val relleno: Dp,
    val borde: Dp,
    val minimo: Dp,
) {
    PEQUENA(16.sp, 6.dp, 2.dp, 32.dp),
    NORMAL(24.sp, 10.dp, 3.dp, 48.dp),
    GRANDE(32.sp, 14.dp, 4.dp, 64.dp),
}

/** Placa de carretera con el color de su tipo, esquinas pequeñas y texto en negrita. */
@Composable
fun PlacaCarretera(
    ref: String,
    modifier: Modifier = Modifier,
    tamano: TamanoPlaca = TamanoPlaca.NORMAL,
) {
    val texto = ref.trim()
    val colores = tipoPlaca(texto).colores()
    val forma = RoundedCornerShape(6.dp)
    val descripcion = stringResource(R.string.placa_carretera_descripcion, texto)
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .testTag(ETIQUETA_PLACA)
                .clearAndSetSemantics { contentDescription = descripcion }
                .defaultMinSize(minWidth = tamano.minimo, minHeight = tamano.minimo * 0.7f)
                .background(colores.fondo, forma)
                .border(tamano.borde, colores.borde, forma)
                .padding(horizontal = tamano.relleno, vertical = tamano.relleno / 3),
    ) {
        Text(
            text = texto,
            color = colores.texto,
            fontSize = tamano.fuente,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
        )
    }
}
