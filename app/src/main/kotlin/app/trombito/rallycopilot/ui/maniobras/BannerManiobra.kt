package app.trombito.rallycopilot.ui.maniobras

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.semantics.clearAndSetSemantics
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
private val TAMANO_ICONO = 38.dp
private val TAMANO_ICONO_COMPACTO = 26.dp
private val TAMANO_ICONO_SIGUIENTE = 20.dp
private val ALTO_FICHA_SIGUIENTE = 40.dp
private val RADIO_FICHA_SIGUIENTE = 10.dp
private val TEXTO_LUEGO = 12.sp

/** Cifra de la distancia del banner (estilo local: [CifraMedia] del tema es de la píldora y no se toca). */
private val CIFRA_BANNER = CifraMedia.copy(fontSize = 28.sp, lineHeight = 30.sp)
private val CIFRA_BANNER_COMPACTO = CifraMedia.copy(fontSize = 20.sp, lineHeight = 22.sp)

/**
 * Letras fijas del banner (no cambian según el texto; el alto de la caja tampoco). Frase: 13 sp en dos líneas de 17 sp,
 * el tamaño con el que caben en dos líneas, partidas solo entre palabras, todas las frases del glosario
 * (`FrasesManiobra`) con la placa de la vía al lado, a 360 dp y también un 8 % más estrecho (margen para la fuente de
 * otras marcas), 440 dpi y letra del sistema 1,3 (lo comprueba `BannerManiobraTextoLargoTest`). La calle va aparte,
 * a 13 sp, y es lo único que acaba en «…» (salvo la instrucción libre de Valhalla, tipo OTRA, que no se puede acotar).
 * Compacto (apaisado): 14 sp en una línea. Ficha «Luego»: 12 sp en dos líneas de 16 sp.
 */
private val FRASE_BANNER = 13.sp
private val ALTO_LINEA_FRASE = 17.sp
private val FRASE_COMPACTA = 14.sp
private val ALTO_LINEA_COMPACTA = 18.sp
private val CALLE_BANNER = 13.sp
private val ALTO_LINEA_CALLE = 17.sp
private val RELLENO_PLACA = 8.dp
private val FRASE_SIGUIENTE = 12.sp
private val ALTO_LINEA_SIGUIENTE = 16.sp
private val RELLENO_VERTICAL_FICHA = 4.dp
private const val LINEAS_FRASE = 2
private const val LINEAS_FICHA = 2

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
 * tema: [paletaIconoManiobra]), distancia en cursiva Black de 28 sp, la frase, la placa de la vía a la derecha y, si
 * la hay, la maniobra siguiente como ficha sólida de 40 dp de alto como mínimo («Luego ↰ izquierda», icono de 20 dp y
 * texto de 12 sp o más, sin recortar).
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
            // Compacto: alto fijo, mayor que el de cualquier placa (sigue la escala de la letra), con o sin ella.
            val altoCompacto = with(LocalDensity.current) { TamanoPlaca.PEQUENA.fuente.toDp() } * 1.8f + RELLENO_PLACA
            Row(
                modifier = if (compacto) Modifier.height(altoCompacto) else Modifier,
                horizontalArrangement = Arrangement.spacedBy(HUECO_BANNER),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconoManiobra(
                    tipo = tipo,
                    variante = VARIANTE_BANNER,
                    tamano = if (compacto) TAMANO_ICONO_COMPACTO else TAMANO_ICONO,
                    salidaRotonda = salidaRotonda,
                    decorativo = true,
                )
                val textos = TextosBanner(distanciaM, frase, calle, libre = tipo == TipoManiobra.OTRA)
                if (compacto) {
                    TextosCompactos(textos, Modifier.weight(1f))
                } else {
                    val ficha = siguiente?.let { FichaSiguiente(it.first, it.second, siguienteSalida, siguienteVia) }
                    TextosCompletos(textos, ficha, via, Modifier.weight(1f))
                }
                if (compacto && via != null) PlacaCarretera(via, tamano = TamanoPlaca.PEQUENA)
            }
        }
    }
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
 * Distancia, frase, calle y la maniobra siguiente. La distancia va en una línea; la frase, en una caja de dos líneas
 * de alto fijo con letra fija (ver [TextoSinCortes]); la calle, en su línea de alto fijo (reservada aunque no haya
 * calle), que es lo único que puede acabar en «…». El banner no cambia de tamaño con el texto.
 */
