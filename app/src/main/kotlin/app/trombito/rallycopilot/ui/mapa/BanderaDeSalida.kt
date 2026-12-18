package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.theme.LocalColoresRally

/** La bandera verde del mapa en reposo: empieza la conducción con el copiloto y el cronómetro. */
const val ETIQUETA_BANDERA_VERDE = "mapa-bandera-verde"

private val LADO_BANDERA = 72.dp
private val LADO_ICONO_BANDERA = 36.dp
private val ELEVACION_BANDERA = 6.dp
private const val LUZ_VERDE_CLARO = 0.35f

/**
 * La bandera verde de salida: un círculo de 72 dp con la bandera a cuadros, en el verde de los deltas a favor del tema
 * (claro en oscuro, profundo en claro) y el icono en el color que contrasta con él. Antes de pulsarla el mapa solo
 * enseña la barra «¿A dónde?» y esta bandera; al pulsarla arranca la conducción libre.
 */
@Composable
internal fun BanderaDeSalida(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val verde = LocalColoresRally.current.deltaMejor
    val sobreVerde = if (verde.luminance() > LUZ_VERDE_CLARO) Color(COLOR_SOBRE_VERDE_CLARO) else Color.White
    val descripcion = stringResource(R.string.conduccion_bandera_descripcion)
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = verde,
        contentColor = sobreVerde,
        shadowElevation = ELEVACION_BANDERA,
        modifier =
            modifier
                .size(LADO_BANDERA)
                .testTag(ETIQUETA_BANDERA_VERDE)
                .semantics {
                    contentDescription = descripcion
                    role = Role.Button
                },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Iconos.Bandera, contentDescription = null, modifier = Modifier.size(LADO_ICONO_BANDERA))
        }
    }
}

private const val COLOR_SOBRE_VERDE_CLARO = 0xFF0B0D10
