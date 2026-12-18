@file:Suppress("TooManyFunctions") // posiciones de la escalera y un dibujo por cada una de sus partes

package app.trombito.rallycopilot.ui.perfil.vitrina

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.perfil.Baremos
import app.trombito.rallycopilot.motor.perfil.EstadoMedalla
import app.trombito.rallycopilot.motor.perfil.NivelMedalla
import app.trombito.rallycopilot.motor.perfil.SentidoMedalla
import app.trombito.rallycopilot.ui.mistramos.formatearFechaCorta
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import kotlin.math.roundToInt

internal const val POSICION_BRONCE = 0.15f
internal const val POSICION_PLATA = 0.50f
internal const val POSICION_ORO = 0.85f

private const val MARGEN_TU_NIVELES = 0.03f
private const val MARGEN_TU_ETIQUETA = 0.04f
private const val ESCALA_ETIQUETA_MAYOR = 1.5
private const val ESCALA_ETIQUETA_MENOR = 2.5
private const val MITAD = 0.5f

/** Cuánto de [desde]–[hasta] ha recorrido [valor], de 0 a 1. */
private fun fraccion(
    valor: Double,
    desde: Double,
    hasta: Double,
): Float = if (hasta <= desde) 1f else ((valor - desde) / (hasta - desde)).coerceIn(0.0, 1.0).toFloat()

private fun mezcla(
    desde: Float,
    hasta: Float,
    fraccion: Float,
): Float = desde + (hasta - desde) * fraccion

/**
 * Dónde cae el valor del piloto en la escalera de un trofeo por niveles, de 0 a 1 de ancho: bronce, plata y oro están
 * al 15 %, 50 % y 85 %, y entre ellos el valor se reparte en línea recta. Antes del bronce recorre el 0–15 % desde 0 y
 * pasado el oro sigue hasta el borde con el mismo paso que hay entre plata y oro. Siempre dentro del 3–97 %.
 */
internal fun posicionTuNiveles(
    valor: Double,
    baremos: Baremos,
): Float {
    val posicion =
        when {
            valor < baremos.bronce -> {
                mezcla(0f, POSICION_BRONCE, fraccion(valor, 0.0, baremos.bronce))
            }

            valor < baremos.plata -> {
                mezcla(POSICION_BRONCE, POSICION_PLATA, fraccion(valor, baremos.bronce, baremos.plata))
            }

            valor < baremos.oro -> {
                mezcla(POSICION_PLATA, POSICION_ORO, fraccion(valor, baremos.plata, baremos.oro))
            }

            else -> {
                mezcla(POSICION_ORO, 1f, fraccion(valor, baremos.oro, baremos.oro + (baremos.oro - baremos.plata)))
            }
        }
    return posicion.coerceIn(MARGEN_TU_NIVELES, 1f - MARGEN_TU_NIVELES)
}

/** El final de la escala de una etiqueta: 1,5 veces el umbral si se gana con «al menos»; 2,5 con «como mucho». */
internal fun escalaEtiqueta(
    umbral: Double,
    sentido: SentidoMedalla,
): Double {
    val fin = umbral * if (sentido == SentidoMedalla.MAYOR) ESCALA_ETIQUETA_MAYOR else ESCALA_ETIQUETA_MENOR
    return if (fin > 0.0) fin else 1.0
}

/**
 * Dónde cae un [valor] en la escala de una etiqueta (de 0 a 1 de ancho, dentro del 4–96 %). Con «como mucho» la
 * escala va invertida: menos es mejor y lo bueno queda siempre a la derecha, como en «al menos».
 */
internal fun posicionEtiqueta(
    valor: Double,
    umbral: Double,
    sentido: SentidoMedalla,
): Float {
    val recorrido = (valor / escalaEtiqueta(umbral, sentido)).coerceIn(0.0, 1.0).toFloat()
    val posicion = if (sentido == SentidoMedalla.MAYOR) recorrido else 1f - recorrido
    return posicion.coerceIn(MARGEN_TU_ETIQUETA, 1f - MARGEN_TU_ETIQUETA)
}

