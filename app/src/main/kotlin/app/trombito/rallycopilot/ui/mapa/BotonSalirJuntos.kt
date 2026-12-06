package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.comun.HojaInferiorWrc
import app.trombito.rallycopilot.ui.comun.LocalLadoBotonMapa
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.VarianteTarjeta
import app.trombito.rallycopilot.ui.comunidad.GrupoElegible
import app.trombito.rallycopilot.ui.comunidad.IconosComunidad
import app.trombito.rallycopilot.ui.comunidad.SalirJuntosUi
import app.trombito.rallycopilot.ui.theme.AmbarSobreCarbon
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.CarbonTranslucido
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Radios
import app.trombito.rallycopilot.ui.theme.RojoAcento
import app.trombito.rallycopilot.ui.theme.TextoSobreCarbon
import kotlinx.coroutines.delay

const val ETIQUETA_SALIR_JUNTOS_BOTON = "mapa-salir-juntos"
const val ETIQUETA_SALIR_JUNTOS_HOJA = "mapa-salir-juntos-hoja"
const val ETIQUETA_SALIR_JUNTOS_GRUPO = "mapa-salir-juntos-grupo-"
const val ETIQUETA_SALIR_JUNTOS_FALLO = "mapa-salir-juntos-fallo"

private const val OPACIDAD_DESHABILITADO = 0.38f
private const val DURACION_FALLO_MS = 4_000L

/**
 * El botón de grupo de la columna del mapa («Salir juntos»): redondo, de carbón como los demás, con el icono del
 * grupo. Un toque empieza la salida con el último grupo (con la ruta guiada, si la hay); mantenerlo pulsado (o la
 * acción de accesibilidad «Elegir otro grupo») abre la hoja para elegir otro. Es fijo: también se usa en marcha. No
 * pinta nada sin grupos (o con una salida ya en marcha, que lleva su panel).
 */
@Composable
internal fun BotonSalirJuntos(
    salir: SalirJuntosUi,
    acciones: AccionesSalirJuntos,
    modifier: Modifier = Modifier,
) {
    val ultimo = salir.ultimo ?: return
    var eligiendo by rememberSaveable { mutableStateOf(false) }
    val habilitado = !salir.ocupado
    val tocar by rememberUpdatedState({ acciones.onSalir(ultimo.id) })
    val elegir by rememberUpdatedState({ eligiendo = true })
    val haptico = LocalHapticFeedback.current
    val descripcion = stringResource(R.string.salir_juntos_boton, ultimo.nombre)
    val accionToque = stringResource(R.string.salir_juntos_boton_accion)
    val accionLarga = stringResource(R.string.salir_juntos_boton_larga)
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .alpha(if (habilitado) 1f else OPACIDAD_DESHABILITADO)
                .size(LocalLadoBotonMapa.current)
                .shadow(Medidas.sombraMapa, Radios.formaCirculo, clip = false)
                .clip(Radios.formaCirculo)
                .background(CarbonTranslucido)
                .testTag(ETIQUETA_SALIR_JUNTOS_BOTON)
                .gestosDelBoton(habilitado, haptico, { tocar() }, { elegir() })
                .semantics(mergeDescendants = true) {
                    contentDescription = descripcion
                    role = Role.Button
                    if (habilitado) {
                        onClick(label = accionToque) {
                            tocar()
                            true
                        }
                        onLongClick(label = accionLarga) {
                            elegir()
                            true
                        }
                    } else {
                        disabled()
                    }
                },
    ) {
        Icon(
            imageVector = IconosComunidad.Grupo,
            contentDescription = null,
            tint = if (salir.conRutaGuiada) AmbarSobreCarbon else TextoSobreCarbon,
            modifier = Modifier.size(Medidas.iconoCabecera),
        )
    }
    if (eligiendo) {
        HojaElegirGrupo(
            grupos = salir.grupos,
            conRuta = salir.conRutaGuiada,
            onElegir = {
                eligiendo = false
                acciones.onSalir(it)
            },
            onCerrar = { eligiendo = false },
        )
    }
}

/** Un toque sale con el último grupo; mantenerlo pulsado (con una vibración) abre la hoja para elegir otro. */
private fun Modifier.gestosDelBoton(
    habilitado: Boolean,
    haptico: HapticFeedback,
    alTocar: () -> Unit,
    alElegir: () -> Unit,
): Modifier =
    pointerInput(habilitado) {
        if (habilitado) {
            detectTapGestures(
                onTap = { alTocar() },
                onLongPress = {
                    haptico.performHapticFeedback(HapticFeedbackType.LongPress)
                    alElegir()
                },
            )
        }
    }

/** La hoja para elegir con qué grupo salir: una fila de 48 dp o más por grupo; dice si se compartirá la ruta. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HojaElegirGrupo(
    grupos: List<GrupoElegible>,
    conRuta: Boolean,
    onElegir: (String) -> Unit,
    onCerrar: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onCerrar,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.testTag(ETIQUETA_SALIR_JUNTOS_HOJA),
        shape = Radios.formaHoja,
        containerColor = Color.Transparent,
        dragHandle = null,
    ) {
        HojaInferiorWrc {
            Text(
                text = stringResource(R.string.salir_juntos_elegir_titulo),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (conRuta) {
                Text(
                    text = stringResource(R.string.salir_juntos_con_ruta),
                    style = Ayuda,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(Modifier.heightIn(max = ALTO_MAX_HOJA).verticalScroll(rememberScrollState())) {
                grupos.forEach { grupo -> FilaGrupo(grupo) { onElegir(grupo.id) } }
            }
        }
    }
}

private val ALTO_MAX_HOJA = Medidas.zonaTactil * 5

@Composable
private fun FilaGrupo(
    grupo: GrupoElegible,
    onClick: () -> Unit,
) {
    val descripcion = stringResource(R.string.salir_juntos_grupo_descripcion, grupo.nombre)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Medidas.zonaTactil)
                .testTag(ETIQUETA_SALIR_JUNTOS_GRUPO + grupo.id)
                .pointerInput(grupo.id) { detectTapGestures(onTap = { onClick() }) }
                .semantics(mergeDescendants = true) {
                    contentDescription = descripcion
                    role = Role.Button
                    onClick {
                        onClick()
                        true
                    }
                }.padding(vertical = Espacio.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.m),
    ) {
        Icon(
            imageVector = IconosComunidad.Grupo,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(Medidas.iconoLista),
        )
        Text(
            text = grupo.nombre,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

/**
 * «No se ha podido empezar la salida»: aviso breve junto a la zona de abajo cuando falla «Salir juntos»; se retira
 * solo a los [DURACION_FALLO_MS] ms (o al cambiar el estado) y TalkBack lo anuncia al aparecer.
 */
@Composable
internal fun AvisoSalirJuntosFallo(
    salir: SalirJuntosUi,
    acciones: AccionesSalirJuntos,
) {
    if (!salir.fallo || !salir.visible) return
    val alVer by rememberUpdatedState(acciones.onFalloVisto)
    LaunchedEffect(salir.fallo) {
        delay(DURACION_FALLO_MS)
        alVer()
    }
    TarjetaWrc(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(ETIQUETA_SALIR_JUNTOS_FALLO)
                .semantics { liveRegion = LiveRegionMode.Polite },
        variante = VarianteTarjeta.MAPA,
        relleno = Espacio.s,
    ) {
        Text(
            text = stringResource(R.string.salir_juntos_fallo),
            style = Ayuda,
            color = RojoAcento,
            modifier = Modifier.padding(horizontal = Espacio.xs),
        )
    }
}
