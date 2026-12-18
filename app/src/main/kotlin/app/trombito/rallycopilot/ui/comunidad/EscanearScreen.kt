package app.trombito.rallycopilot.ui.comunidad

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.comun.EstadoVacioWrc
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.PantallaWrc
import app.trombito.rallycopilot.ui.comun.VarianteVacio
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Espacio
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

const val ETIQUETA_ESCANEAR_VISTA = "comunidad-escanear-vista"
const val ETIQUETA_ESCANEAR_EXPLICAR = "comunidad-escanear-explicar"
const val ETIQUETA_ESCANEAR_DENEGADO = "comunidad-escanear-denegado"
const val ETIQUETA_ESCANEAR_FALLO = "comunidad-escanear-fallo"
const val ETIQUETA_ESCANEAR_AYUDA = "comunidad-escanear-ayuda"

private val LADO_VISOR = 260.dp
private val GROSOR_VISOR = 4.dp
private val RADIO_VISOR = 16.dp

/** La vista de la cámara: recibe el modificador y avisa del texto leído y de si no se pudo abrir la cámara. */
typealias VistaCamara = @Composable (modifier: Modifier, alLeer: (String) -> Unit, alFallar: () -> Unit) -> Unit

/**
 * Escáner de invitaciones: pide la cámara con su explicación (y los ajustes si se denegó para siempre) y, con permiso,
 * enseña la vista de la cámara con un visor y una frase de ayuda. [camara] es la vista real de CameraX, sustituible en
 * las pruebas. El QR se lee solo; [onLeido] recibe su texto una vez.
 */
@Composable
fun EscanearScreen(
    permiso: PermisoCamaraUi,
    onLeido: (String) -> Unit,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    camara: VistaCamara = VistaCamaraQr,
) {
    var fallo by remember { mutableStateOf(false) }
    PantallaWrc(
        titulo = stringResource(R.string.comunidad_escanear_titulo),
        onVolver = onVolver,
        modifier = modifier,
    ) {
        when {
            permiso.estado == EstadoPermisoCamara.EXPLICAR -> {
                EstadoVacioWrc(
                    icono = Iconos.Camara,
                    titulo = stringResource(R.string.comunidad_camara_titulo),
                    texto = stringResource(R.string.comunidad_camara_texto),
                    etiqueta = ETIQUETA_ESCANEAR_EXPLICAR,
                    etiquetaAccion = stringResource(R.string.comunidad_camara_permitir),
                    onAccion = permiso.pedir,
                    variante = VarianteVacio.SIN_MAPAS,
                    modifier = Modifier.weight(1f),
                )
            }

            permiso.estado == EstadoPermisoCamara.DENEGADO_PERMANENTE -> {
                EstadoVacioWrc(
                    icono = Iconos.Camara,
                    titulo = stringResource(R.string.comunidad_camara_denegada_titulo),
                    texto = stringResource(R.string.comunidad_camara_denegada_texto),
                    etiqueta = ETIQUETA_ESCANEAR_DENEGADO,
                    etiquetaAccion = stringResource(R.string.comunidad_camara_ajustes),
                    onAccion = permiso.abrirAjustes,
                    variante = VarianteVacio.ERROR,
                    modifier = Modifier.weight(1f),
                )
            }

            fallo -> {
                EstadoVacioWrc(
                    icono = Iconos.Camara,
                    titulo = stringResource(R.string.comunidad_camara_titulo),
                    texto = stringResource(R.string.comunidad_camara_fallo),
                    etiqueta = ETIQUETA_ESCANEAR_FALLO,
                    variante = VarianteVacio.ERROR,
                    modifier = Modifier.weight(1f),
                )
            }

            else -> {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    camara(Modifier.fillMaxSize(), onLeido) { fallo = true }
                    VisorConAyuda()
                }
            }
        }
    }
}

/** El visor centrado y la frase de ayuda abajo, sobre la cámara. */
@Composable
private fun BoxScope.VisorConAyuda() {
    Visor(Modifier.align(Alignment.Center))
    Text(
        text = stringResource(R.string.comunidad_escanear_ayuda),
        style = Ayuda,
        color = MaterialTheme.colorScheme.onSurface,
        modifier =
            Modifier
                .align(Alignment.BottomCenter)
                .padding(Espacio.xl)
                .testTag(ETIQUETA_ESCANEAR_AYUDA),
    )
}

/** Esquinas del visor sobre la cámara: guía visual, sin significado para TalkBack. */
@Composable
private fun Visor(modifier: Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier.padding(Espacio.l).clearAndSetSemantics {}) {
        val lado = LADO_VISOR.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset((size.width - lado) / 2f, (size.height - lado) / 2f),
            size = Size(lado, lado),
            cornerRadius = CornerRadius(RADIO_VISOR.toPx()),
            style = Stroke(GROSOR_VISOR.toPx()),
        )
    }
}

/** La vista real: previsualización de CameraX con el analizador de QR; se libera al salir de la pantalla. */
val VistaCamaraQr: VistaCamara = { modifier, alLeer, alFallar ->
    val contexto = LocalContext.current
    val ciclo = LocalLifecycleOwner.current
    val leer by rememberUpdatedState(alLeer)
    val fallar by rememberUpdatedState(alFallar)
    val vistaPrevia = remember { PreviewView(contexto) }
    DisposableEffect(ciclo, vistaPrevia) {
        val ejecutor = Executors.newSingleThreadExecutor()
        val principal = ContextCompat.getMainExecutor(contexto)
        val futuro = ProcessCameraProvider.getInstance(contexto)
        val yaLeido = AtomicBoolean(false)
        var proveedor: ProcessCameraProvider? = null
        futuro.addListener({
            try {
                val camara = futuro.get()
                proveedor = camara
                val previa = Preview.Builder().build()
                previa.setSurfaceProvider(vistaPrevia.surfaceProvider)
                val analisis =
                    ImageAnalysis
                        .Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                analisis.setAnalyzer(
                    ejecutor,
                    AnalizadorQr { texto ->
                        if (yaLeido.compareAndSet(false, true)) principal.execute { leer(texto) }
                    },
                )
                camara.unbindAll()
                camara.bindToLifecycle(ciclo, CameraSelector.DEFAULT_BACK_CAMERA, previa, analisis)
            } catch (_: ExecutionException) {
                fallar()
            } catch (_: InterruptedException) {
                fallar()
            } catch (_: IllegalStateException) {
                fallar()
            } catch (_: IllegalArgumentException) {
                fallar()
            }
        }, principal)
        onDispose {
            proveedor?.unbindAll()
            ejecutor.shutdown()
        }
    }
    val descripcion = stringResource(R.string.comunidad_escanear_vista)
    AndroidView(
        factory = { vistaPrevia },
        modifier = modifier.testTag(ETIQUETA_ESCANEAR_VISTA).semantics { contentDescription = descripcion },
    )
}
