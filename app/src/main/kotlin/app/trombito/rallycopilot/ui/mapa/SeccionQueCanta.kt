package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.ajustes.ETIQUETA_NOTAS_SIMPLIFICADAS
import app.trombito.rallycopilot.ui.ajustes.FilaInterruptor
import app.trombito.rallycopilot.ui.copiloto.AccionesAvisos
import app.trombito.rallycopilot.ui.copiloto.CopilotoEnMapa
import app.trombito.rallycopilot.ui.copiloto.InterruptoresAvisos
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono

/** La sección «Qué canta» de la hoja de conducción subida. */
const val ETIQUETA_QUE_CANTA = "mapa-que-canta"

/**
 * «Qué canta»: lo que el copiloto dice, en la hoja de conducción debajo de los botones de acción. El interruptor de
 * las notas simples, los seis de las indicaciones de la carretera (cruces, puentes, resaltos, rasantes, salidas de
 * autopista y rotondas) y los tres avisos por voz (radares, incidencias y velocidad). Cada cambio se guarda y vale al
 * momento, sin cerrar la hoja ni parar la conducción. Colores del tema de la hoja.
 */
@Composable
internal fun SeccionQueCanta(
    copiloto: CopilotoEnMapa,
    modifier: Modifier = Modifier,
) {
    val estado = copiloto.estado
    val acciones = copiloto.acciones
    Column(
        modifier = modifier.fillMaxWidth().testTag(ETIQUETA_QUE_CANTA),
        verticalArrangement = Arrangement.spacedBy(Espacio.m),
    ) {
        Text(
            text = stringResource(R.string.desplegable_que_canta),
            style = EtiquetaIcono,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() },
        )
        FilaInterruptor(
            titulo = stringResource(R.string.ajustes_notas_simplificadas),
            marcado = estado.notasSimplificadas,
            onCambio = acciones.onNotasSimplificadas,
            etiqueta = ETIQUETA_NOTAS_SIMPLIFICADAS,
        )
        InterruptoresIndicaciones(estado, acciones)
        InterruptoresAvisos(
            radares = estado.avisarRadares,
            incidencias = estado.avisarIncidencias,
            velocidad = estado.avisarVelocidad,
            acciones =
                AccionesAvisos(acciones.onAvisarRadares, acciones.onAvisarIncidencias, acciones.onAvisarVelocidad),
        )
    }
}