@Composable
private fun TextosCompletos(
    textos: TextosBanner,
    ficha: FichaSiguiente?,
    via: String?,
    modifier: Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        // La placa de la vía va junto a distancia, frase y calle; la ficha «Luego» tiene todo el ancho de debajo.
        Row(
            horizontalArrangement = Arrangement.spacedBy(HUECO_BANNER),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = formatearDistanciaManiobra(textos.distanciaM),
                    modifier = Modifier.testTag(ETIQUETA_BANNER_DISTANCIA),
                    color = SobreMapa.texto,
                    style = CIFRA_BANNER,
                    maxLines = 1,
                )
                TextoSinCortes(
                    texto = textos.frase,
                    estilo = estiloFrase(FRASE_BANNER, ALTO_LINEA_FRASE),
                    lineas = LINEAS_FRASE,
                    modifier = Modifier.testTag(ETIQUETA_BANNER_FRASE),
                    elipsis = textos.libre,
                )
                LineaCalle(textos.calle)
            }
            if (via != null) PlacaCarretera(via, tamano = TamanoPlaca.PEQUENA)
        }
        if (ficha != null) FilaSiguiente(ficha)
    }
}

/**
 * La calle de la maniobra, aparte de la frase: una línea que se reserva aunque no haya calle (alto fijo) y, si no cabe,
 * acaba en «…» (nunca se desplaza).
 */
@Composable
private fun LineaCalle(calle: String?) {
    Text(
        text = calle ?: " ",
        modifier = if (calle != null) Modifier.testTag(ETIQUETA_BANNER_CALLE) else Modifier.clearAndSetSemantics {},
        style = estiloCalle(),
        minLines = 1,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
    )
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
        fontSize = CALLE_BANNER,
        lineHeight = ALTO_LINEA_CALLE,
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
 * Ficha de la maniobra siguiente: «Luego» + icono de 20 dp + texto, sobre el panel sólido del tema, de alto fijo
 * (siempre dos líneas de texto, con 40 dp como mínimo) y ocupando el ancho de la columna (no se pega al borde ni se
 * recorta). El texto va a 12 sp fijos en dos líneas como máximo, partido solo entre palabras (sin «…»; no se
 * mueve). Las rotondas van compactas: «Rotonda · 2.ª salida» o «Rotonda · 1.ª · AP-1».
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
    Row(
        modifier =
            Modifier
                .padding(top = 2.dp)
                .fillMaxWidth()
                .testTag(ETIQUETA_BANNER_SIGUIENTE)
                .background(SobreMapa.panelOpaco, RoundedCornerShape(RADIO_FICHA_SIGUIENTE))
                .defaultMinSize(minHeight = ALTO_FICHA_SIGUIENTE)
                .padding(horizontal = 8.dp, vertical = RELLENO_VERTICAL_FICHA),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.maniobra_luego),
            color = SobreMapa.textoSecundario,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = TEXTO_LUEGO),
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
        Box(Modifier.weight(1f)) {
            TextoSinCortes(
                texto = texto,
                estilo =
                    MaterialTheme.typography.bodyMedium.copy(
                        fontSize = FRASE_SIGUIENTE,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = ALTO_LINEA_SIGUIENTE,
                        color = SobreMapa.texto,
                    ),
                lineas = LINEAS_FICHA,
                elipsis = ficha.tipo == TipoManiobra.OTRA,
            )
        }
    }
}
