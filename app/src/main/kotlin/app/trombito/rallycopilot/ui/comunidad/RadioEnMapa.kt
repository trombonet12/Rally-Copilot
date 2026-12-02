package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.comunidad.EstadoRadio
import app.trombito.rallycopilot.domain.comunidad.FalloRadio
import app.trombito.rallycopilot.domain.comunidad.HablaPorRadio
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.VarianteTarjeta
import app.trombito.rallycopilot.ui.theme.AmbarSobreCarbon
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.CarbonTranslucido
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Radios
import app.trombito.rallycopilot.ui.theme.RojoAcento
import app.trombito.rallycopilot.ui.theme.TextoSobreCarbon

const val ETIQUETA_RADIO_BOTON = "mapa-radio-boton"
const val ETIQUETA_RADIO_AVISO = "mapa-radio-aviso"

private val ICONO_RADIO = 28.dp
private val ICONO_AVISO = 18.dp

/** Callbacks del botón de la radio: pulsar empieza a grabar y soltar envía la nota. */
class AccionesRadio(
    val onPulsar: () -> Unit = {},
    val onSoltar: () -> Unit = {},
)

/**
 * El botón de la radio del grupo: redondo, de carbón como los del mapa, con el micrófono. Se graba **mientras se
 * mantiene pulsado** y se envía al soltar. Con TalkBack, que no puede mantener, un toque empieza y el siguiente envía.
 * Pulsado se marca en rojo (grabando); enviando, en ámbar. Es el rojo de acento, nunca un fondo.
 */
@Composable
fun BotonRadio(
    estado: EstadoRadio,
    acciones: AccionesRadio,
    modifier: Modifier = Modifier,
) {
    val grabando = estado.grabando
    val enviando = estado.enviando
    val color =
        when {
            grabando -> RojoAcento
            enviando -> AmbarSobreCarbon
            else -> TextoSobreCarbon
        }
    val pulsar by rememberUpdatedState(acciones.onPulsar)
    val soltar by rememberUpdatedState(acciones.onSoltar)
    val descripcion = stringResource(R.string.radio_descripcion)
    val textoEstado =
        stringResource(
            when {
                grabando -> R.string.radio_estado_grabando
                enviando -> R.string.radio_estado_enviando
                else -> R.string.radio_estado_libre
            },
        )
    val accion = if (grabando) R.string.radio_descripcion_accion_enviar else R.string.radio_descripcion_accion_hablar
    val textoAccion = stringResource(accion)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            modifier
                .testTag(ETIQUETA_RADIO_BOTON)
                .semantics(mergeDescendants = true) {
                    contentDescription = descripcion
                    role = Role.Button
                    stateDescription = textoEstado
                    onClick(label = textoAccion) {
                        if (grabando) soltar() else pulsar()
                        true
                    }
                },
    ) {
        CirculoRadio(color, resaltado = grabando || enviando, alPulsar = { pulsar() }, alSoltar = { soltar() })
        Text(
            text = stringResource(R.string.radio_etiqueta),
            style = EtiquetaIcono,
            color = TextoSobreCarbon,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier =
                Modifier
                    .padding(top = Espacio.xs)
                    .background(CarbonTranslucido, Radios.formaPildora)
                    .padding(horizontal = Espacio.s, vertical = Espacio.xs / 2)
                    .clearAndSetSemantics {},
        )
    }
}

/** El círculo del micrófono: pulsar llama a [alPulsar] y soltar a [alSoltar]; [resaltado] le pone el borde de color. */
@Composable
private fun CirculoRadio(
    color: Color,
    resaltado: Boolean,
    alPulsar: () -> Unit,
    alSoltar: () -> Unit,
) {
    val haptico = LocalHapticFeedback.current
    val borde =
        if (resaltado) {
            Modifier.border(BorderStroke(Medidas.bordeActivo, color), Radios.formaCirculo)
        } else {
            Modifier
        }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(Medidas.botonMapa)
                .shadow(Medidas.sombraMapa, Radios.formaCirculo, clip = false)
                .clip(Radios.formaCirculo)
                .background(CarbonTranslucido)
                .then(borde)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            haptico.performHapticFeedback(HapticFeedbackType.LongPress)
                            alPulsar()
                            try {
                                tryAwaitRelease()
                            } finally {
                                alSoltar()
                            }
                        },
                    )
                },
    ) {
        Icon(Iconos.Microfono, contentDescription = null, tint = color, modifier = Modifier.size(ICONO_RADIO))
    }
}

/**
 * Aviso breve de quién habla por la radio mientras suena su nota: la flecha de su color y su nombre. TalkBack lo
 * anuncia al aparecer («Habla Fulano»).
 */
@Composable
fun AvisoRadio(
    habla: HablaPorRadio,
    modifier: Modifier = Modifier,
) {
    val texto = stringResource(R.string.radio_habla, habla.miembro.seudonimo)
    TarjetaWrc(
        modifier =
            modifier
                .testTag(ETIQUETA_RADIO_AVISO)
                .semantics {
                    contentDescription = texto
                    liveRegion = LiveRegionMode.Polite
                },
        variante = VarianteTarjeta.MAPA,
        relleno = Espacio.s,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espacio.s)) {
            FlechaMiembro(habla.miembro.color)
            Icon(
                imageVector = Iconos.Microfono,
                contentDescription = null,
                tint = AmbarSobreCarbon,
                modifier = Modifier.size(ICONO_AVISO),
            )
            Text(
                text = habla.miembro.seudonimo,
                style = Ayuda.copy(fontWeight = FontWeight.Bold),
                color = TextoSobreCarbon,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

/** El texto del último fallo de la radio (se muestra unos segundos bajo el botón). */
@Composable
fun textoFalloRadio(fallo: FalloRadio): String =
    stringResource(
        when (fallo) {
            FalloRadio.SIN_SESION -> R.string.radio_fallo_sin_sesion
            FalloRadio.SIN_MICROFONO -> R.string.radio_fallo_sin_microfono
            FalloRadio.SIN_AUDIO -> R.string.radio_fallo_sin_audio
            FalloRadio.SIN_CONEXION -> R.string.radio_fallo_sin_conexion
        },
    )
