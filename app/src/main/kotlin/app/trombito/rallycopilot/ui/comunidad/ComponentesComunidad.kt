package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.PuestoCelda
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.LocalColoresRally
import app.trombito.rallycopilot.ui.tramos.colorDelta
import app.trombito.rallycopilot.ui.tramos.formatearDelta

private val LADO_FLECHA = 24.dp
private const val PUESTOS_POR_DEFECTO = 3
private val ALTO_FILA_PUESTO = 48.dp

/** Etiqueta de prueba de la fila de un miembro; el seudónimo va detrás. */
const val ETIQUETA_MIEMBRO_PREFIJO = "comunidad-miembro-"

/** Etiqueta de prueba de la fila de un puesto; el número del puesto va detrás. */
const val ETIQUETA_PUESTO_PREFIJO = "comunidad-puesto-"

/**
 * Los puestos que se enseñan de una clasificación: los [maximo] primeros y, si el piloto [yoAutor] está más abajo, su
 * propia fila al final (nunca se queda fuera de su propia clasificación).
 */
fun puestosVisibles(
    puestos: List<PuestoCelda>,
    yoAutor: String?,
    maximo: Int = PUESTOS_POR_DEFECTO,
): List<PuestoCelda> {
    val primeros = puestos.take(maximo)
    val mio = puestos.firstOrNull { it.miembro.autor == yoAutor }
    return if (mio == null || mio in primeros) primeros else primeros + mio
}

/** La flecha de coche de un miembro, en su color. Es decorativa: el nombre va al lado. */
@Composable
fun FlechaMiembro(
    color: Int,
    modifier: Modifier = Modifier,
) {
    Icon(
        imageVector = Iconos.Rumbo,
        contentDescription = null,
        tint = Color(color),
        modifier = modifier.size(LADO_FLECHA).clearAndSetSemantics {},
    )
}

/** Fila de un miembro del grupo: flecha de su color y seudónimo; «(tú)» si es el piloto de este móvil. */
@Composable
fun FilaMiembro(
    miembro: Miembro,
    esYo: Boolean,
    modifier: Modifier = Modifier,
) {
    val nombre = if (esYo) stringResource(R.string.comunidad_miembro_yo, miembro.seudonimo) else miembro.seudonimo
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = ALTO_FILA_PUESTO)
                .testTag(ETIQUETA_MIEMBRO_PREFIJO + miembro.seudonimo)
                .semantics(mergeDescendants = true) { contentDescription = nombre },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.m),
    ) {
        FlechaMiembro(miembro.color)
        Text(
            text = nombre,
            style = Cuerpo.copy(fontWeight = if (esYo) FontWeight.Bold else FontWeight.Normal),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** «1.º», «2.º»… */
@Composable
fun textoPuesto(puesto: Int): String = stringResource(R.string.comunidad_puesto, puesto)

/** Lo que lee TalkBack de un puesto: «Puesto 2, Ana, 01:23,4, a +1,2 s del líder». */
@Composable
private fun descripcionPuesto(puesto: PuestoCelda): String {
    val resto =
        if (puesto.puesto == 1) {
            stringResource(R.string.comunidad_ficha_lider)
        } else {
            val segundos = formatearDelta(puesto.distanciaAlLiderMs).removePrefix("+")
            stringResource(R.string.comunidad_ficha_a_segundos, segundos)
        }
    return stringResource(
        R.string.comunidad_ficha_fila_puesto,
        puesto.puesto,
        puesto.miembro.seudonimo,
        FormatoEs.tiempo(puesto.totalMs),
        resto,
    )
}

/**
 * Una fila de clasificación: puesto, flecha de color, seudónimo, tiempo y, desde el segundo, lo que pierde frente al
 * líder (en rojo: cada segundo de más es tiempo perdido).
 */
@Composable
fun FilaPuesto(
    puesto: PuestoCelda,
    esYo: Boolean,
    modifier: Modifier = Modifier,
) {
    val descripcion = descripcionPuesto(puesto)
    val pesoLetra = if (esYo) FontWeight.Bold else FontWeight.Normal
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = ALTO_FILA_PUESTO)
                .testTag(ETIQUETA_PUESTO_PREFIJO + puesto.puesto)
                .semantics(mergeDescendants = true) { contentDescription = descripcion },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.m),
    ) {
        Text(
            text = textoPuesto(puesto.puesto),
            style = Cuerpo.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.widthIn(min = 36.dp),
        )
        FlechaMiembro(puesto.miembro.color)
        Text(
            text = puesto.miembro.seudonimo,
            style = Cuerpo.copy(fontWeight = pesoLetra),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = FormatoEs.tiempo(puesto.totalMs),
            style = Cuerpo.copy(fontWeight = pesoLetra, fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (puesto.puesto > 1) {
            Text(
                text = formatearDelta(puesto.distanciaAlLiderMs),
                style = Cuerpo.copy(fontFeatureSettings = "tnum"),
                color =
                    colorDelta(
                        puesto.distanciaAlLiderMs,
                        LocalColoresRally.current,
                        MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
            )
        }
    }
}
