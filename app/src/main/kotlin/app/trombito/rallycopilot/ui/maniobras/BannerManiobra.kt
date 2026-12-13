package app.trombito.rallycopilot.ui.maniobras

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.ruta.TipoManiobra
import app.trombito.rallycopilot.ui.comun.PlacaCarretera
import app.trombito.rallycopilot.ui.comun.TamanoPlaca
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.TextoSinCortes
import app.trombito.rallycopilot.ui.comun.VarianteTarjeta
import app.trombito.rallycopilot.ui.comun.tamanoSinEscala
import app.trombito.rallycopilot.ui.theme.CifraMedia
import app.trombito.rallycopilot.ui.theme.LimitarEscalaHud
import app.trombito.rallycopilot.ui.theme.SobreMapa

const val ETIQUETA_BANNER = "banner_maniobra"
const val ETIQUETA_BANNER_DISTANCIA = "banner_distancia"
const val ETIQUETA_BANNER_FRASE = "banner_frase"
const val ETIQUETA_BANNER_CALLE = "banner_calle"
const val ETIQUETA_BANNER_SIGUIENTE = "banner_siguiente"

private val RADIO_BANNER = 16.dp
private val RELLENO_BANNER = 8.dp
private val RELLENO_COMPACTO = 6.dp
private val HUECO_BANNER = 8.dp
private val HUECO_TEXTOS = 2.dp
private val TAMANO_ICONO = 38.dp
private val TAMANO_ICONO_COMPACTO = 26.dp
private val TAMANO_ICONO_SIGUIENTE = 20.dp
private val ALTO_FICHA_SIGUIENTE = 30.dp
private val RADIO_FICHA_SIGUIENTE = 10.dp
private const val OPACIDAD_FICHA = 0.1f

/** Cifra de la distancia del banner (estilo local: [CifraMedia] del tema es de la píldora y no se toca). */
private val CIFRA_BANNER = CifraMedia.copy(fontSize = 28.sp, lineHeight = 30.sp)
private val CIFRA_BANNER_COMPACTO = CifraMedia.copy(fontSize = 20.sp, lineHeight = 22.sp)

/**
 * Letras fijas del banner: no cambian según el texto ni crecen con la letra del sistema ([tamanoSinEscala]), y las
 * cajas tienen alto fijo. La frase, de 14 dp en una línea (todas las del glosario de `FrasesManiobra` caben, partidas
 * solo entre palabras, a 309 dp —un 8 % menos que 336, margen para la fuente de otras marcas—, con la placa en la
 * fila de la distancia y no en la de la frase; lo comprueba `BannerManiobraTextoLargoTest`). La calle va debajo, a
 * 13 dp, solo si la hay, y es lo único que acaba en «…» (con la instrucción libre de Valhalla, tipo OTRA, que no se
 * puede acotar: hasta dos líneas). La ficha «Luego» es de una línea de 12 dp. Compacto (apaisado): 14 sp en una línea.
 */
private val FRASE_BANNER = 14.dp
private val ALTO_LINEA_FRASE = 18.dp
private val FRASE_COMPACTA = 14.sp
private val ALTO_LINEA_COMPACTA = 18.sp
private val CALLE_BANNER = 13.dp
private val ALTO_LINEA_CALLE = 17.dp
private val RELLENO_PLACA = 8.dp
private val FRASE_SIGUIENTE = 12.dp
private val ALTO_LINEA_SIGUIENTE = 16.dp

/** Estilo único de los iconos del banner (flecha de trazo grueso; el estilo elegido en Ajustes se ignora). */
private val VARIANTE_BANNER = VarianteManiobra.CHEVRON_HUD

/** Caja inclinada tipo HUD de retransmisión: paralelogramo con las esquinas superior e inferior desplazadas [sesgo]. */
internal class ParalelogramoShape(
    private val sesgo: Dp,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val s = with(density) { sesgo.toPx() }.coerceAtMost(size.width / 2)
        return Outline.Generic(
            Path().apply {
                moveTo(s, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width - s, size.height)
                lineTo(0f, size.height)
                close()
            },
        )
    }
}

/**
 * Banner superior de la próxima maniobra, variante única. Sigue el tema: en oscuro, tarjeta de carbón opaco con texto
 * claro y ámbar; en claro, superficie clara con texto oscuro y latón ([SobreMapa]). A todo el ancho, con borde de
 * acento, barra roja de 4 dp a la izquierda (acento, nunca relleno), flecha de 38 dp (los iconos se recolorean con el
 * tema: [paletaIconoManiobra]), a la derecha un bloque compacto y alineado: distancia en cursiva Black de 28 sp con la
 * placa de la vía en su misma fila, la frase debajo y, solo si la hay, la calle. Si hay maniobra siguiente, una ficha
 * de 30 dp de alto a todo el ancho bajo el conjunto («Luego ↰ izquierda», icono de 20 dp y texto de 12 dp en una
 * línea). La altura solo cambia entre con calle y sin ella.
 * El escalado de la fuente del sistema se limita a 1,3 ([LimitarEscalaHud]). [salidaRotonda] pone el número de salida
 * en el icono. [via] es el `ref` de la vía de
 * la maniobra. Con [compacto] (pantalla apaisada) va en una sola línea baja y sin maniobra siguiente.
 *
 * El antiguo estilo de iconos de Ajustes (`EstiloManiobras`: chevron, placa roja o nota) sigue guardado en la base de
 * datos pero se ignora: el banner usa siempre los iconos de flecha.
 * [calle] es el nombre de la calle (sin placa), en su propia línea.
 */
