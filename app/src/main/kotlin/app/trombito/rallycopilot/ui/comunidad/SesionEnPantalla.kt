package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.VarianteTarjeta
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.AmbarSobreCarbon
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.TextoSecundarioSobreCarbon
import app.trombito.rallycopilot.ui.theme.TextoSobreCarbon

const val ETIQUETA_SESION_INDICADOR = "comunidad-sesion-indicador"
const val ETIQUETA_SESION_CONVOCATORIA = "comunidad-sesion-convocatoria"
const val ETIQUETA_SESION_UNIRME = "comunidad-sesion-unirme"
const val ETIQUETA_SESION_AHORA_NO = "comunidad-sesion-ahora-no"
const val ETIQUETA_SESION_FALLO = "comunidad-sesion-fallo"
const val ETIQUETA_SESION_TERMINAR_CONFIRMAR = "comunidad-sesion-terminar-confirmar"

private val ICONO_INDICADOR = 18.dp

/** Callbacks de la convocatoria entrante. */
class AccionesConvocatoria(
    val onUnirme: () -> Unit = {},
    val onAhoraNo: () -> Unit = {},
)

/**
 * Lo que la salida en vivo pone encima de cualquier pantalla, arriba y bajo la barra de estado: el indicador
 * permanente «Compartiendo posición con <grupo>» (en el mapa lo lleva el panel de la salida, así que se omite con
 * [enMapa]) y la convocatoria de un amigo que ha pulsado «Salir juntos», con «Unirme» a un toque.
 */
@Composable
fun BoxScope.SesionEnPantalla(
    estado: SesionGlobalUi,
    enMapa: Boolean,
    acciones: AccionesConvocatoria,
) {
    val grupo = estado.grupoNombre
    val convocatoria = estado.convocatoria
    val indicador = grupo != null && !enMapa
    if (!indicador && convocatoria == null) return
    Column(
        Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(Espacio.s),
        verticalArrangement = Arrangement.spacedBy(Espacio.s),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (indicador && grupo != null) IndicadorSesion(grupo)
        if (convocatoria != null) TarjetaConvocatoria(convocatoria, estado, acciones)
    }
}

/** «¿Terminar la salida?»: confirmación común al panel del mapa y a la pantalla del grupo. */
@Composable
fun DialogoTerminarSesion(
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(stringResource(R.string.sesion_terminar_titulo)) },
        text = { Text(stringResource(R.string.sesion_terminar_texto)) },
        confirmButton = {
            TextButton(onClick = onConfirmar, modifier = Modifier.testTag(ETIQUETA_SESION_TERMINAR_CONFIRMAR)) {
                Text(stringResource(R.string.sesion_terminar_confirmar))
            }
        },
        dismissButton = { TextButton(onClick = onCancelar) { Text(stringResource(R.string.sesion_cancelar)) } },
    )
}

/** Pastilla discreta de «Compartiendo posición con <grupo>»: siempre visible mientras se comparte. */
@Composable
fun IndicadorSesion(
    grupo: String,
    modifier: Modifier = Modifier,
) {
    val texto = stringResource(R.string.sesion_compartiendo, grupo)
    TarjetaWrc(
        modifier = modifier.testTag(ETIQUETA_SESION_INDICADOR).semantics { contentDescription = texto },
        variante = VarianteTarjeta.MAPA,
        relleno = Espacio.s,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espacio.s)) {
            Icon(
                imageVector = IconosComunidad.Grupo,
                contentDescription = null,
                tint = AmbarSobreCarbon,
                modifier = Modifier.size(ICONO_INDICADOR),
            )
            Text(
                text = texto,
                style = Ayuda,
                color = TextoSobreCarbon,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

/**
 * «Joan sale con Amigos»: tarjeta no modal (no tapa el mapa como un diálogo) con «Unirme» y «Ahora no», de 48 dp. Si
 * la salida va con ruta guiada lo dice. TalkBack la anuncia al aparecer.
 */
@Composable
private fun TarjetaConvocatoria(
    ofrecida: ConvocatoriaUi,
    estado: SesionGlobalUi,
    acciones: AccionesConvocatoria,
) {
    val lider = ofrecida.convocatoria.lider.seudonimo
    val descripcion = stringResource(R.string.sesion_convocatoria_descripcion, lider, ofrecida.grupoNombre)
    TarjetaWrc(
        modifier =
            Modifier
                .testTag(ETIQUETA_SESION_CONVOCATORIA)
                .semantics {
                    contentDescription = descripcion
                    liveRegion = LiveRegionMode.Polite
                },
        variante = VarianteTarjeta.MAPA,
        acentoRojo = true,
        relleno = Espacio.m,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espacio.s)) {
            FlechaMiembro(ofrecida.convocatoria.lider.color)
            Text(
                text = stringResource(R.string.sesion_convocatoria_titulo, lider, ofrecida.grupoNombre),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = TextoSobreCarbon,
            )
        }
        val conRuta = if (ofrecida.convocatoria.conRuta) stringResource(R.string.sesion_convocatoria_con_ruta) else null
        Text(
            text = listOfNotNull(stringResource(R.string.sesion_convocatoria_texto), conRuta).joinToString(" "),
            style = Ayuda,
            color = TextoSecundarioSobreCarbon,
            modifier = Modifier.padding(vertical = Espacio.xs),
        )
        if (estado.fallo) {
            Text(
                text = stringResource(R.string.sesion_fallo),
                style = Ayuda,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag(ETIQUETA_SESION_FALLO).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Box(Modifier.fillMaxWidth()) {
            Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(Espacio.s)) {
                TextButton(
                    onClick = acciones.onAhoraNo,
                    enabled = !estado.uniendo,
                    modifier = Modifier.heightIn(min = Medidas.zonaTactil).testTag(ETIQUETA_SESION_AHORA_NO),
                ) { Text(stringResource(R.string.sesion_convocatoria_ahora_no), color = TextoSecundarioSobreCarbon) }
                TextButton(
                    onClick = acciones.onUnirme,
                    enabled = !estado.uniendo,
                    modifier = Modifier.heightIn(min = Medidas.zonaTactil).testTag(ETIQUETA_SESION_UNIRME),
                ) { Text(stringResource(R.string.sesion_convocatoria_unirme), color = AmbarSobreCarbon) }
            }
        }
    }
}
