package app.trombito.rallycopilot.ui.comun

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit

/**
 * Texto de tamaño fijo que ocupa siempre [lineas] líneas de alto de [estilo] (`minLines` = `maxLines`; el estilo lleva
 * el color y `lineHeight` en sp): no cambia de letra ni de alto según el contenido, no se mueve y, por defecto, nunca
 * acaba en «…». Parte el texto solo entre palabras, hasta [lineas] líneas, y va arriba (una frase de una línea no
 * baja respecto a una de dos). Si no cupiera así (una palabra más ancha que el espacio o más líneas de las permitidas)
 * es un fallo de tamaño de la letra, que tienen que detectar los tests de quien lo use; con [elipsis] (solo para
 * texto libre que no se puede acotar, como la instrucción de Valhalla) lo que sobra se sustituye por «…».
 * [modifier] va al propio texto (etiquetas de test, ancho, peso).
 */
@Composable
fun TextoSinCortes(
    texto: String,
    estilo: TextStyle,
    lineas: Int,
    modifier: Modifier = Modifier,
    elipsis: Boolean = false,
) {
    val visible = remember(texto) { sinSaltoEnGuion(texto) }
    Text(
        text = visible,
        modifier = modifier,
        style = estilo,
        minLines = lineas,
        maxLines = lineas,
        overflow = if (elipsis) TextOverflow.Ellipsis else TextOverflow.Clip,
    )
}

private val GUION_ENTRE_PALABRA = Regex("""(?<=[\p{L}\d])-(?=[\p{L}\d])""")

/** «Ma-10» no se parte tras el guion: el guion pasa a ser el no separable (U+2011). */
internal fun sinSaltoEnGuion(texto: String): String = GUION_ENTRE_PALABRA.replace(texto, "\u2011")

/**
 * Tamaño de letra de [dp] dp reales: no crece con la letra del sistema. Para las cajas de tamaño fijo del HUD (banner
 * de
 * maniobra, notas), donde el texto tiene que caber en su sitio con cualquier escala de letra.
 */
@Composable
fun tamanoSinEscala(dp: Dp): TextUnit = with(LocalDensity.current) { dp.toSp() }
