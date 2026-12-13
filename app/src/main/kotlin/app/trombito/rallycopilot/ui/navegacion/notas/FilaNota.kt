package app.trombito.rallycopilot.ui.navegacion.notas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.NotaVisible
import app.trombito.rallycopilot.motor.notas.TipoAviso
import app.trombito.rallycopilot.ui.maniobras.ParalelogramoShape
import app.trombito.rallycopilot.ui.navegacion.guiado.ColoresGuiado
import app.trombito.rallycopilot.ui.theme.LocalColoresRally
import app.trombito.rallycopilot.ui.theme.LocalTemaOscuro

internal const val OPACIDAD_FONDO = 0.94f
private const val FRACCION_TEXTO_DISTANCIA = 0.6f
private val FONDO_ACTIVA_OSCURO = Color(0xFF2A2008)
private val SESGO = 10.dp

/**
 * Medidas de una fila: la primera nota va grande y las siguientes en pequeño. [texto] es el tamaño máximo de la letra
 * en dp reales (la letra real la elige [TextoNotaFijo] para el peor caso de todas las notas) y [lineas] las líneas
 * fijas del texto. Solo la grande (la primera nota) escribe la [distancia].
 */
@Suppress("LongParameterList") // todas las medidas de una fila, fijas por diseño
internal class Medidas(
    val icono: Dp,
    val texto: TextUnit,
    val avisoUnido: Dp,
    val forma: Shape,
    val relleno: Dp,
    val lineas: Int,
    val distancia: Boolean = false,
)

internal val MEDIDAS_GRANDE = Medidas(48.dp, 24.sp, 28.dp, ParalelogramoShape(SESGO), SESGO + 8.dp, 2, true)
internal val FORMA_ENORME = RoundedCornerShape(24.dp)
internal val MEDIDAS_ENORME = Medidas(200.dp, 44.sp, 64.dp, FORMA_ENORME, 24.dp, 2, true)
internal val MEDIDAS_ENORME_APAISADA = Medidas(116.dp, 36.sp, 40.dp, FORMA_ENORME, 16.dp, 2, true)

@Composable
internal fun FilaNota(
    visible: NotaVisible,
    indice: Int,
    simplificadas: Boolean,
    medidas: Medidas,
    modifier: Modifier,
) {
    val recursos = LocalContext.current.resources
    val elemento = visible.elemento
    val cuidado = esCuidado(elemento)
    val color = colorNota(cuidado, visible.activa)
    val borde = bordeNota(visible.activa)
    val fondo = fondoNota(visible.activa)
    val descripcion = descripcionNota(recursos, visible, simplificadas)
    val ahora = stringResource(R.string.notas_ahora)
    Row(
        modifier =
            modifier
                .testTag(ETIQUETA_NOTA_PREFIJO + indice)
                .background(fondo.copy(OPACIDAD_FONDO), medidas.forma)
                .border(2.dp, borde, medidas.forma)
                .padding(horizontal = medidas.relleno, vertical = 4.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = descripcion
                    if (visible.activa) stateDescription = ahora
                },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconosDeLaNota(elemento, indice, simplificadas, color, medidas)
        TextoNotaFijo(
            texto = textoNota(elemento, simplificadas).text,
            color = color,
            maximo = medidas.texto.value.dp,
            modifier = Modifier.weight(1f),
            lineas = medidas.lineas,
            elipsis = esTextoLibre(elemento),
        )
        if (medidas.distancia) {
            DistanciaNota(
                distanciaM = visible.distanciaM,
                color = color,
                medidas = medidas,
                modifier = Modifier.testTag(ETIQUETA_NOTA_DISTANCIA_PREFIJO + indice),
            )
        }
        if (cuidado && elemento is ElementoHoja.DeNota) {
            Icono(
                recurso = R.drawable.ic_nota_cuidado,
                color = LocalColoresRally.current.aviso,
                lado = medidas.avisoUnido,
                modifier = Modifier.testTag(ETIQUETA_NOTA_CUIDADO_PREFIJO + indice),
            )
        }
    }
}

/** Avisos unidos, icono de la curva y puente de la curva: lo que no va en el texto se ve solo como icono. */
@Composable
internal fun RowScope.IconosDeLaNota(
    elemento: ElementoHoja,
    indice: Int,
    simplificadas: Boolean,
    color: Color,
    medidas: Medidas,
) {
    if (elemento is ElementoHoja.DeNota) {
        elemento.avisosUnidos
            .filterNot { it.tipo == TipoAviso.CUIDADO }
            .forEach {
                Icono(
                    recurso = iconoAviso(it.tipo),
                    color = colorAviso(it.tipo, color),
                    lado = medidas.avisoUnido,
                    modifier = Modifier.testTag("$ETIQUETA_NOTA_AVISO_PREFIJO$indice-${it.tipo.name}"),
                )
            }
    }
    Icono(iconoElemento(elemento, simplificadas), color, medidas.icono)
    if (elemento is ElementoHoja.DeNota && elemento.sobrePuente != null) {
        Icono(
            recurso = iconoAviso(TipoAviso.PUENTE),
            color = color,
            lado = medidas.avisoUnido,
            modifier = Modifier.testTag("$ETIQUETA_NOTA_AVISO_PREFIJO$indice-${TipoAviso.PUENTE.name}"),
        )
    }
}

