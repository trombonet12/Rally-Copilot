package app.trombito.rallycopilot.ui.perfil.vitrina

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.serialization.Serializable

/** Ruta de la pantalla de vitrinas. */
@Serializable
object RutaVitrinas

/** Ruta de las vitrinas con el detalle del trofeo [trofeoId] ya abierto (el id del catálogo, p. ej. `cazacurvas`). */
@Serializable
data class RutaTrofeo(
    val trofeoId: String,
)

/** Conecta [VitrinasScreen] con su [VitrinasViewModel]. */
@Composable
fun VitrinasRoute(
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    trofeoInicial: String? = null,
    viewModel: VitrinasViewModel = hiltViewModel(),
) {
    val estado by viewModel.uiState.collectAsStateWithLifecycle()
    VitrinasScreen(estado = estado, onVolver = onVolver, modifier = modifier, trofeoInicial = trofeoInicial)
}