@Composable
@Suppress("LongParameterList") // firma fijada por el diseño: tipo, distancia, frase y siguiente
fun BannerManiobra(
    tipo: TipoManiobra,
    distanciaM: Double,
    frase: String,
    siguiente: Pair<TipoManiobra, String>?,
    modifier: Modifier = Modifier,
    salidaRotonda: Int? = null,
    via: String? = null,
    compacto: Boolean = false,
    siguienteSalida: Int? = null,
    siguienteVia: String? = null,
    calle: String? = null,
) {
    LimitarEscalaHud {
        TarjetaWrc(
            modifier = modifier.fillMaxWidth().testTag(ETIQUETA_BANNER).semantics(mergeDescendants = true) {},
            variante = VarianteTarjeta.MAPA,
            activa = true,
            acentoRojo = true,
            forma = RoundedCornerShape(RADIO_BANNER),
            relleno = if (compacto) RELLENO_COMPACTO else RELLENO_BANNER,
            opaca = true,
        ) {
            val textos = TextosBanner(distanciaM, frase, calle, libre = tipo == TipoManiobra.OTRA)
            if (compacto) {
                // Alto fijo, mayor que el de cualquier placa (sigue la escala de la letra), con o sin ella.
                val altoCompacto =
                    with(LocalDensity.current) { TamanoPlaca.PEQUENA.fuente.toDp() } * 1.8f + RELLENO_PLACA
                Row(
                    modifier = Modifier.height(altoCompacto),
                    horizontalArrangement = Arrangement.spacedBy(HUECO_BANNER),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconoDelBanner(tipo, TAMANO_ICONO_COMPACTO, salidaRotonda)
                    TextosCompactos(textos, Modifier.weight(1f))
                    if (via != null) PlacaCarretera(via, tamano = TamanoPlaca.PEQUENA)
                }
            } else {
                val ficha = siguiente?.let { FichaSiguiente(it.first, it.second, siguienteSalida, siguienteVia) }
                Column(verticalArrangement = Arrangement.spacedBy(HUECO_BANNER)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(HUECO_BANNER),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconoDelBanner(tipo, TAMANO_ICONO, salidaRotonda)
                        TextosCompletos(textos, via, Modifier.weight(1f))
                    }
                    if (ficha != null) FilaSiguiente(ficha)
                }
            }
        }
    }
}

@Composable
private fun IconoDelBanner(
    tipo: TipoManiobra,
    tamano: Dp,
    salidaRotonda: Int?,
) {
    IconoManiobra(
        tipo = tipo,
        variante = VARIANTE_BANNER,
        tamano = tamano,
        salidaRotonda = salidaRotonda,
        decorativo = true,
    )
}

/** Los textos del banner: [libre] es la instrucción libre de Valhalla (OTRA), la única frase que puede llevar «…». */
private data class TextosBanner(
    val distanciaM: Double,
    val frase: String,
    val calle: String?,
    val libre: Boolean,
)

/** La maniobra siguiente de la ficha «Luego»: su frase y, en las rotondas, ordinal de salida y vía. */
private data class FichaSiguiente(
    val tipo: TipoManiobra,
    val frase: String,
    val salida: Int?,
    val via: String?,
)

/**
 * Distancia con la placa de la vía en su fila (alto fijo, con o sin placa), la frase en una caja de una línea de alto
 * fijo con letra fija (ver [TextoSinCortes]) y, solo si la hay, la calle, que es lo único que puede acabar en «…».
 * No hay huecos reservados: el banner solo cambia de alto entre con calle y sin ella.
 */
@Composable
private fun TextosCompletos(
    textos: TextosBanner,
    via: String?,
    modifier: Modifier,
) {
    val altoFila = with(LocalDensity.current) { TamanoPlaca.PEQUENA.fuente.toDp() } * 1.8f + RELLENO_PLACA
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HUECO_TEXTOS)) {
        Row(
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = altoFila),
            horizontalArrangement = Arrangement.spacedBy(HUECO_BANNER),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatearDistanciaManiobra(textos.distanciaM),
                modifier = Modifier.weight(1f).testTag(ETIQUETA_BANNER_DISTANCIA),
                color = SobreMapa.texto,
                style = CIFRA_BANNER,
                maxLines = 1,
            )
            if (via != null) PlacaCarretera(via, tamano = TamanoPlaca.PEQUENA)
        }
        Frase(textos)
        if (textos.calle != null) TextoCalle(textos.calle, Modifier.fillMaxWidth())
    }
}

