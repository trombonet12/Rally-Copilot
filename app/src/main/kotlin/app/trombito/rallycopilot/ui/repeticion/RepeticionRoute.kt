package app.trombito.rallycopilot.ui.repeticion

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.trombito.rallycopilot.R

/**
 * Conecta la pantalla «Repetición» con su ViewModel. Reproducir y compartir (que necesitan el contexto) se resuelven
 * aquí; [onEditarZonas] lleva a Ajustes > Zonas privadas.
 */
@Composable
fun RepeticionRoute(
    onVolver: () -> Unit,
    onEditarZonas: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RepeticionViewModel = hiltViewModel(),
) {
    val estado by viewModel.uiState.collectAsStateWithLifecycle()
    val contexto = LocalContext.current
    val sinReproductor = stringResource(R.string.repeticion_sin_reproductor)
    val tituloCompartir = stringResource(R.string.repeticion_compartir_titulo)
    val sinArchivo = stringResource(R.string.repeticion_compartir_error)
    val acciones =
        remember(viewModel, contexto, sinReproductor, tituloCompartir, sinArchivo, onVolver, onEditarZonas) {
            AccionesRepeticion(
                onVolver = onVolver,
                onFormato = viewModel::onFormato,
                onDuracion = viewModel::onDuracion,
                onRecorteInicio = viewModel::onRecorteInicio,
                onRecorteFin = viewModel::onRecorteFin,
                onMostrarVelocidad = viewModel::onMostrarVelocidad,
                onLogo = viewModel::onLogo,
                onExageracion = viewModel::onExageracion,
                onIntensidadDestacados = viewModel::onIntensidadDestacados,
                onIntensidadOrbitas = viewModel::onIntensidadOrbitas,
                onMusica = viewModel::onMusica,
                onVozCopiloto = viewModel::onVozCopiloto,
                onPrevia = viewModel::onPrevia,
                onZonaActiva = viewModel::onZonaActiva,
                onEditarZonas = onEditarZonas,
                onGenerar = viewModel::onGenerar,
                onCancelar = viewModel::onCancelar,
                onConfirmarDatos = viewModel::onConfirmarDatos,
                onCancelarConfirmacion = viewModel::onCancelarConfirmacion,
                onVolverAOpciones = viewModel::onVolverAOpciones,
                onReproducir = { video ->
                    if (!reproducirVideo(contexto, video)) {
                        Toast.makeText(contexto, sinReproductor, Toast.LENGTH_LONG).show()
                    }
                },
                onGuardarEnGaleria = viewModel::onGuardarEnGaleria,
                onCompartir = { video ->
                    if (!compartirVideo(contexto, video, tituloCompartir)) {
                        Toast.makeText(contexto, sinArchivo, Toast.LENGTH_LONG).show()
                    }
                },
                onBorrar = viewModel::onBorrar,
                onMensajeVisto = viewModel::onMensajeVisto,
            )
        }
    RepeticionScreen(estado = estado, acciones = acciones, modifier = modifier)
}
