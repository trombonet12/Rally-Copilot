package app.trombito.rallycopilot.ui.perfil

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.analisis.NivelProgreso
import app.trombito.rallycopilot.ui.comun.AnilloWrc
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.CifraPequena
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.Rotulo

const val ETIQUETA_PERFIL_CABECERA = "perfil-cabecera"
const val ETIQUETA_PERFIL_NIVEL = "perfil-nivel"
const val ETIQUETA_PERFIL_ANILLO = "perfil-anillo"
const val ETIQUETA_PERFIL_FALTAN = "perfil-faltan"
const val ETIQUETA_PERFIL_RACHA = "perfil-racha"
const val ETIQUETA_PERFIL_TROFEOS = "perfil-trofeos"

private val LADO_ANILLO_NIVEL = 92.dp
private val LADO_ICONO_CHIP = 14.dp
private const val PORCIENTO = 100

/**
 * Cabecera del piloto: el anillo del nivel con su porcentaje hacia el siguiente, el nombre del nivel, los puntos que
 * faltan y, en chips, la racha de semanas ([racha], oculto si es 0) y los trofeos ([trofeos], oculto si no se sabe).
 */
@Composable
internal fun CabeceraPiloto(
    nivel: NivelProgreso,
    racha: Int,
    trofeos: Int?,
    modifier: Modifier = Modifier,
) {
    val porcentaje = (nivel.progreso * PORCIENTO).toInt()
    val nombre = nivel.nivel.nombre
    TarjetaWrc(modifier.fillMaxWidth().testTag(ETIQUETA_PERFIL_CABECERA), acentoRojo = true, relleno = Espacio.m) {
        Row(horizontalArrangement = Arrangement.spacedBy(Espacio.m), verticalAlignment = Alignment.CenterVertically) {
            AnilloWrc(
                progreso = nivel.progreso.toFloat(),
                tamano = LADO_ANILLO_NIVEL,
                descripcion = stringResource(R.string.perfil_nivel_descripcion, nombre, porcentaje),
                modifier = Modifier.testTag(ETIQUETA_PERFIL_ANILLO),
            ) {
                Text(
                    text = stringResource(R.string.perfil_porcentaje, porcentaje),
                    style = CifraPequena.copy(fontSize = 24.sp, lineHeight = 26.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Espacio.xs)) {
                NombreYPuntos(nivel)
                ChipsCabecera(racha, trofeos)
            }
        }
    }
}

/** El nombre del nivel en grande y debajo cuántos puntos faltan para el siguiente. */
@Composable
private fun NombreYPuntos(nivel: NivelProgreso) {
    val faltan = puntosQueFaltan(nivel.puntos, nivel.umbralSiguiente)
    val siguiente = nivel.siguiente
    Text(
        text = nivel.nivel.nombre.uppercase(),
        style = Rotulo.copy(fontSize = 21.sp, lineHeight = 24.sp),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag(ETIQUETA_PERFIL_NIVEL),
    )
    Text(
        text =
            if (faltan != null && siguiente != null) {
                stringResource(R.string.perfil_nivel_faltan, entero(faltan), siguiente.nombre)
            } else {
                stringResource(R.string.perfil_nivel_maximo)
            },
        style = Ayuda.copy(fontSize = 13.sp, lineHeight = 18.sp, fontFeatureSettings = "tnum"),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag(ETIQUETA_PERFIL_FALTAN),
    )
}

/** Los chips de la racha de semanas y de los trofeos conseguidos; cada uno sale solo si hay dato. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipsCabecera(
    racha: Int,
    trofeos: Int?,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Espacio.s),
        verticalArrangement = Arrangement.spacedBy(Espacio.xs),
        modifier = Modifier.padding(top = Espacio.xs),
    ) {
        if (racha > 0) {
            ChipDato(
                Iconos.Rayo,
                stringResource(R.string.perfil_racha_chip, racha),
                pluralStringResource(R.plurals.perfil_racha_semanas, racha, racha),
                Modifier.testTag(ETIQUETA_PERFIL_RACHA),
            )
        }
        if (trofeos != null) {
            ChipDato(
                Iconos.Estrella,
                trofeos.toString(),
                pluralStringResource(R.plurals.perfil_trofeos_descripcion, trofeos, trofeos),
                Modifier.testTag(ETIQUETA_PERFIL_TROFEOS),
            )
        }
    }
}

/** Chip ámbar con icono y una cifra corta; un solo nodo accesible que lee la [descripcion]. */
@Composable
private fun ChipDato(
    icono: ImageVector,
    texto: String,
    descripcion: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = descripcion },
    ) {
        Row(
            Modifier.padding(horizontal = Espacio.m, vertical = Espacio.xs),
            horizontalArrangement = Arrangement.spacedBy(Espacio.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icono,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(LADO_ICONO_CHIP),
            )
            Text(
                text = texto,
                style = EtiquetaIcono.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
        }
    }
}
