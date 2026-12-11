package app.trombito.rallycopilot.ui.perfil

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.Medidas

private val LADO_ICONO_BLOQUE = 20.dp
private val LADO_ICONO_ETIQUETA = 16.dp

/**
 * Cabecera de un bloque del perfil: icono ámbar, [titulo] (un encabezado para TalkBack), [contador] opcional a la
 * derecha y, con [onAccion], el enlace «Ver ›» de 48 dp de alto que se anuncia con [descripcionAccion].
 */
@Suppress("LongParameterList") // API de componente: cada pieza de la cabecera es un parámetro opcional
@Composable
internal fun EncabezadoBloque(
    icono: ImageVector,
    titulo: String,
    modifier: Modifier = Modifier,
    contador: String? = null,
    onAccion: (() -> Unit)? = null,
    descripcionAccion: String? = null,
    etiquetaAccion: String? = null,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = LADO_ICONO_BLOQUE),
        horizontalArrangement = Arrangement.spacedBy(Espacio.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icono,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(LADO_ICONO_BLOQUE),
        )
        Text(
            text = titulo,
            style = Cuerpo.copy(fontWeight = FontWeight.Bold, fontSize = TAMANO_TITULO),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (contador != null) {
            Text(
                text = contador,
                style = EtiquetaIcono.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onAccion != null) {
            AccionVer(onAccion, descripcionAccion ?: stringResource(R.string.perfil_ver), etiquetaAccion)
        }
    }
}

private val TAMANO_TITULO = 14.sp

@Composable
private fun AccionVer(
    onClick: () -> Unit,
    descripcion: String,
    etiqueta: String?,
) {
    val base = Modifier.heightIn(min = Medidas.zonaTactil).padding(start = Espacio.xs)
    Row(
        (if (etiqueta != null) base.testTag(etiqueta) else base)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = descripcion },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.perfil_ver),
            style = EtiquetaIcono.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
        )
        Icon(
            Iconos.FlechaDerecha,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(LADO_ICONO_ETIQUETA),
        )
    }
}
