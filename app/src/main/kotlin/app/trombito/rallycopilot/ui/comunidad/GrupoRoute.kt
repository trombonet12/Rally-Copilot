package app.trombito.rallycopilot.ui.comunidad

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.trombito.rallycopilot.R
import kotlinx.coroutines.launch

/** Abre el menú Compartir con [envio]; false si no hay app que lo reciba o la ruta del archivo no se sirve. */
private fun abrir(
    contexto: Context,
    envio: Intent,
): Boolean =
    try {
        contexto.startActivity(envio)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }

/**
 * Conecta un grupo con su ViewModel y con el sistema: comparte el enlace (texto) o el archivo `.rcgrupo` por el menú
 * de Android (el archivo se escribe fuera del hilo principal) e importa uno elegido con el selector de documentos
 * (leído también fuera del hilo principal). Al salir del grupo vuelve a la lista ([onSalido]); al empezar una salida
 * en vivo abre el mapa ([onAbrirMapa]); al regenerar la invitación abre el grupo nuevo ([onAbrirGrupo]).
 */
@Composable
@Suppress("LongParameterList") // la pantalla y sus salidas hacia la navegación, todas con valor por defecto
fun GrupoRoute(
    onVolver: () -> Unit,
    onSalido: () -> Unit,
    modifier: Modifier = Modifier,
    onAbrirMapa: () -> Unit = {},
    onAbrirGrupo: (String) -> Unit = {},
    viewModel: GrupoViewModel = hiltViewModel(),
) {
    val estado by viewModel.uiState.collectAsStateWithLifecycle()
    val contexto = LocalContext.current
    val recursos = LocalResources.current
    val alcance = rememberCoroutineScope()
    val tituloEnlace = stringResource(R.string.comunidad_invitar_selector)
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onPararWifi() }
    AtenderEventosDelGrupo(viewModel, onSalido, onAbrirMapa)
    val elegirArchivo =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                alcance.launch {
                    val paquete = viewModel.enSegundoPlano { leerPaquete(contexto, uri) }
                    if (paquete == null) viewModel.onFalloLeer() else viewModel.onImportar(paquete)
                }
            }
        }
    GrupoScreen(
        estado = estado,
        acciones =
            AccionesGrupo(
                onVolver = onVolver,
                onCompartirEnlace = { nombre, enlace ->
                    val mensaje = recursos.getString(R.string.comunidad_invitar_mensaje, nombre, enlace)
                    abrir(contexto, intentCompartirTexto(mensaje, tituloEnlace))
                },
                onCompartirArchivo = viewModel::onCompartirArchivo,
                onImportar = { elegirArchivo.launch(TIPOS_RCGRUPO) },
                onSalir = viewModel::onSalir,
                onSalirJuntos = viewModel::onSalirJuntos,
                onTerminarSesion = viewModel::onTerminarSesion,
                onAlternarWifi = viewModel::onAlternarWifi,
                onAvisoVisto = viewModel::onAvisoVisto,
                onBloquear = viewModel::onBloquear,
                onDesbloquear = viewModel::onDesbloquear,
                onRegenerar = viewModel::onRegenerar,
                onCerrarRegenerado = viewModel::onCerrarRegenerado,
                onAbrirGrupo = onAbrirGrupo,
            ),
        modifier = modifier,
    )
}

/** Atiende lo que pide el ViewModel: compartir el archivo del grupo (escrito fuera del principal) y las salidas. */
@Composable
private fun AtenderEventosDelGrupo(
    viewModel: GrupoViewModel,
    onSalido: () -> Unit,
    onAbrirMapa: () -> Unit,
) {
    val contexto = LocalContext.current
    val tituloArchivo = stringResource(R.string.comunidad_sync_selector)
    LaunchedEffect(viewModel, contexto) {
        viewModel.eventos.collect { evento ->
            when (evento) {
                is EventoGrupo.ArchivoListo -> {
                    val archivo =
                        viewModel.enSegundoPlano {
                            escribirPaqueteParaCompartir(contexto, evento.nombreArchivo, evento.contenido)
                        }
                    val envio = archivo?.let { intentCompartirPaquete(contexto, it, tituloArchivo) }
                    if (envio == null || !abrir(contexto, envio)) viewModel.onFalloExportar()
                }

                EventoGrupo.Salido -> {
                    onSalido()
                }

                EventoGrupo.SesionIniciada -> {
                    onAbrirMapa()
                }
            }
        }
    }
}
