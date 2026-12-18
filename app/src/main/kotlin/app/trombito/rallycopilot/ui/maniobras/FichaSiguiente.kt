package app.trombito.rallycopilot.ui.maniobras

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.ruta.TipoManiobra
import app.trombito.rallycopilot.ui.comun.TextoSinCortes
import app.trombito.rallycopilot.ui.comun.cabeSinPartir
import app.trombito.rallycopilot.ui.comun.mayorTamanoQueCabe
import app.trombito.rallycopilot.ui.comun.sinSaltoEnGuion
import app.trombito.rallycopilot.ui.theme.SobreMapa

private val TAMANO_ICONO_SIGUIENTE = 20.dp
private val ALTO_FICHA_SIGUIENTE = 30.dp
private val RADIO_FICHA_SIGUIENTE = 10.dp
private val FRASE_SIGUIENTE = 12.dp
private val HUECO_FICHA = 6.dp
private const val OPACIDAD_FICHA = 0.1f
private const val RELACION_LINEA_FICHA = 16f / 12f
private const val FRACCION_FICHA = 0.4f
private const val SALIDA_PEOR_CASO = 10
private const val PLACA_PEOR_CASO = "AP-1234a"

/** La maniobra siguiente de la ficha «Luego»: su frase y, en las rotondas, ordinal de salida y vía. */
internal data class FichaSiguiente(
    val tipo: TipoManiobra,
    val frase: String,
    val salida: Int?,
    val via: String?,
)

/** Cuánto crece la ficha «Luego» para el factor [f] del cartel: una fracción, porque va justa de ancho. */
internal fun factorFicha(f: Float): Float = 1f + (f - 1f) * FRACCION_FICHA

/** Alto fijo de la ficha «Luego» para el factor [f] del cartel. */
internal fun altoFichaSiguiente(f: Float): Dp = ALTO_FICHA_SIGUIENTE * factorFicha(f)

/**
 * Ficha de la maniobra siguiente: «Luego» + icono de 20 dp + texto, en una banda de 30 dp de alto y todo el ancho del
 * banner (×[factorFicha] con el tamaño del texto de conducción), con un fondo un poco distinto del panel (sigue el
 * tema) para que se lea como una pieza propia. El texto va a 12 dp (como mucho 12 dp × [factorFicha]) en una línea,
 * sin «…» (salvo la instrucción libre de Valhalla); las rotondas van compactas: «Rotonda · 2.ª salida» o «Rotonda ·
 * 1.ª · AP-1». La letra es la más grande con la que los textos más largos caben en una línea junto a «Luego» y el
 * icono, la misma para todos.
 */
@Composable
internal fun FilaSiguiente(
    ficha: FichaSiguiente,
    f: Float,
) {
    val ff = factorFicha(f)
    val compactaRotonda = ficha.tipo == TipoManiobra.ROTONDA_ENTRADA && ficha.salida != null
    val texto =
        when {
            !compactaRotonda -> ficha.frase
            ficha.via != null -> stringResource(R.string.maniobra_luego_rotonda_via, ficha.salida ?: 0, ficha.via)
            else -> stringResource(R.string.maniobra_luego_rotonda, ficha.salida ?: 0)
        }
    val luego = stringResource(R.string.maniobra_luego)
    val densidad = LocalDensity.current
    val base = MaterialTheme.typography.bodyMedium
    val icono = TAMANO_ICONO_SIGUIENTE * ff
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val tamano = letraFicha(constraints.maxWidth, ff, base, luego)
        val estilo = estiloFicha(base, tamano, densidad).copy(color = SobreMapa.texto)
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .testTag(ETIQUETA_BANNER_SIGUIENTE)
                    .background(SobreMapa.texto.copy(alpha = OPACIDAD_FICHA), RoundedCornerShape(RADIO_FICHA_SIGUIENTE))
                    .height(altoFichaSiguiente(f))
                    .padding(horizontal = HUECO_BANNER),
            horizontalArrangement = Arrangement.spacedBy(HUECO_FICHA),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = luego,
                color = SobreMapa.textoSecundario,
                style = estilo.copy(color = SobreMapa.textoSecundario),
                maxLines = 1,
            )
            IconoManiobra(
                tipo = ficha.tipo,
                variante = VARIANTE_BANNER,
                modifier = Modifier.size(icono),
                tamano = icono,
                salidaRotonda = ficha.salida,
                decorativo = true,
                mostrarNumero = false,
            )
            TextoFicha(texto, libre = ficha.tipo == TipoManiobra.OTRA, estilo, Modifier.weight(1f))
        }
    }
}

/**
 * La letra de la ficha: la más grande, hasta 12 dp × [ff], con la que los textos más largos ([frasesPeorCasoFicha])
 * caben en una línea en los [anchoPx] de la ficha, junto a «Luego» y al icono.
 */
@Composable
private fun letraFicha(
    anchoPx: Int,
    ff: Float,
    base: TextStyle,
    luego: String,
): Dp {
    val peores = frasesPeorCasoFicha()
    val medidor = rememberTextMeasurer()
    val densidad = LocalDensity.current
    return remember(anchoPx, densidad, ff, base, luego, peores) {
        val icono = TAMANO_ICONO_SIGUIENTE * ff
        val fijos = with(densidad) { (HUECO_BANNER * 2 + icono + HUECO_FICHA * 2).roundToPx() }
        mayorTamanoQueCabe(FRASE_SIGUIENTE * ff, FRASE_SIGUIENTE) { dp ->
            val estilo = estiloFicha(base, dp, densidad)
            val libre = anchoPx - fijos - medidor.measure(luego, estilo).size.width
            peores.all { cabeSinPartir(medidor, sinSaltoEnGuion(it), estilo, libre, 1) }
        }
    }
}

/** El texto de la ficha en una línea: la instrucción libre de Valhalla (OTRA) acaba en «…»; las demás nunca. */
@Composable
private fun TextoFicha(
    texto: String,
    libre: Boolean,
    estilo: TextStyle,
    modifier: Modifier,
) {
    if (libre) {
        Text(text = texto, modifier = modifier, style = estilo, maxLines = 1, overflow = TextOverflow.Ellipsis)
    } else {
        TextoSinCortes(texto = texto, estilo = estilo, lineas = 1, modifier = modifier)
    }
}

private fun estiloFicha(
    base: TextStyle,
    tamano: Dp,
    densidad: Density,
): TextStyle =
    with(densidad) {
        base.copy(
            fontSize = tamano.toSp(),
            fontWeight = FontWeight.SemiBold,
            lineHeight = (tamano * RELACION_LINEA_FICHA).toSp(),
        )
    }

/**
 * Los textos más largos que puede llevar la ficha «Luego»: las frases más largas del glosario con una placa de vía
 * ancha detrás (las placas de carretera se quedan en la ficha) y la rotonda compacta con la décima salida, con y sin
 * placa.
 */
@Composable
private fun frasesPeorCasoFicha(): List<String> {
    val rotonda = stringResource(R.string.maniobra_luego_rotonda_via, SALIDA_PEOR_CASO, PLACA_PEOR_CASO)
    val rotondaSola = stringResource(R.string.maniobra_luego_rotonda, SALIDA_PEOR_CASO)
    return remember(rotonda, rotondaSola) {
        FRASES_PEOR_CASO_BANNER.map { "$it, $PLACA_PEOR_CASO" } + listOf(rotonda, rotondaSola)
    }
}
