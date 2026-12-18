package app.trombito.rallycopilot.ui.maniobras

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.motor.ruta.FrasesManiobra
import app.trombito.rallycopilot.motor.ruta.Maniobra
import app.trombito.rallycopilot.motor.ruta.TipoManiobra
import app.trombito.rallycopilot.ui.comun.TamanoPlaca
import app.trombito.rallycopilot.ui.comun.cabeSinPartir
import app.trombito.rallycopilot.ui.comun.mayorTamanoQueCabe
import app.trombito.rallycopilot.ui.comun.sinSaltoEnGuion
import app.trombito.rallycopilot.ui.comun.tamanoSinEscala
import app.trombito.rallycopilot.ui.theme.CifraMedia
import app.trombito.rallycopilot.ui.theme.SobreMapa

/*
 * Los textos del banner vertical (cifra de la distancia, frase y calle) para el tamaño del texto de conducción elegido
 * en Ajustes. Las medidas base son las de la 2.5 (las de `TamanoTextoConduccion.NORMAL`); el factor f del cartel
 * (`factorCartel`: ×1 / ×1,4 / ×1,65) las multiplica. La cifra y la frase tienen el ancho justo, así que su letra es
 * la más grande, hasta base × f, con la que el peor texto posible cabe: nunca cambia con el texto que se pinta y como
 * mínimo vale lo de la 2.5. La calle cabe siempre porque es lo único que puede acabar en «…».
 */

/** Cifra de la distancia del banner (estilo local: [CifraMedia] del tema es de la píldora y no se toca). */
private val CIFRA_BANNER = CifraMedia.copy(fontSize = 28.sp, lineHeight = 30.sp)
private const val PESO_ALTO_CIFRA = 30f / 28f

/** El texto más ancho que puede escribir la distancia («123 km»): con él se elige la cifra, siempre la misma. */
private const val DISTANCIA_PEOR_CASO = "888 km"

private val FRASE_BANNER = 14.dp
private val ALTO_LINEA_FRASE = 18.dp
private const val RELACION_LINEA_FRASE = 18f / 14f

/** Líneas de la caja de la frase: la más larga del glosario («cruce, cerrada izquierda») parte en dos. */
internal const val LINEAS_FRASE = 2
private val MARGEN_REDONDEO = 2.dp
private val CALLE_BANNER = 13.dp
private val ALTO_LINEA_CALLE = 17.dp
private const val SALIDAS_ROTONDA = 10
private const val FRASES_DEL_PEOR_CASO = 6
private const val DOS_LINEAS = "A\nA"

/**
 * Las frases más largas que puede escribir el banner (las del glosario de `FrasesManiobra`, sin la vía, que va en su
 * placa, ni la calle): la letra de la frase se elige para que estas quepan y así cualquier otra, más corta, cabe
 * también.
 */
internal val FRASES_PEOR_CASO_BANNER: List<String> by lazy {
    TipoManiobra.entries
        .filter { it != TipoManiobra.OTRA }
        .flatMap { tipo ->
            (listOf<Int?>(null) + (1..SALIDAS_ROTONDA)).map { salida ->
                FrasesManiobra.frase(Maniobra(tipo, "", emptyList(), 0, 1, 100.0, 10.0, salida), conVia = false)
            }
        }.distinct()
        .sortedByDescending { it.length }
        .take(FRASES_DEL_PEOR_CASO)
}

/** La placa más ancha que se espera junto a la cifra («Ma-1110»): se le reserva su sitio aunque no haya placa. */
private const val PLACA_PEOR_CASO = "Ma-1110"

/**
 * La cifra de la distancia: la más grande, hasta [CIFRA_BANNER] × [f], con la que [DISTANCIA_PEOR_CASO] cabe en la
 * fila de ancho [anchoFilaPx] con la placa más ancha ([PLACA_PEOR_CASO]) a su lado. Se reserva ese sitio haya o no
 * placa, así la cifra (y el alto del banner) no cambia con la placa que se pinte.
 */
@Composable
internal fun DistanciaBanner(
    distanciaM: Double,
    f: Float,
    anchoFilaPx: Int,
    modifier: Modifier = Modifier,
) {
    val medidor = rememberTextMeasurer()
    val densidad = LocalDensity.current
    val base = with(densidad) { CIFRA_BANNER.fontSize.toDp() }
    val tamano =
        remember(anchoFilaPx, densidad, f) {
            val anchoCajaPx = anchoFilaPx - reservaPlacaPx(medidor, densidad)
            mayorTamanoQueCabe(base * f, base) { dp ->
                medidor.measure(DISTANCIA_PEOR_CASO, estiloCifra(dp, densidad), softWrap = false).size.width <=
                    anchoCajaPx
            }
        }
    Text(
        text = formatearDistanciaManiobra(distanciaM),
        modifier = modifier.testTag(ETIQUETA_BANNER_DISTANCIA),
        color = SobreMapa.texto,
        style = estiloCifra(tamano, densidad),
        maxLines = 1,
        softWrap = false,
    )
}

