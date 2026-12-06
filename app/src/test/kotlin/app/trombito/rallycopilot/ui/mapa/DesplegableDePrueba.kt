package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * El desplegable del panel inferior con su asa (la barrita de la hoja, con el chip de la salida y sus avisos) y su
 * propio estado de abierto o cerrado (en la pantalla lo guarda [MapaScreen]), para probarlo suelto: plegado al
 * empezar, como en la conducción.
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
    val control = ControlDesplegable(abierto, silenciado, sesion) { abierto = it }
    Column {
        DesplegableConduccion(botones, control, parado, compacto)
        AvisosDeSesionEnHoja(control)
        AsaDesplegable(control)
    }
}