/** La frase de la maniobra: una línea fija; la instrucción libre de Valhalla (OTRA), hasta dos con «…». */
@Composable
private fun Frase(textos: TextosBanner) {
    val estilo = estiloFrase(tamanoSinEscala(FRASE_BANNER), tamanoSinEscala(ALTO_LINEA_FRASE))
    if (textos.libre) {
        Text(
            text = textos.frase,
            modifier = Modifier.testTag(ETIQUETA_BANNER_FRASE),
            style = estilo,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    } else {
        TextoSinCortes(
            texto = textos.frase,
            estilo = estilo,
            lineas = 1,
            modifier = Modifier.testTag(ETIQUETA_BANNER_FRASE),
        )
    }
}

@Composable
private fun TextoCalle(
    calle: String,
    modifier: Modifier,
) {
    Text(
        text = calle,
        modifier = modifier.testTag(ETIQUETA_BANNER_CALLE),
        style = estiloCalle(),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun estiloCalle() =
    MaterialTheme.typography.bodyMedium.copy(
        fontSize = tamanoSinEscala(CALLE_BANNER),
        lineHeight = tamanoSinEscala(ALTO_LINEA_CALLE),
        fontWeight = FontWeight.SemiBold,
        color = SobreMapa.textoSecundario,
    )

@Composable
private fun estiloFrase(
    tamano: TextUnit,
    altoLinea: TextUnit,
) = MaterialTheme.typography.titleMedium.copy(
    fontSize = tamano,
    lineHeight = altoLinea,
    fontWeight = FontWeight.Bold,
    color = SobreMapa.texto,
)

/**
 * Distancia, frase y calle en una sola línea. La frase manda: va a su ancho natural (se prueba que cabe) y la calle,
 * si hay, ocupa lo que quede y acaba en «…» si no cabe.
 */
@Composable
private fun TextosCompactos(
    textos: TextosBanner,
    modifier: Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(HUECO_BANNER),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = formatearDistanciaManiobra(textos.distanciaM),
            modifier = Modifier.testTag(ETIQUETA_BANNER_DISTANCIA),
            color = SobreMapa.texto,
            style = CIFRA_BANNER_COMPACTO,
            maxLines = 1,
        )
        TextoSinCortes(
            texto = textos.frase,
            estilo = estiloFrase(FRASE_COMPACTA, ALTO_LINEA_COMPACTA),
            lineas = 1,
            modifier = Modifier.testTag(ETIQUETA_BANNER_FRASE),
            elipsis = textos.libre,
        )
        if (textos.calle != null) TextoCalle(textos.calle, Modifier.weight(1f, fill = false))
    }
}

/**
 * Ficha de la maniobra siguiente: «Luego» + icono de 20 dp + texto, en una banda de 30 dp de alto y todo el ancho del
 * banner, con un fondo un poco distinto del panel (sigue el tema) para que se lea como una pieza propia. El texto va
 * a 12 dp en una línea, sin «…» (salvo la instrucción libre de Valhalla); las rotondas van compactas: «Rotonda · 2.ª
 * salida» o «Rotonda · 1.ª · AP-1».
 */
@Composable
private fun FilaSiguiente(ficha: FichaSiguiente) {
    val compactaRotonda = ficha.tipo == TipoManiobra.ROTONDA_ENTRADA && ficha.salida != null
    val texto =
        when {
            !compactaRotonda -> ficha.frase
            ficha.via != null -> stringResource(R.string.maniobra_luego_rotonda_via, ficha.salida ?: 0, ficha.via)
            else -> stringResource(R.string.maniobra_luego_rotonda, ficha.salida ?: 0)
        }
    val estilo =
        MaterialTheme.typography.bodyMedium.copy(
            fontSize = tamanoSinEscala(FRASE_SIGUIENTE),
            fontWeight = FontWeight.SemiBold,
            lineHeight = tamanoSinEscala(ALTO_LINEA_SIGUIENTE),
            color = SobreMapa.texto,
        )
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(ETIQUETA_BANNER_SIGUIENTE)
                .background(SobreMapa.texto.copy(alpha = OPACIDAD_FICHA), RoundedCornerShape(RADIO_FICHA_SIGUIENTE))
                .height(ALTO_FICHA_SIGUIENTE)
                .padding(horizontal = HUECO_BANNER),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.maniobra_luego),
            color = SobreMapa.textoSecundario,
            style = estilo.copy(color = SobreMapa.textoSecundario),
            maxLines = 1,
        )
        IconoManiobra(
            tipo = ficha.tipo,
            variante = VARIANTE_BANNER,
            modifier = Modifier.size(TAMANO_ICONO_SIGUIENTE),
            tamano = TAMANO_ICONO_SIGUIENTE,
            salidaRotonda = ficha.salida,
            decorativo = true,
            mostrarNumero = false,
        )
        if (ficha.tipo == TipoManiobra.OTRA) {
            Text(
                text = texto,
                modifier = Modifier.weight(1f),
                style = estilo,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            TextoSinCortes(texto = texto, estilo = estilo, lineas = 1, modifier = Modifier.weight(1f))
        }
    }
}