/** Ancho en px de la placa más ancha ([PLACA_PEOR_CASO], tamaño pequeño) más el hueco que la separa de la cifra. */
private fun reservaPlacaPx(
    medidor: TextMeasurer,
    densidad: Density,
): Int =
    with(densidad) {
        val placa = TamanoPlaca.PEQUENA
        val estilo = TextStyle(fontSize = placa.fuente, fontWeight = FontWeight.Black)
        val texto = medidor.measure(PLACA_PEOR_CASO, estilo, softWrap = false).size.width
        (texto + (placa.relleno * 2 + HUECO_BANNER).roundToPx())
    }

private fun estiloCifra(
    tamano: Dp,
    densidad: Density,
): TextStyle =
    with(densidad) {
        CIFRA_BANNER.copy(fontSize = tamano.toSp(), lineHeight = (tamano * PESO_ALTO_CIFRA).toSp())
    }

/**
 * La frase de la maniobra, en una caja de [LINEAS_FRASE] líneas de alto fijo con el texto centrado en vertical (una
 * frase corta no deja un hueco debajo ni mueve lo de abajo). La letra es la más grande, hasta [FRASE_BANNER] × [f], con
 * la que las frases más largas del glosario caben en dos líneas partidas solo entre palabras; la misma para todas. La
 * instrucción libre de Valhalla (OTRA) corta entre palabras y acaba en «…».
 */
@Composable
internal fun FraseBanner(
    textos: TextosBanner,
    f: Float,
) {
    val medidor = rememberTextMeasurer()
    val densidad = LocalDensity.current
    val base = MaterialTheme.typography.titleMedium
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val anchoPx = constraints.maxWidth
        val tamano =
            remember(anchoPx, densidad, f, base) {
                mayorTamanoQueCabe(FRASE_BANNER * f, FRASE_BANNER) { dp ->
                    val estilo = estiloFraseMedido(base, dp, densidad)
                    FRASES_PEOR_CASO_BANNER.all {
                        cabeSinPartir(medidor, sinSaltoEnGuion(it), estilo, anchoPx, LINEAS_FRASE)
                    }
                }
            }
        val estilo = estiloFraseMedido(base, tamano, densidad).copy(color = SobreMapa.texto)
        // El alto de la caja: el de diseño o, si el texto pinta más alto con la letra del sistema (el alto de línea
        // en sp se redondea al escalar), el que mide de verdad; depende solo del estilo: el mismo para toda frase.
        val altoMedido =
            remember(estilo, densidad) {
                with(densidad) {
                    medidor
                        .measure(DOS_LINEAS, estilo, maxLines = LINEAS_FRASE)
                        .size.height
                        .toDp()
                }
            }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(maxOf(ALTO_LINEA_FRASE * f * LINEAS_FRASE, altoMedido) + MARGEN_REDONDEO),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = sinSaltoEnGuion(textos.frase),
                modifier = Modifier.testTag(ETIQUETA_BANNER_FRASE),
                style = estilo,
                maxLines = LINEAS_FRASE,
                overflow = if (textos.libre) TextOverflow.Ellipsis else TextOverflow.Clip,
            )
        }
    }
}

/** El estilo de la frase de [tamano] dp reales (no escala con la letra del sistema), con su alto de línea. */
private fun estiloFraseMedido(
    base: TextStyle,
    tamano: Dp,
    densidad: Density,
): TextStyle =
    with(densidad) {
        base.copy(
            fontSize = tamano.toSp(),
            lineHeight = (tamano * RELACION_LINEA_FRASE).toSp(),
            fontWeight = FontWeight.Bold,
        )
    }

/** La calle en una línea, de [CALLE_BANNER] × [f]: lo único del banner que puede acabar en «…». */
@Composable
internal fun CalleBanner(
    calle: String,
    f: Float,
    modifier: Modifier,
) {
    Text(
        text = calle,
        modifier = modifier.testTag(ETIQUETA_BANNER_CALLE),
        style =
            MaterialTheme.typography.bodyMedium.copy(
                fontSize = tamanoSinEscala(CALLE_BANNER * f),
                lineHeight = tamanoSinEscala(ALTO_LINEA_CALLE * f),
                fontWeight = FontWeight.SemiBold,
                color = SobreMapa.textoSecundario,
            ),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
    )
}

/** El estilo de la frase del banner apaisado (una línea). */
@Composable
internal fun estiloFraseCompacta(
    tamano: TextUnit,
    altoLinea: TextUnit,
) = MaterialTheme.typography.titleMedium.copy(
    fontSize = tamano,
    lineHeight = altoLinea,
    fontWeight = FontWeight.Bold,
    color = SobreMapa.texto,
)
