package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.ajustes.ETIQUETA_NOTAS_SIMPLIFICADAS
import app.trombito.rallycopilot.ui.ajustes.FilaInterruptor
import app.trombito.rallycopilot.ui.copiloto.CopilotoEnMapa
import app.trombito.rallycopilot.ui.theme.Espacio

/** La sección «Qué canta» de la hoja de conducción subida. */
const val ETIQUETA_QUE_CANTA = "mapa-que-canta"

/**
 * Lo que el copiloto dice, en la hoja de conducción debajo de las acciones, en dos bloques con título corto. «Qué
 * canta»: una rejilla de chips con el icono real del mapa de cada tipo de aviso (los 16, la salida de autopista, los
 * radares, las incidencias y la velocidad; radares e incidencias también ocultan su capa del mapa). «Notas»: el
 * interruptor de las notas simplificadas. Cada cambio se guarda y vale al momento, sin cerrar la hoja ni parar la
 * conducción. Colores del tema de la hoja.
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
        verticalArrangement = Arrangement.spacedBy(Espacio.l),
    ) {
        BloqueConduccion(stringResource(R.string.desplegable_que_canta)) {
            RejillaQueCanta(chipsQueCanta(estado, acciones))
        }
        BloqueConduccion(stringResource(R.string.conduccion_bloque_notas)) {
            FilaInterruptor(
                titulo = stringResource(R.string.ajustes_notas_simplificadas),
                marcado = estado.notasSimplificadas,
                onCambio = acciones.onNotasSimplificadas,
                etiqueta = ETIQUETA_NOTAS_SIMPLIFICADAS,
            )
        }
    }
}
