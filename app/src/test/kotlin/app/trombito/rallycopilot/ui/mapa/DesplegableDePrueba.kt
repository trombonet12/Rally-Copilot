package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion

/**
 * La hoja de conducción que sube, pegada abajo de la pantalla, con su asa (la barrita con el chip de la salida y sus
 * avisos) y las acciones y la salida debajo de su fila, y su propio estado de abierta o plegada (en la pantalla lo
 * guarda [MapaScreen]), para probarla suelta: plegada al empezar, como en la conducción.
 */
@Composable
internal fun DesplegableDePrueba(
    sesion: SesionEnMapa = SesionEnMapa(),
    botones: BotonesMapa = BotonesMapa(),
    parado: Boolean = true,
    compacto: Boolean = false,
    silenciado: Boolean = false,
) {
    var abierto by remember { mutableStateOf(false) }
    val alcance = rememberCoroutineScope()
    val estado = remember { EstadoHoja(alcance) }
    val control = ControlDesplegable(abierto, silenciado, sesion) { abierto = it }
    SincronizarHoja(estado, abierto)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        HojaConduccion(
            datos = DatosHoja(MapaUiState(), EstadoNavegacion.Libre(0L, 0.0), null),
            acciones = AccionesHoja(onSalir = {}, onTerminar = {}, onBuscarDestino = null, onBuscarGuiando = {}),
            desplegable =
                HojaDesplegable(control, estado) {
                    DesplegableConduccion(botones, control, parado, compacto)
                },
        )
    }
}
