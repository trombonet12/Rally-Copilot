package app.trombito.rallycopilot.ui.tramos

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso

/**
 * La cuenta atrás que arranca sola al iniciar una ruta guiada: en cuanto el [crono] pide la cuenta atrás
 * ([CronoEnCurso.cuentaAtrasAlEmpezar], con la salida aún sin dar) se encienden las luces y suena la voz del copiloto
 * por el mismo camino que el botón «SALIDA» ([LocalAccionesSalidaCrono]: palabras con `decir`, salida al «vamos»).
 * Salta una vez por conducción guiada; tocar fuera la cancela y entonces la
 * salida queda en el botón «SALIDA». Sin [LocalAccionesSalidaCrono] no hay a quién dar la salida y no hace nada.
 */
@Composable
fun CuentaAtrasGuiada(crono: CronoEnCurso?) {
    val acciones = LocalAccionesSalidaCrono.current
    val pide = crono?.cuentaAtrasAlEmpezar == true && crono.esperaSalidaManual
    // Guardados con el estado de la pantalla: girar el móvil no repite una cuenta atrás cancelada.
    var contando by rememberSaveable { mutableStateOf(false) }
    var atendida by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(pide) {
        if (!pide) {
            atendida = false
        } else if (!atendida) {
            atendida = true
            contando = true
        }
    }
    if (contando && acciones != null) {
        CuentaAtras(onDecir = acciones.onDecir, onYa = acciones.onSalida, onCerrar = { contando = false })
    }
}