/** Un trofeo pequeño de la escalera: dónde va, cómo se ve y lo que se escribe debajo. */
private class HitoEscalera(
    val posicion: Float,
    val aspecto: AspectoTrofeo,
    val apagado: Boolean,
    val texto: String,
    val fecha: String?,
)

/**
 * La escalera de baremos de un trofeo: en uno por niveles, el bronce, la plata y el oro con su cifra (y su fecha si ya
 * se alcanzaron) a lo largo de una pista; en una etiqueta, su único umbral con «al menos» o «como mucho». Siempre
 * lleva el «tú · valor» en el punto que le toca al piloto. Si no hay valor (bloqueado) no hay marca.
 */
@Composable
internal fun EscaleraBaremos(
    estado: EstadoMedalla,
    modifier: Modifier = Modifier,
) {
    val medalla = estado.medalla
    val baremos = medalla.baremos
    val valor = estado.valor
    val hitos = if (baremos != null) hitosDeNiveles(estado, baremos) else listOf(hitoDeEtiqueta(estado))
    val posicionTu =
        valor?.let {
            if (baremos != null) {
                posicionTuNiveles(it, baremos)
            } else {
                posicionEtiqueta(it, medalla.umbral ?: 0.0, medalla.sentido)
            }
        }
    val descripcion = descripcionEscalera(estado, hitos)
    Column(
        modifier
            .fillMaxWidth()
            .testTag(ETIQUETA_HOJA_ESCALERA)
            .semantics(mergeDescendants = true) { contentDescription = descripcion },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = tituloEscalera(estado),
            style = EtiquetaIcono,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (valor != null && posicionTu != null) {
            MarcaTu(stringResource(R.string.vitrina_tu, textoValor(medalla.unidad, valor)), posicionTu)
        }
        PistaEscalera(posicionTu, hitos.map { it.posicion }, baremos != null)
        val clave = TrazosTrofeo.claveDe(medalla.id)
        Box(Modifier.fillMaxWidth()) {
            hitos.forEach { hito -> TrofeoDeEscalera(hito, clave, Modifier.centradoEn(hito.posicion)) }
        }
    }
}

/** La escalera dicha de corrido para TalkBack: sus cifras y, si hay, dónde está el piloto. */
@Composable
private fun descripcionEscalera(
    estado: EstadoMedalla,
    hitos: List<HitoEscalera>,
): String {
    val titulo = tituloEscalera(estado)
    val escalera =
        if (hitos.size == NivelMedalla.entries.size) {
            stringResource(R.string.vitrina_escalera_niveles, titulo, hitos[0].texto, hitos[1].texto, hitos[2].texto)
        } else {
            stringResource(R.string.vitrina_escalera_umbral, titulo, hitos.first().texto)
        }
    val valor = estado.valor ?: return escalera
    return stringResource(R.string.vitrina_escalera_tu, escalera, textoValor(estado.medalla.unidad, valor))
}

@Composable
private fun tituloEscalera(estado: EstadoMedalla): String {
    val medalla = estado.medalla
    return if (medalla.porNiveles) {
        val baremos = stringResource(R.string.vitrina_baremos)
        stringResource(R.string.vitrina_union, baremos, textoUnidad(medalla.unidad))
    } else {
        val umbral = stringResource(R.string.vitrina_umbral)
        val mayor = medalla.sentido == SentidoMedalla.MAYOR
        val sentido = stringResource(if (mayor) R.string.vitrina_al_menos else R.string.vitrina_como_mucho)
        stringResource(R.string.vitrina_union, umbral, sentido)
    }
}

/** Bronce, plata y oro con su cifra; los ya alcanzados en color y con su fecha (o «—» si no se sabe). */
@Composable
private fun hitosDeNiveles(
    estado: EstadoMedalla,
    baremos: Baremos,
): List<HitoEscalera> {
    val decimales = decimalesDe(estado.medalla.unidad)
    val actual = estado.nivel
    val sinFecha = stringResource(R.string.vitrina_sin_fecha)
    return NivelMedalla.entries.map { nivel ->
        val alcanzado = actual != null && actual.ordinal >= nivel.ordinal
        HitoEscalera(
            posicion = posicionDeNivel(nivel),
            aspecto = AspectoTrofeo.Metalico(nivel),
            apagado = !alcanzado,
            texto = numeroEs(baremos.de(nivel), decimales),
            fecha = if (alcanzado) estado.fechas[nivel]?.let { formatearFechaCorta(it) } ?: sinFecha else null,
        )
    }
}

