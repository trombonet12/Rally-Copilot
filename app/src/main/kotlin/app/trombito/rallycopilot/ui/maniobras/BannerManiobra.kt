package app.trombito.rallycopilot.ui.maniobras

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.motor.ruta.TipoManiobra
import app.trombito.rallycopilot.ui.comun.PlacaCarretera
import app.trombito.rallycopilot.ui.comun.TamanoPlaca
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.TextoSinCortes
import app.trombito.rallycopilot.ui.comun.VarianteTarjeta
import app.trombito.rallycopilot.ui.comun.tamanoSinEscala
import app.trombito.rallycopilot.ui.theme.CifraMedia
import app.trombito.rallycopilot.ui.theme.LimitarEscalaHud
import app.trombito.rallycopilot.ui.theme.LocalTamanoTextoConduccion
import app.trombito.rallycopilot.ui.theme.SobreMapa
import app.trombito.rallycopilot.ui.theme.factorCartel

const val ETIQUETA_BANNER = "banner_maniobra"
const val ETIQUETA_BANNER_DISTANCIA = "banner_distancia"
const val ETIQUETA_BANNER_FRASE = "banner_frase"
const val ETIQUETA_BANNER_CALLE = "banner_calle"
const val ETIQUETA_BANNER_SIGUIENTE = "banner_siguiente"

private val RADIO_BANNER = 16.dp
private val RELLENO_BANNER = 8.dp
private val RELLENO_COMPACTO = 6.dp
internal val HUECO_BANNER = 8.dp
private val HUECO_TEXTOS = 2.dp
private val TAMANO_ICONO = 38.dp
private val TAMANO_ICONO_COMPACTO = 26.dp
private val FRASE_COMPACTA = 14.dp
private val ALTO_LINEA_COMPACTA = 18.dp
private val RELLENO_PLACA = 8.dp
private const val FRACCION_COMPACTO = 0.6f

/** La cifra de la distancia en una línea del banner apaisado (la del vertical está en `BannerTextos`). */
private val CIFRA_BANNER_COMPACTO = CifraMedia.copy(fontSize = 20.sp, lineHeight = 22.sp)

/** Estilo único de los iconos del banner (flecha de trazo grueso; el estilo elegido en Ajustes se ignora). */
internal val VARIANTE_BANNER = VarianteManiobra.CHEVRON_HUD

/** Cuánto crece el banner apaisado (una sola línea) para el factor [f] del cartel: una fracción, va justo de ancho. */
internal fun factorCompacto(f: Float): Float = 1f + (f - 1f) * FRACCION_COMPACTO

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
 * línea). Esas son las medidas de la 2.5: el tamaño del texto de conducción elegido en Ajustes las multiplica
 * ([LocalTamanoTextoConduccion]; por defecto ×1,4 el icono, la cifra, la frase y la calle; ver `BannerTextos`). La
 * altura solo cambia entre con calle y sin ella.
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
    val f = LocalTamanoTextoConduccion.current.factorCartel()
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
                val fc = factorCompacto(f)
                // Alto fijo, mayor que el de cualquier placa (sigue la escala de la letra), con o sin ella.
                val altoCompacto =
                    with(LocalDensity.current) { TamanoPlaca.PEQUENA.fuente.toDp() } * 1.8f + RELLENO_PLACA
                Row(
                    modifier = Modifier.height(altoCompacto),
                    horizontalArrangement = Arrangement.spacedBy(HUECO_BANNER),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconoDelBanner(tipo, TAMANO_ICONO_COMPACTO * fc, salidaRotonda)
                    TextosCompactos(textos, fc, Modifier.weight(1f))
                    if (via != null) PlacaCarretera(via, tamano = TamanoPlaca.PEQUENA)
                }
            } else {
                val ficha = siguiente?.let { FichaSiguiente(it.first, it.second, siguienteSalida, siguienteVia) }
                Column(verticalArrangement = Arrangement.spacedBy(HUECO_BANNER)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(HUECO_BANNER),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconoDelBanner(tipo, TAMANO_ICONO * f, salidaRotonda)
                        TextosCompletos(textos, via, f, Modifier.weight(1f))
                    }
                    if (ficha != null) FilaSiguiente(ficha, f)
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
internal data class TextosBanner(
    val distanciaM: Double,
    val frase: String,
    val calle: String?,
    val libre: Boolean,
)

/**
 * Distancia con la placa de la vía en su fila (alto fijo, con o sin placa), la frase en una caja de dos líneas de alto
 * fijo con letra fija (ver [FraseBanner]) y, solo si la hay, la calle, que es lo único que puede acabar en «…». No hay
 * huecos reservados: el banner solo cambia de alto entre con calle y sin ella. [f] es el factor del cartel.
 */
@Composable
private fun TextosCompletos(
    textos: TextosBanner,
    via: String?,
    f: Float,
    modifier: Modifier,
) {
    val altoFila = with(LocalDensity.current) { TamanoPlaca.PEQUENA.fuente.toDp() } * 1.8f + RELLENO_PLACA
    BoxWithConstraints(modifier) {
        val anchoFilaPx = constraints.maxWidth
        Column(verticalArrangement = Arrangement.spacedBy(HUECO_TEXTOS)) {
            Row(
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = altoFila),
                horizontalArrangement = Arrangement.spacedBy(HUECO_BANNER),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DistanciaBanner(textos.distanciaM, f, anchoFilaPx, Modifier.weight(1f))
                if (via != null) PlacaCarretera(via, tamano = TamanoPlaca.PEQUENA)
            }
            FraseBanner(textos, f)
            if (textos.calle != null) CalleBanner(textos.calle, f, Modifier.fillMaxWidth())
        }
    }
}

/**
 * Distancia, frase y calle en una sola línea. La frase manda: va a su ancho natural (se prueba que cabe) y la calle,
 * si hay, ocupa lo que quede y acaba en «…» si no cabe. [fc] es el factor del modo apaisado ([factorCompacto]).
 */
@Composable
private fun TextosCompactos(
    textos: TextosBanner,
    fc: Float,
    modifier: Modifier,
) {
    val estiloFrase =
        estiloFraseCompacta(tamanoSinEscala(FRASE_COMPACTA * fc), tamanoSinEscala(ALTO_LINEA_COMPACTA * fc))
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(HUECO_BANNER),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = formatearDistanciaManiobra(textos.distanciaM),
            modifier = Modifier.testTag(ETIQUETA_BANNER_DISTANCIA),
            color = SobreMapa.texto,
            style =
                CIFRA_BANNER_COMPACTO.copy(
                    fontSize = CIFRA_BANNER_COMPACTO.fontSize * fc,
                    lineHeight = CIFRA_BANNER_COMPACTO.lineHeight * fc,
                ),
            maxLines = 1,
        )
        TextoSinCortes(
            texto = textos.frase,
            estilo = estiloFrase,
            lineas = 1,
            modifier = Modifier.testTag(ETIQUETA_BANNER_FRASE),
            elipsis = textos.libre,
        )
        if (textos.calle != null) CalleBanner(textos.calle, fc, Modifier.weight(1f, fill = false))
    }
}
