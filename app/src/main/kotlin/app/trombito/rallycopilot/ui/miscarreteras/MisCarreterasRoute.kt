package app.trombito.rallycopilot.ui.miscarreteras

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.trombito.rallycopilot.ui.mistramos.AccionesMisTramos
import app.trombito.rallycopilot.ui.mistramos.EstadoImportacion
import app.trombito.rallycopilot.ui.mistramos.ImportarViewModel
import app.trombito.rallycopilot.ui.mistramos.MisTramosViewModel
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Conecta «Mis carreteras» (pestañas Mapa, Tramos y Viajes) con sus dos ViewModels. [onFicha] abre la ficha de la
 * carretera tocada (el id de `FichaCarretera`, el `ref` de `RutaFichaCarretera`) y [onAbrirTramo] el detalle de un
 * tramo. [pestanaInicial] es la pestaña con la que se abre. Al salir confirma el borrado de tramo que estuviera a la
 * espera. Importar y dibujar solo se ofrecen si llegan [importacion] y [onDibujar].
 */
@Composable
@Suppress("LongParameterList") // dos ViewModels y los destinos de navegación de las tres pestañas
fun MisCarreterasRoute(
    onVolver: () -> Unit,
    onFicha: (String) -> Unit,
    onAbrirTramo: (String) -> Unit,
    modifier: Modifier = Modifier,
    pestanaInicial: PestanaCarreteras = PestanaCarreteras.MAPA,
    importacion: ImportarViewModel? = null,
    onDibujar: (() -> Unit)? = null,
    viewModel: MisCarreterasViewModel = hiltViewModel(),
    tramosViewModel: MisTramosViewModel = hiltViewModel(),
) {
    val estado by viewModel.uiState.collectAsStateWithLifecycle()
    val estadoTramos by tramosViewModel.uiState.collectAsStateWithLifecycle()
    val estadoImportacion by (importacion?.estado ?: SIN_IMPORTACION).collectAsStateWithLifecycle()
    var pestana by rememberSaveable { mutableStateOf(pestanaInicial) }
    // Al abrir (o al restaurarse tras perder el proceso) la lista de tramos debe llevar el filtro de la pestaña.
    LaunchedEffect(Unit) { filtroAlElegirPestana(pestana, estadoTramos.filtro)?.let(tramosViewModel::onFiltro) }
    // Selector de archivos del sistema (Storage Access Framework): sin permisos de almacenamiento.
    val selector =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) importacion?.importar(uri)
        }
    val alImportar: (() -> Unit)? = importacion?.let { { selector.launch(arrayOf("*/*")) } }
    DisposableEffect(tramosViewModel) { onDispose { tramosViewModel.onSalir() } }
    MisCarreterasPestanasScreen(
        pestana = pestana,
        onPestana = {
            pestana = it
            filtroAlElegirPestana(it, estadoTramos.filtro)?.let(tramosViewModel::onFiltro)
        },
        carreteras = estado,
        accionesCarreteras =
            AccionesMisCarreteras(
                onVolver = onVolver,
                onFicha = onFicha,
                onOrden = viewModel::onOrden,
                onModo = viewModel::onModo,
            ),
        tramos = estadoTramos,
        accionesTramos =
            AccionesMisTramos(
                onVolver = onVolver,
                onAbrir = { onAbrirTramo(it.id) },
                onFiltro = tramosViewModel::onFiltro,
                onFavorito = tramosViewModel::onFavorito,
                onBorrar = tramosViewModel::onBorrar,
                onDeshacer = tramosViewModel::onDeshacer,
                onBorradoConfirmado = tramosViewModel::onBorradoConfirmado,
                onPedirRenombrar = tramosViewModel::onPedirRenombrar,
                onRenombrar = tramosViewModel::onRenombrar,
                onCancelarRenombrar = tramosViewModel::onCancelarRenombrar,
                onFalloVisto = tramosViewModel::onFalloVisto,
                onImportar = alImportar,
                onDibujar = onDibujar,
                onImportacionVista = { importacion?.onVisto() },
                onConfirmarImportacion = { importacion?.confirmar() },
                onCancelarImportacion = { importacion?.cancelar() },
            ),
        modifier = modifier,
        importacion = estadoImportacion,
    )
}

private val SIN_IMPORTACION = MutableStateFlow<EstadoImportacion>(EstadoImportacion.Inactivo)