@Composable
private fun hitoDeEtiqueta(estado: EstadoMedalla): HitoEscalera {
    val medalla = estado.medalla
    val umbral = medalla.umbral ?: 0.0
    return HitoEscalera(
        posicion = posicionEtiqueta(umbral, umbral, medalla.sentido),
        aspecto = AspectoTrofeo.Escudo(medalla.picante),
        apagado = !estado.conseguida,
        texto = textoValor(medalla.unidad, umbral),
        fecha = null,
    )
}

private fun posicionDeNivel(nivel: NivelMedalla): Float =
    when (nivel) {
        NivelMedalla.BRONCE -> POSICION_BRONCE
        NivelMedalla.PLATA -> POSICION_PLATA
        NivelMedalla.ORO -> POSICION_ORO
    }

/** Centra un hijo en [posicion] (0..1) del ancho disponible, arriba del todo, sin que se salga por los lados. */
private fun Modifier.centradoEn(posicion: Float): Modifier =
    layout { medible, restricciones ->
        val colocable = medible.measure(restricciones.copy(minWidth = 0, minHeight = 0))
        val ancho = restricciones.maxWidth
        val x = (ancho * posicion - colocable.width / 2f).roundToInt().coerceIn(0, maxOf(ancho - colocable.width, 0))
        layout(ancho, colocable.height) { colocable.place(x, 0) }
    }

/** La etiqueta «tú · valor» sobre la pista, centrada en su sitio mientras quepa dentro. */
@Composable
private fun MarcaTu(
    texto: String,
    posicion: Float,
) {
    Box(Modifier.fillMaxWidth()) {
        Text(
            text = texto,
            style = EtiquetaIcono,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 2,
            textAlign = TextAlign.Center,
            modifier =
                Modifier
                    .centradoEn(posicion)
                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** La pista: la ranura, lo recorrido hasta el piloto en latón, una marca por cada hito y el punto del piloto. */
@Composable
private fun PistaEscalera(
    posicionTu: Float?,
    marcas: List<Float>,
    conRelleno: Boolean,
) {
    val esquema = MaterialTheme.colorScheme
    val laton = paletaVitrina().laton2
    Canvas(Modifier.fillMaxWidth().height(16.dp)) {
        val grosor = 6.dp.toPx()
        val y = (size.height - grosor) / 2f
        val esquina = CornerRadius(grosor / 2f)
        drawRoundRect(esquema.surfaceContainerHighest, Offset(0f, y), Size(size.width, grosor), esquina)
        if (posicionTu != null && conRelleno) {
            drawRoundRect(
                Brush.horizontalGradient(listOf(laton, esquema.primary), startX = 0f, endX = size.width),
                Offset(0f, y),
                Size(size.width * posicionTu, grosor),
                esquina,
            )
        }
        marcas.forEach { drawCircle(esquema.outline, 3.dp.toPx(), Offset(size.width * it, size.height * MITAD)) }
        if (posicionTu != null) {
            val centro = Offset(size.width * posicionTu, size.height * MITAD)
            drawCircle(esquema.surfaceContainerHigh, 8.dp.toPx(), centro)
            drawCircle(esquema.primary, 6.dp.toPx(), centro)
        }
    }
}

@Composable
private fun TrofeoDeEscalera(
    hito: HitoEscalera,
    clave: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.widthIn(max = 150.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Trofeo(hito.aspecto, clave, 34.dp, apagado = hito.apagado, sombra = false)
        Text(
            text = hito.texto,
            style = EtiquetaIcono,
            color =
                if (hito.apagado) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        if (hito.fecha != null) {
            Text(
                text = hito.fecha,
                style = Ayuda.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
