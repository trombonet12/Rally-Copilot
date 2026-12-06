package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.comunidad.Grupo
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.theme.AmbarSobreCarbon
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio

private val ICONO_TARJETA = 28.dp
private val ICONO_PEQUENO = 20.dp
private const val MAX_FLECHAS_TARJETA = 6

/**
 * La tarjeta de un grupo en la lista: nombre y cuántos sois, las flechas de color de los miembros y quién lidera
 * ([lider], null si aún no hay tiempos). Tocarla abre el grupo. Con acento rojo si ya hay un líder: se nota dónde hay
 * carrera.
 */
@Composable
internal fun TarjetaGrupo(
    grupo: Grupo,
    lider: LiderGrupo?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val miembros = pluralStringResource(R.plurals.comunidad_miembros, grupo.miembros.size, grupo.miembros.size)
    val descripcion =
        if (lider == null) {
            stringResource(R.string.comunidad_grupo_fila, grupo.nombre, miembros)
        } else {
            stringResource(R.string.comunidad_grupo_fila_lider, grupo.nombre, miembros, lider.miembro.seudonimo)
        }
    TarjetaWrc(
        modifier =
            modifier
                .fillMaxWidth()
                .testTag(ETIQUETA_GRUPO_PREFIJO + grupo.id)
                .semantics { contentDescription = descripcion },
        acentoRojo = lider != null,
        onClick = onClick,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espacio.m),
        ) {
            Icon(
                imageVector = IconosComunidad.Grupo,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(ICONO_TARJETA),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = grupo.nombre,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(text = miembros, style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlechasApiladas(grupo.miembros, MAX_FLECHAS_TARJETA)
            Icon(
                imageVector = Iconos.FlechaDerecha,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LineaLider(lider)
    }
}

@Composable
private fun LineaLider(lider: LiderGrupo?) {
    Row(
        modifier = Modifier.padding(top = Espacio.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        if (lider == null) {
            Text(
                text = stringResource(R.string.comunidad_grupo_sin_lider),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Icon(
                imageVector = Iconos.Estrella,
                contentDescription = null,
                tint = AmbarSobreCarbon,
                modifier = Modifier.size(ICONO_PEQUENO),
            )
            FlechaMiembro(lider.miembro.color)
            val nombre = lider.miembro.seudonimo
            val texto = stringResource(R.string.comunidad_grupo_lider, nombre, lider.lidera, lider.tramos)
            Text(
                text = texto,
                style = Cuerpo.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