/**
 * Los iconos de aviso de la nota en una fila corta, para el lado de la tarjeta del carrete: avisos unidos (menos el
 * «cuidado», que es la insignia), puente de la curva e insignia «!» si pide precaución. Como mucho [MAX_AVISOS_FILA]
 * (los últimos), cada uno de [lado] dp.
 */
@Composable
internal fun AvisosDeLaNota(
    elemento: ElementoHoja,
    indice: Int,
    color: Color,
    lado: Dp,
    modifier: Modifier = Modifier,
) {
    val nota = elemento as? ElementoHoja.DeNota
    val tipos =
        nota
            ?.let { n ->
                n.avisosUnidos.map { it.tipo }.filterNot { it == TipoAviso.CUIDADO } +
                    listOfNotNull(TipoAviso.PUENTE.takeIf { n.sobrePuente != null })
            }.orEmpty()
    val cuidado = nota != null && esCuidado(elemento)
    if (tipos.isEmpty() && !cuidado) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        tipos.takeLast(if (cuidado) MAX_AVISOS_FILA - 1 else MAX_AVISOS_FILA).forEach {
            Icono(
                recurso = iconoAviso(it),
                color = colorAviso(it, color),
                lado = lado,
                modifier = Modifier.testTag("$ETIQUETA_NOTA_AVISO_PREFIJO$indice-${it.name}"),
            )
        }
        if (cuidado) InsigniaCuidado(lado, Modifier.testTag(ETIQUETA_NOTA_CUIDADO_PREFIJO + indice))
    }
}

internal const val MAX_AVISOS_FILA = 4

/** «120 m»: a cuánto está la nota, en una línea y más pequeña que su texto. TalkBack ya la lee en la descripción. */
@Composable
private fun DistanciaNota(
    distanciaM: Double,
    color: Color,
    medidas: Medidas,
    modifier: Modifier = Modifier,
) {
    Text(
        text = stringResource(R.string.notas_distancia_nota, distanciaRedondeadaM(distanciaM)),
        color = color,
        style =
            MaterialTheme.typography.titleMedium.copy(
                fontSize = medidas.texto * FRACCION_TEXTO_DISTANCIA,
                fontWeight = FontWeight.Bold,
            ),
        maxLines = 1,
        softWrap = false,
        modifier = modifier,
    )
}

@Composable
internal fun Icono(
    recurso: Int,
    color: Color,
    lado: Dp,
    modifier: Modifier = Modifier,
) {
    Icon(painterResource(recurso), contentDescription = null, tint = color, modifier = modifier.size(lado))
}

/** Pide precaución: la nota lleva la marca o alguno de sus avisos es de «cuidado» (resalto, badén, cuidado). */
internal fun esCuidado(elemento: ElementoHoja): Boolean =
    when (elemento) {
        is ElementoHoja.DeNota -> elemento.nota.cuidado || elemento.avisosUnidos.any { it.tipo.esCuidado }
        is ElementoHoja.DeAviso -> elemento.aviso.tipo.esCuidado
    }

@Composable
@ReadOnlyComposable
internal fun colorAviso(
    tipo: TipoAviso,
    normal: Color,
): Color = if (tipo.esCuidado) LocalColoresRally.current.aviso else normal

/** Ámbar si pide precaución, latón si toca cantarla ya, y blanco roto en los demás casos. */
@Composable
@ReadOnlyComposable
internal fun colorNota(
    cuidado: Boolean,
    activa: Boolean,
): Color =
    when {
        cuidado -> LocalColoresRally.current.aviso
        activa -> ColoresGuiado.Laton
        else -> ColoresGuiado.Texto
    }

/** Borde de la nota: latón si toca cantarla ya, gris del tema en los demás casos. */
@Composable
@ReadOnlyComposable
internal fun bordeNota(activa: Boolean): Color = if (activa) ColoresGuiado.Laton else MaterialTheme.colorScheme.outline

/** Fondo de la nota activa: ámbar muy oscuro (oscuro) o contenedor del latón (claro); el panel en las demás. */
@Composable
@ReadOnlyComposable
internal fun fondoNota(activa: Boolean): Color =
    when {
        !activa -> ColoresGuiado.Carbon
        LocalTemaOscuro.current -> FONDO_ACTIVA_OSCURO
        else -> MaterialTheme.colorScheme.primaryContainer
    }
