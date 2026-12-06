package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.comunidad.ClasificacionCelda
import app.trombito.rallycopilot.ui.comun.HojaInferiorWrc
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Radios
import app.trombito.rallycopilot.ui.theme.Titulo

/** Etiqueta de prueba de la hoja con la clasificación de un tramo. */
const val ETIQUETA_GRUPO_HOJA_CELDA = "comunidad-grupo-hoja-celda"

/** Etiqueta del botón de cerrar de esa hoja. */
const val ETIQUETA_GRUPO_HOJA_CERRAR = "comunidad-grupo-hoja-cerrar"

private const val FRACCION_ALTO_MAXIMO = 0.7f

/**
 * La clasificación completa de un tramo del mapa, en una hoja inferior: nombre del tramo y, por puesto, quién, con qué
 * tiempo y cuánto pierde frente al líder. Tu fila va en negrita. [alCerrar] la cierra (también al tocar fuera).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HojaCeldaGrupo(
    clasificacion: ClasificacionCelda,
    yoAutor: String?,
    alCerrar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val altoVentana = LocalWindowInfo.current.containerSize.height
    val altoMaximo = with(LocalDensity.current) { (altoVentana * FRACCION_ALTO_MAXIMO).toDp() }
    ModalBottomSheet(
        onDismissRequest = alCerrar,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = modifier.testTag(ETIQUETA_GRUPO_HOJA_CELDA),
        sheetMaxWidth = Dp.Unspecified,
        shape = Radios.formaHoja,
        containerColor = Color.Transparent,
        dragHandle = null,
    ) {
        HojaInferiorWrc(Modifier.heightIn(max = altoMaximo)) {
            Text(
                text = nombreDeTramo(clasificacion),
                style = Titulo,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.comunidad_hoja_subtitulo),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = Espacio.s),
            )
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                clasificacion.puestos.forEach { FilaPuesto(it, esYo = it.miembro.autor == yoAutor) }
            }
            TextButton(
                onClick = alCerrar,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = Medidas.zonaTactil)
                        .testTag(ETIQUETA_GRUPO_HOJA_CERRAR),
            ) {
                Text(
                    text = stringResource(R.string.comunidad_cerrar),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
