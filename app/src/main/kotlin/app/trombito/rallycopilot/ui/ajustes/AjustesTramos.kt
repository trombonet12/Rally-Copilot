package app.trombito.rallycopilot.ui.ajustes

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.ajustes.AjustesConduccion

const val ETIQUETA_AJUSTES_CRONOMETRAR = "ajustes-cronometrar"

/**
 * Tramos: «Cronometrar trayectos». Activado: cada trayecto se guarda como tramo con sus pasadas (la salida es siempre
 * manual, con cuenta atrás); desactivado, las notas y el guiado siguen. La vista previa de arriba enseña el reloj
 * según lo elegido.
 */
@Composable
internal fun ControlesTramos(
    ajustes: AjustesConduccion,
    acciones: AccionesAjustes,
) {
    FilaInterruptor(
        titulo = stringResource(R.string.ajustes_cronometrar),
        marcado = ajustes.cronometrar,
        onCambio = acciones.onCronometrar,
        etiqueta = ETIQUETA_AJUSTES_CRONOMETRAR,
        detalle = stringResource(R.string.ajustes_cronometrar_corto),
        info = stringResource(R.string.ajustes_cronometrar_detalle),
    )
}
