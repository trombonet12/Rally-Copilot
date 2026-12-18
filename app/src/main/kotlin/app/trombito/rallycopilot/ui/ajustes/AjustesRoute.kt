package app.trombito.rallycopilot.ui.ajustes

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.trombito.rallycopilot.ui.theme.Espacio

private const val TIPO_ZIP = "application/zip"

/** Algunos proveedores (descargas, Windows) dan al zip otro tipo; la validación del contenido hace de filtro. */
private val TIPOS_COPIA = arrayOf(TIPO_ZIP, "application/x-zip-compressed", "application/octet-stream")

/** Une el ViewModel de ajustes con la portada, sin lógica: cada tarjeta lleva a su subpantalla. */
@Composable
fun AjustesRoute(
    onSeccion: (SeccionAjustes) -> Unit,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AjustesViewModel = hiltViewModel(),
) {
    val ajustes by viewModel.uiState.collectAsStateWithLifecycle()
    AjustesScreen(
        ajustes = ajustes,
        acciones = AccionesAjustes(onVolver = onVolver, onSeccion = onSeccion),
        modifier = modifier,
    )
}

/** Une los ViewModel con una subpantalla; la copia usa el selector de archivos del sistema. */
@Composable
@Suppress("LongParameterList", "LongMethod") // sección, navegación, modificador, dos ViewModel y los diálogos
fun AjustesSeccionRoute(
    seccion: SeccionAjustes,
    onMapasOffline: () -> Unit,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    onGrupos: () -> Unit = {},
    onZonasPrivadas: () -> Unit = {},
    onIconoPosicion: () -> Unit = {},
    previa: String? = null,
    ayuda: AccionesAyuda = AccionesAyuda(),
    viewModel: AjustesViewModel = hiltViewModel(),
    copia: CopiaViewModel = hiltViewModel(),
) {
    val ajustes by viewModel.uiState.collectAsStateWithLifecycle()
    val vozSharvard by viewModel.vozSharvard.collectAsStateWithLifecycle()
    val mapas by viewModel.mapas.collectAsStateWithLifecycle()
    val efectoWalkie by viewModel.efectoWalkie.collectAsStateWithLifecycle()
    val obrasProgramadas by viewModel.obrasProgramadas.collectAsStateWithLifecycle()
    val opcionesMarcador by viewModel.opcionesMarcador.collectAsStateWithLifecycle()
    val estadoCopia by copia.estado.collectAsStateWithLifecycle()
    val contexto = LocalContext.current
    val avisos = remember { SnackbarHostState() }
    var confirmando by remember { mutableStateOf(false) }
    var avisandoExportar by remember { mutableStateOf(false) }
    val guardarCopia =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(TIPO_ZIP)) { uri ->
            if (uri != null) copia.exportar { contexto.contentResolver.openOutputStream(uri) }
        }
    val elegirCopia =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) copia.importar { contexto.contentResolver.openInputStream(uri) }
        }
    Box(modifier) {
        CompositionLocalProvider(LocalOpcionesMarcador provides opcionesMarcador) {
            AjustesSeccionScreen(
                seccion = seccion,
                previaInicial = previa,
                ajustes = ajustes,
                vozSharvard = vozSharvard,
                mapas = mapas,
                acciones =
                    accionesDe(viewModel, onVolver).copy(
                        onMapasOffline = onMapasOffline,
                        onGrupos = onGrupos,
                        onZonasPrivadas = onZonasPrivadas,
                        onIconoPosicion = onIconoPosicion,
                        onVerTutorial = ayuda.onVerTutorial,
                        onAyudaNotas = ayuda.onNotas,
                        onAyudaVoz = ayuda.onVoz,
                        onAcercaDe = ayuda.onAcercaDe,
                        onExportarCopia = { avisandoExportar = true },
                        onImportarCopia = { confirmando = true },
                        onCopiaAutomatica = copia::activarCopiaAutomatica,
                        onCopiarAhora = copia::copiarAhora,
                    ),
                copiaEnCurso = estadoCopia is EstadoCopia.Trabajando || estadoCopia is EstadoCopia.Importada,
                copiaAutomatica = copia.copiaAutomatica.collectAsStateWithLifecycle().value,
                efectoWalkie = efectoWalkie,
                obrasProgramadas = obrasProgramadas,
            )
        }
        SnackbarHost(avisos, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(Espacio.l))
    }
    if (avisandoExportar) {
        DialogoExportarCopia(
            onConfirmar = {
                avisandoExportar = false
                guardarCopia.launch(nombreArchivoCopia())
            },
            onCancelar = { avisandoExportar = false },
        )
    }
    if (confirmando) {
        DialogoImportarCopia(
            onConfirmar = {
                confirmando = false
                elegirCopia.launch(TIPOS_COPIA)
            },
            onCancelar = { confirmando = false },
        )
    }
    AvisoCopia(estadoCopia, avisos, copia::avisoVisto)
}

/** Los callbacks de ajustes que son un método del ViewModel. */
private fun accionesDe(
    viewModel: AjustesViewModel,
    onVolver: () -> Unit,
) = AccionesAjustes(
    onVolver = onVolver,
    onNivelZoom = viewModel::onNivelZoom,
    onIcono = viewModel::onIcono,
    onOrientacion = viewModel::onOrientacion,
    onAnticipacion = viewModel::onAnticipacion,
    onNotasSimplificadas = viewModel::onNotasSimplificadas,
    onModoCopiloto = viewModel::onModoCopiloto,
    onVozCopiloto = viewModel::onVozCopiloto,
    onProbarVoz = viewModel::onProbarVoz,
    onDescargarVoz = viewModel::onDescargarVoz,
    onActivarConCopiloto = viewModel::onActivarConCopiloto,
    onVolumenVoz = viewModel::onVolumenVoz,
    onAudioCasco = viewModel::onAudioCasco,
    onEscuchaCascoSiempre = viewModel::onEscuchaCascoSiempre,
    onEscucharEjemplo = viewModel::onEscucharEjemplo,
    onTema = viewModel::onTema,
    onTamanoTexto = viewModel::onTamanoTexto,
    onCapa = viewModel::onCapa,
    onRelieve = viewModel::onRelieve,
    onEfectoWalkie = viewModel::onEfectoWalkie,
    onObrasProgramadas = viewModel::onObrasProgramadas,
    onCronometrar = viewModel::onCronometrar,
    onNotasGrandes = viewModel::onNotasGrandes,
    onAvisarCruces = viewModel::onAvisarCruces,
    onAvisarPuentes = viewModel::onAvisarPuentes,
    onAvisarResaltos = viewModel::onAvisarResaltos,
    onAvisarRasantes = viewModel::onAvisarRasantes,
    onAvisarSalidasAutopista = viewModel::onAvisarSalidasAutopista,
    onAvisarRotondas = viewModel::onAvisarRotondas,
    onAvisarRadares = viewModel::onAvisarRadares,
    onAvisarIncidencias = viewModel::onAvisarIncidencias,
    onAvisarVelocidad = viewModel::onAvisarVelocidad,
    onVelocidadHabla = viewModel::onVelocidadHabla,
    onBorrarCasa = viewModel::onBorrarCasa,
    onBorrarTrabajo = viewModel::onBorrarTrabajo,
)
