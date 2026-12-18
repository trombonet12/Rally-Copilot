package app.trombito.rallycopilot.ui.mapa

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.trombito.rallycopilot.ui.comun.esperarPorFotogramas
import app.trombito.rallycopilot.ui.navegacion.NavegacionUiState
import app.trombito.rallycopilot.ui.navegacion.NavegacionViewModel

/**
 * Pasa el permiso de ubicación a los ViewModels. Abrir el mapa no arranca ninguna sesión: el modo libre solo
 * empieza con la bandera verde de «Conducir» y todo se para al salir (onCleared).
 */
@Composable
internal fun InformarDelPermiso(
    estado: EstadoPermisoUbicacion,
    viewModel: MapaViewModel,
    navegacionViewModel: NavegacionViewModel,
) {
    LaunchedEffect(estado) {
        val concedido = estado == EstadoPermisoUbicacion.CONCEDIDO
        viewModel.onPermisoUbicacion(concedido)
        navegacionViewModel.onPermisoUbicacion(concedido)
    }
}

/**
 * Durante la vista previa la cámara deja de seguir al coche (encuadra la ruta); al empezar o al cancelar vuelve al
 * seguimiento. No toca nada al entrar en la pantalla si no ha habido vista previa.
 */
@Composable
internal fun SeguimientoSegunVistaPrevia(
    enVistaPrevia: Boolean,
    viewModel: MapaViewModel,
) {
    var hubo by remember { mutableStateOf(false) }
    LaunchedEffect(enVistaPrevia) {
        if (enVistaPrevia) {
            hubo = true
            viewModel.onSeguimientoPerdido()
        } else if (hubo) {
            hubo = false
            viewModel.onRecentrar()
        }
    }
}

/** Sin tocar el mapa durante este tiempo (ms), en marcha, la cámara vuelve a seguir al coche. */
internal const val RECENTRAR_TRAS_MS = 10_000L

/** Por encima de esta velocidad (km/h) se considera que el coche va en marcha (parado no se recentra solo). */
internal const val VELOCIDAD_RECENTRAR_KMH = 5

/**
 * Recentrado automático: con la cámara suelta ([sigueAlCoche] falso), un gesto del usuario ([gestos], null si no hubo
 * ninguno desde que se soltó) y el coche en marcha, [RECENTRAR_TRAS_MS] después del último gesto se llama a
 * [onRecentrar]. Cada gesto reinicia la cuenta; si el coche para, se cancela y al reanudar la marcha empieza de nuevo.
 */
@Composable
internal fun RecentrarSolo(
    sigueAlCoche: Boolean,
    enMarcha: Boolean,
    gestos: Int?,
    onRecentrar: () -> Unit,
) {
    val alRecentrar by rememberUpdatedState(onRecentrar)
    LaunchedEffect(sigueAlCoche, enMarcha, gestos) {
        if (!sigueAlCoche && enMarcha && gestos != null) {
            esperarPorFotogramas(RECENTRAR_TRAS_MS)
            alRecentrar()
        }
    }
}

/** Efectos de la pantalla del mapa: permiso, posición para la navegación, vista previa y punto elegido. */
@Composable
internal fun EfectosDelMapa(
    permiso: EstadoPermisoUbicacion,
    estado: MapaUiState,
    navegacion: NavegacionUiState,
    viewModel: MapaViewModel,
    navegacionViewModel: NavegacionViewModel,
) {
    InformarDelPermiso(permiso, viewModel, navegacionViewModel)
    LaunchedEffect(estado.posicion) { navegacionViewModel.onPosicion(estado.posicion?.punto) }
    SeguimientoSegunVistaPrevia(navegacion.encuadrar, viewModel)
    // Con un punto elegido la cámara lo centra sobre su tarjeta: deja de seguir al coche (recentrar lo vuelve a pedir).
    val hayPunto = navegacion.puntoElegido != null
    LaunchedEffect(hayPunto) { if (hayPunto) viewModel.onSeguimientoPerdido() }
    val gestos by viewModel.gestos.collectAsStateWithLifecycle()
    RecentrarSolo(
        sigueAlCoche = estado.siguiendo,
        enMarcha = (estado.velocidadKmh ?: 0) > VELOCIDAD_RECENTRAR_KMH,
        gestos = gestos,
        onRecentrar = viewModel::onRecentrar,
    )
}
