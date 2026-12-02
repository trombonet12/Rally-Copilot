package app.trombito.rallycopilot.ui.comunidad

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.trombito.rallycopilot.ui.mapa.abrirAjustesDeLaApp

/** Estados del permiso de la cámara, que solo se usa para leer el QR de un grupo. */
enum class EstadoPermisoCamara {
    /** Concedido: se puede abrir la cámara. */
    CONCEDIDO,

    /** Aún sin pedir, o rechazado una vez: se explica para qué sirve y se puede volver a pedir. */
    EXPLICAR,

    /** Rechazado sin que el sistema vuelva a preguntar: solo se arregla en los ajustes de la app. */
    DENEGADO_PERMANENTE,
}

/**
 * Deduce el estado. Android no avisa del «no volver a preguntar»: se infiere cuando ya se pidió y el sistema ya no
 * ofrece la explicación ([mostrarRationale] falso).
 */
fun estadoPermisoCamara(
    concedido: Boolean,
    yaPedido: Boolean,
    mostrarRationale: Boolean,
): EstadoPermisoCamara =
    when {
        concedido -> EstadoPermisoCamara.CONCEDIDO
        yaPedido && !mostrarRationale -> EstadoPermisoCamara.DENEGADO_PERMANENTE
        else -> EstadoPermisoCamara.EXPLICAR
    }

/** Estado del permiso más las acciones que lo cambian; se reevalúa al volver de los ajustes (ON_RESUME). */
class PermisoCamaraUi(
    val estado: EstadoPermisoCamara,
    val pedir: () -> Unit,
    val abrirAjustes: () -> Unit,
)

@Composable
fun rememberPermisoCamara(): PermisoCamaraUi {
    val contexto = LocalContext.current
    var yaPedido by rememberSaveable { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    val lanzador =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            yaPedido = true
            revision++
        }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { revision++ }

    // `revision` fuerza la relectura del sistema tras pedir o volver de los ajustes.
    val estado =
        remember(revision, yaPedido) {
            val permiso = contexto.checkSelfPermission(Manifest.permission.CAMERA)
            estadoPermisoCamara(
                concedido = permiso == PackageManager.PERMISSION_GRANTED,
                yaPedido = yaPedido,
                mostrarRationale =
                    contexto.actividad()?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == true,
            )
        }
    return PermisoCamaraUi(
        estado = estado,
        pedir = { lanzador.launch(Manifest.permission.CAMERA) },
        abrirAjustes = { contexto.abrirAjustesDeLaApp() },
    )
}

private fun Context.actividad(): Activity? {
    var actual: Context? = this
    while (actual is ContextWrapper) {
        if (actual is Activity) return actual
        actual = actual.baseContext
    }
    return null
}
