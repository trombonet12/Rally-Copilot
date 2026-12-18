package app.trombito.rallycopilot.ui.edicion

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.comun.BotonRedondoMapa
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.copiloto.BotonMicrofono
import app.trombito.rallycopilot.ui.theme.Espacio

const val ETIQUETA_MAPA_DESHACER = "edicion-mapa-deshacer"

/**
 * Lo que se superpone al mapa para editar notas: el editor de la nota tocada (solo con el coche parado, con fusionar
 * y dividir), el botón de deshacer la última edición (borde izquierdo, a media altura, solo parado y con algo que
 * deshacer) y, en reconocimiento, un botón de micrófono grande para dictar sin apartar la vista (borde derecho).
 */
@Composable
fun BoxScope.EdicionEnMapa(
    estado: EdicionMapaUiState,
    acciones: AccionesEdicionMapa,
    reconocimiento: Boolean,
    escuchando: Boolean,
    onEscuchar: () -> Unit,
) {
    if (reconocimiento) {
        BotonMicrofono(
            escuchando = escuchando,
            onEscuchar = onEscuchar,
            grande = true,
            modifier = Modifier.align(Alignment.CenterEnd).padding(Espacio.l),
        )
    }
    if (estado.parado && estado.deshacibles > 0) {
        BotonRedondoMapa(
            descripcion = stringResource(R.string.edicion_deshacer),
            onClick = acciones.onDeshacer,
            modifier = Modifier.align(Alignment.CenterStart).padding(Espacio.l).testTag(ETIQUETA_MAPA_DESHACER),
        ) {
            Icon(Iconos.Deshacer, contentDescription = null)
        }
    }
    estado.editor?.let { editor ->
        EditorNota(
            inicial = editor.nota,
            simplificadas = editor.simplificadas,
            onAplicar = acciones.onAplicar,
            onQuitar = acciones.onQuitar,
            onCerrar = acciones.onCerrar,
            extras =
                AccionesExtraEditor(
                    onFusionar = acciones.onFusionar.takeIf { editor.puedeFusionar },
                    onDividir = acciones.onDividir,
                ),
        )
    }
}
