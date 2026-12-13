package app.trombito.rallycopilot.ui.navegacion.notas

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.Modificador
import app.trombito.rallycopilot.motor.notas.TipoAviso

/** Icono de un modificador de la curva («larga», «cierra»…); la escuadra no lleva: su forma es el icono de la curva. */
@DrawableRes
internal fun iconoModificador(modificador: Modificador): Int? =
    when (modificador) {
        Modificador.LARGA -> R.drawable.ic_nota_mod_larga
        Modificador.MUY_LARGA -> R.drawable.ic_nota_mod_muy_larga
        Modificador.CIERRA -> R.drawable.ic_nota_mod_cierra
        Modificador.ABRE -> R.drawable.ic_nota_mod_abre
        Modificador.ESCUADRA -> null
    }

/**
 * El grado en cifra («4») de la nota de curva, para la tarjeta compacta. Sin cifra en la horquilla y la escuadra (su
 * símbolo es el icono de la curva), en los avisos sueltos y con las notas simplificadas, que no dan un grado.
 */
internal fun gradoEnCifra(
    elemento: ElementoHoja,
    simplificada: Boolean,
): String? {
    if (simplificada || elemento !is ElementoHoja.DeNota) return null
    val nota = elemento.nota
    return nota.grado?.takeIf { Modificador.ESCUADRA !in nota.modificadores && nota.textoPropio == null }?.toString()
}

/** Cada icono pequeño de la tarjeta compacta: tipo de aviso, modificador o la insignia de cuidado. */
private sealed interface IconoPequeno {
    data class Aviso(
        val tipo: TipoAviso,
    ) : IconoPequeno

    data class Modifica(
        val modificador: Modificador,
    ) : IconoPequeno

    data object Cuidado : IconoPequeno
}

private const val COLUMNAS = 2
internal const val MAX_ICONOS_COMPACTOS = 4
internal const val ETIQUETA_NOTA_MODIFICADOR_PREFIJO = "notas-modificador-"

/**
 * Los modificadores («larga», «muy larga», «cierra», «abre»), los avisos unidos, el puente y la insignia de cuidado de
 * la
 * nota como iconos de [lado] dp en una cuadrícula de dos columnas (como mucho [MAX_ICONOS_COMPACTOS]: los últimos).
 * Sin ninguno no pinta nada. Etiquetas: `notas-modificador-<fila>-<MODIFICADOR>` y las de aviso y cuidado de siempre.
 */
@Composable
internal fun IconosCompactosDeLaNota(
    elemento: ElementoHoja,
    indice: Int,
    color: Color,
    lado: Dp,
    modifier: Modifier = Modifier,
) {
    val nota = elemento as? ElementoHoja.DeNota
    val iconos = mutableListOf<IconoPequeno>()
    if (nota != null) {
        nota.nota.modificadores.sorted().filter { iconoModificador(it) != null }.forEach {
            iconos += IconoPequeno.Modifica(it)
        }
        nota.avisosUnidos.map { it.tipo }.filterNot { it == TipoAviso.CUIDADO }.forEach {
            iconos +=
                IconoPequeno.Aviso(it)
        }
        if (nota.sobrePuente != null) iconos += IconoPequeno.Aviso(TipoAviso.PUENTE)
        if (esCuidado(elemento)) iconos += IconoPequeno.Cuidado
    }
    if (iconos.isEmpty()) return
    Column(
        modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        iconos.takeLast(MAX_ICONOS_COMPACTOS).chunked(COLUMNAS).forEach { fila ->
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                fila.forEach { Pequeno(it, indice, color, lado) }
            }
        }
    }
}

@Composable
private fun Pequeno(
    icono: IconoPequeno,
    indice: Int,
    color: Color,
    lado: Dp,
) {
    when (icono) {
        is IconoPequeno.Aviso -> {
            Icono(
                recurso = iconoAviso(icono.tipo),
                color = colorAviso(icono.tipo, color),
                lado = lado,
                modifier = Modifier.testTag("$ETIQUETA_NOTA_AVISO_PREFIJO$indice-${icono.tipo.name}"),
            )
        }

        is IconoPequeno.Modifica -> {
            Icono(
                recurso = checkNotNull(iconoModificador(icono.modificador)),
                color = color,
                lado = lado,
                modifier = Modifier.testTag("$ETIQUETA_NOTA_MODIFICADOR_PREFIJO$indice-${icono.modificador.name}"),
            )
        }

        IconoPequeno.Cuidado -> {
            InsigniaCuidado(lado, Modifier.testTag(ETIQUETA_NOTA_CUIDADO_PREFIJO + indice))
        }
    }
}
