@file:Suppress("TooManyFunctions") // el panel de la salida agrupa su cabecera, lista, filas y líneas de estado

package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.comunidad.AvisoSesion
import app.trombito.rallycopilot.domain.comunidad.EstadoRadio
import app.trombito.rallycopilot.domain.comunidad.EstadoSesion
import app.trombito.rallycopilot.ui.comun.BotonIcono
import app.trombito.rallycopilot.ui.comun.EstadoBotonIcono
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.VarianteTarjeta
import app.trombito.rallycopilot.ui.comunidad.AccionesRadio
import app.trombito.rallycopilot.ui.comunidad.AvisoRadio
import app.trombito.rallycopilot.ui.comunidad.BotonRadio
import app.trombito.rallycopilot.ui.comunidad.DialogoTerminarSesion
import app.trombito.rallycopilot.ui.comunidad.FlechaMiembro
import app.trombito.rallycopilot.ui.comunidad.IconosComunidad
import app.trombito.rallycopilot.ui.comunidad.IndicadorSesion
import app.trombito.rallycopilot.ui.comunidad.ParticipanteSesion
import app.trombito.rallycopilot.ui.comunidad.filaDeSesion
import app.trombito.rallycopilot.ui.comunidad.filaMovida
import app.trombito.rallycopilot.ui.comunidad.textoFalloRadio
import app.trombito.rallycopilot.ui.theme.AmbarSobreCarbon
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.RojoAcento
import app.trombito.rallycopilot.ui.theme.TextoSecundarioSobreCarbon
import app.trombito.rallycopilot.ui.theme.TextoSobreCarbon
import app.trombito.rallycopilot.ui.tramos.formatearDelta

const val ETIQUETA_PANEL_SESION = "mapa-sesion-panel"
const val ETIQUETA_PANEL_SESION_CABECERA = "mapa-sesion-cabecera"
const val ETIQUETA_PANEL_SESION_AVISO = "mapa-sesion-aviso"
const val ETIQUETA_PANEL_SESION_SIN_CONEXION = "mapa-sesion-sin-conexion"
const val ETIQUETA_PANEL_SESION_FALLO = "mapa-sesion-fallo"
const val ETIQUETA_PANEL_SESION_FILA = "mapa-sesion-fila-"
const val ETIQUETA_PANEL_SESION_SUBIR = "mapa-sesion-subir-"
const val ETIQUETA_PANEL_SESION_BAJAR = "mapa-sesion-bajar-"
const val ETIQUETA_PANEL_SESION_TERMINAR = "mapa-sesion-terminar"
const val ETIQUETA_PANEL_SESION_ORDEN_PARADO = "mapa-sesion-orden-parado"
const val ETIQUETA_PANEL_RADIO_FALLO = "mapa-radio-fallo"
const val ETIQUETA_SESION_COMPACTA = "mapa-sesion-compacta"

private val ANCHO_PANEL = 264.dp
private val ALTO_MAX_LISTA = 232.dp
private val ICONO_PANEL = 18.dp

/** Callbacks del panel de la salida. */
class AccionesPanelSesion(
    val onTerminar: () -> Unit = {},
    val onReordenar: (List<String>) -> Unit = {},
)

/** La salida en vivo y su radio, tal como los necesita [MapaScreen] en el modo de notas grandes. */
class SesionEnMapa(
    val activa: EstadoSesion.Activa? = null,
    val radio: EstadoRadio = EstadoRadio(),
    val accionesRadio: AccionesRadio = AccionesRadio(),
) {
    /** El botón de la radio va en la columna de botones fijos (notas grandes) solo con salida y radio disponibles. */
    val conRadio: Boolean get() = activa != null && radio.disponible
}

/**
 * La salida en el modo de notas grandes, donde el panel del borde izquierdo taparía la distancia de la nota: una
 * pastilla compacta de una línea («Compartiendo posición con <grupo>») arriba del roadbook, con debajo los avisos de la
 * fila, quién habla por la radio y su último fallo. El botón de la radio va en la columna de botones.
 */
@Composable
internal fun SesionCompacta(
    sesion: SesionEnMapa,
    modifier: Modifier = Modifier,
) {
    val activa = sesion.activa ?: return
    Column(modifier.testTag(ETIQUETA_SESION_COMPACTA), verticalArrangement = Arrangement.spacedBy(Espacio.xs)) {
        IndicadorSesion(activa.grupo.nombre)
        EstadosDeSesion(activa, fallo = false)
        sesion.radio.hablando?.let { AvisoRadio(it) }
        sesion.radio.fallo?.let {
            LineaDeEstado(texto = textoFalloRadio(it), color = RojoAcento, etiqueta = ETIQUETA_PANEL_RADIO_FALLO)
        }
    }
}

/**
 * El panel de la salida colocado en el borde izquierdo del mapa, a media altura (entre la cabecera de arriba y la
 * píldora de velocidad de abajo), respetando los márgenes del sistema. Solo existe con una salida activa y sin las
 * notas grandes, que llevan la salida compacta ([SesionCompacta]) y la radio en su columna.
 */
@Composable
@Suppress("LongParameterList") // estado de la salida, los dos grupos de callbacks y el estado de la radio
internal fun BoxScope.PanelSesionDelMapa(
    activa: EstadoSesion.Activa?,
    parado: Boolean,
    fallo: Boolean,
    acciones: AccionesPanelSesion,
    radio: EstadoRadio = EstadoRadio(),
    accionesRadio: AccionesRadio = AccionesRadio(),
    notasGrandes: Boolean = false,
) {
    if (activa == null || notasGrandes) return
    PanelSesion(
        activa = activa,
        parado = parado,
        fallo = fallo,
        acciones = acciones,
        radio = radio,
        accionesRadio = accionesRadio,
        modifier =
            Modifier
                .align(Alignment.CenterStart)
                .windowInsetsPadding(insetsSinTeclado().only(WindowInsetsSides.Start))
                .padding(start = Espacio.s),
    )
}

/**
 * Discreto, estética WRC: una cabecera de carbón con «Compartiendo posición con <grupo>» (el indicador permanente; toca
 * para abrir o cerrar la lista), debajo, siempre visibles, «Sin conexión» y el aviso de la fila («Líder parado»,
 * «Reagrupad», «Alguien sin señal»), y abierta la lista de participantes con su color, puesto e intervalo y el botón
 * de terminar. El orden solo se cambia parado (flechas de 48 dp) y con una salida con ruta.
 */
@Composable
@Suppress("LongParameterList") // estado de la salida, callbacks, estado de la radio y modificador
internal fun PanelSesion(
    activa: EstadoSesion.Activa,
    parado: Boolean,
    fallo: Boolean,
    acciones: AccionesPanelSesion,
    modifier: Modifier = Modifier,
    radio: EstadoRadio = EstadoRadio(),
    accionesRadio: AccionesRadio = AccionesRadio(),
) {
    var abierto by rememberSaveable { mutableStateOf(false) }
    var confirmando by rememberSaveable { mutableStateOf(false) }
    val fila = remember(activa) { filaDeSesion(activa) }
    val reordenable = fila.any { it.orden != null }
    Column(
        modifier.widthIn(max = ANCHO_PANEL).testTag(ETIQUETA_PANEL_SESION),
        verticalArrangement = Arrangement.spacedBy(Espacio.xs),
    ) {
        TarjetaWrc(variante = VarianteTarjeta.MAPA, relleno = Espacio.s, acentoRojo = activa.aviso != null) {
            Cabecera(activa.grupo.nombre, abierto) { abierto = !abierto }
            if (abierto) {
                ListaAbierta(fila, reordenable && parado, parado, acciones.onReordenar) { confirmando = true }
            }
        }
        EstadosDeSesion(activa, fallo)
        RadioDelPanel(radio, accionesRadio)
    }
    if (confirmando) {
        DialogoTerminarSesion(
            onConfirmar = {
                confirmando = false
                acciones.onTerminar()
            },
            onCancelar = { confirmando = false },
        )
    }
}

/** La lista de participantes con el aviso de «solo parado» y el botón de terminar la salida. */
@Composable
private fun ListaAbierta(
    fila: List<ParticipanteSesion>,
    ordenable: Boolean,
    parado: Boolean,
    onReordenar: (List<String>) -> Unit,
    onTerminar: () -> Unit,
) {
    Column(Modifier.heightIn(max = ALTO_MAX_LISTA).verticalScroll(rememberScrollState())) {
        fila.forEach { p ->
            FilaDeSesion(
                participante = p,
                reordenable = ordenable,
                puedeSubir = filaMovida(fila, p.miembro.autor, -1) != null,
                puedeBajar = filaMovida(fila, p.miembro.autor, 1) != null,
                onMover = { delta -> filaMovida(fila, p.miembro.autor, delta)?.let(onReordenar) },
            )
        }
    }
    if (fila.any { it.orden != null } && !parado) {
        Text(
            text = stringResource(R.string.sesion_orden_parado),
            style = Ayuda,
            color = TextoSecundarioSobreCarbon,
            modifier = Modifier.testTag(ETIQUETA_PANEL_SESION_ORDEN_PARADO),
        )
    }
    OutlinedButton(
        onClick = onTerminar,
        modifier =
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Medidas.zonaTactil)
                .testTag(ETIQUETA_PANEL_SESION_TERMINAR),
    ) {
        Icon(Iconos.Cerrar, contentDescription = null, modifier = Modifier.size(ICONO_PANEL))
        Text(
            text = stringResource(R.string.sesion_terminar),
            modifier = Modifier.padding(start = Espacio.s),
            color = TextoSobreCarbon,
        )
    }
}

/** Las líneas de estado bajo la tarjeta: sin conexión, el aviso de la fila y el fallo al terminar. */
@Composable
private fun EstadosDeSesion(
    activa: EstadoSesion.Activa,
    fallo: Boolean,
) {
    if (activa.sinConexion) {
        LineaDeEstado(
            texto = stringResource(R.string.sesion_sin_conexion),
            color = RojoAcento,
            etiqueta = ETIQUETA_PANEL_SESION_SIN_CONEXION,
        )
    }
    activa.aviso?.let {
        LineaDeEstado(texto = textoAviso(it), color = AmbarSobreCarbon, etiqueta = ETIQUETA_PANEL_SESION_AVISO)
    }
    if (fallo) {
        LineaDeEstado(
            texto = stringResource(R.string.sesion_fallo),
            color = RojoAcento,
            etiqueta = ETIQUETA_PANEL_SESION_FALLO,
        )
    }
}

@Composable
private fun Cabecera(
    grupo: String,
    abierto: Boolean,
    onAlternar: () -> Unit,
) {
    val texto = stringResource(R.string.sesion_compartiendo, grupo)
    val estado = stringResource(if (abierto) R.string.sesion_panel_abierto else R.string.sesion_panel_cerrado)
    val accion = stringResource(R.string.sesion_panel_accion)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Medidas.zonaTactil)
                .testTag(ETIQUETA_PANEL_SESION_CABECERA)
                .clickable(onClickLabel = accion, role = Role.Button, onClick = onAlternar)
                .semantics(mergeDescendants = true) {
                    contentDescription = texto
                    stateDescription = estado
                },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        Icon(
            imageVector = IconosComunidad.Grupo,
            contentDescription = null,
            tint = AmbarSobreCarbon,
            modifier = Modifier.size(ICONO_PANEL),
        )
        Text(
            text = texto,
            style = Ayuda.copy(fontWeight = FontWeight.SemiBold),
            color = TextoSobreCarbon,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = if (abierto) Iconos.ExpandirMenos else Iconos.ExpandirMas,
            contentDescription = null,
            tint = TextoSecundarioSobreCarbon,
            modifier = Modifier.size(ICONO_PANEL),
        )
    }
}

/**
 * La radio del grupo (H47) bajo el panel, solo con una salida activa: el aviso de quién habla mientras suena su nota,
 * el botón de mantener para hablar y, unos segundos, el último fallo («No se ha podido enviar»).
 */
@Composable
private fun RadioDelPanel(
    radio: EstadoRadio,
    acciones: AccionesRadio,
) {
    if (!radio.disponible) return
    radio.hablando?.let { AvisoRadio(it) }
    BotonRadio(radio, acciones)
    radio.fallo?.let {
        LineaDeEstado(texto = textoFalloRadio(it), color = RojoAcento, etiqueta = ETIQUETA_PANEL_RADIO_FALLO)
    }
}

/** Línea suelta bajo la tarjeta (carbón con el color de aviso): TalkBack la anuncia al aparecer o cambiar. */
@Composable
private fun LineaDeEstado(
    texto: String,
    color: Color,
    etiqueta: String,
) {
    TarjetaWrc(
        modifier = Modifier.testTag(etiqueta).semantics { liveRegion = LiveRegionMode.Polite },
        variante = VarianteTarjeta.MAPA,
        relleno = Espacio.s,
    ) {
        Text(
            text = texto,
            style = Ayuda.copy(fontWeight = FontWeight.Bold),
            color = color,
        )
    }
}

@Composable
private fun textoAviso(aviso: AvisoSesion): String =
    stringResource(
        when (aviso) {
            AvisoSesion.LIDER_PARADO -> R.string.sesion_aviso_lider_parado
            AvisoSesion.REAGRUPAR -> R.string.sesion_aviso_reagrupar
            AvisoSesion.ALGUIEN_SIN_SENAL -> R.string.sesion_aviso_sin_senal
        },
    )

/** El detalle de un participante: «Líder · a 12,3 s del anterior · posición estimada · hace 75 s». */
@Composable
private fun detalleDe(p: ParticipanteSesion): String {
    val partes = mutableListOf<String>()
    if (p.esLider) partes += stringResource(R.string.sesion_lider)
    p.intervaloMs?.let { partes += stringResource(R.string.sesion_intervalo, formatearDelta(it).removePrefix("+")) }
    p.congeladaS?.let { partes += textoHace(it) }
    if (p.estimada && p.congeladaS == null) partes += stringResource(R.string.sesion_estimada)
    return partes.joinToString(" · ")
}

@Composable
private fun textoHace(segundos: Int): String =
    if (segundos < SEGUNDOS_MINUTO * 2) {
        stringResource(R.string.sesion_hace_s, segundos)
    } else {
        stringResource(R.string.sesion_hace_min, segundos / SEGUNDOS_MINUTO)
    }

private const val SEGUNDOS_MINUTO = 60

/** El puesto, la flecha de color, el nombre y el detalle de un participante, leídos por TalkBack como [descripcion]. */
@Composable
private fun DatosDeParticipante(
    p: ParticipanteSesion,
    nombre: String,
    detalle: String,
    descripcion: String,
    modifier: Modifier,
) {
    Row(
        modifier =
            modifier
                .testTag(ETIQUETA_PANEL_SESION_FILA + p.miembro.seudonimo)
                .semantics(mergeDescendants = true) { contentDescription = descripcion },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        p.orden?.let {
            Text(
                text = it.toString(),
                style = Ayuda.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = AmbarSobreCarbon,
            )
        }
        FlechaMiembro(p.miembro.color)
        Column(Modifier.weight(1f)) {
            Text(
                text = nombre,
                style = Ayuda.copy(fontWeight = if (p.esYo) FontWeight.Bold else FontWeight.Normal),
                color = TextoSobreCarbon,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (detalle.isNotEmpty()) {
                Text(text = detalle, style = Ayuda, color = TextoSecundarioSobreCarbon, maxLines = 2)
            }
        }
    }
}

@Composable
@Suppress("LongParameterList") // un participante, su estado de movimiento y los dos botones de orden
private fun FilaDeSesion(
    participante: ParticipanteSesion,
    reordenable: Boolean,
    puedeSubir: Boolean,
    puedeBajar: Boolean,
    onMover: (Int) -> Unit,
) {
    val p = participante
    val seudonimo = p.miembro.seudonimo
    val nombre = if (p.esYo) stringResource(R.string.comunidad_miembro_yo, seudonimo) else seudonimo
    val detalle = detalleDe(p)
    val sufijo = if (detalle.isEmpty()) "" else stringResource(R.string.sesion_fila_detalle, detalle)
    val descripcion =
        if (p.orden != null) {
            stringResource(R.string.sesion_fila_con_puesto, p.orden, nombre, sufijo)
        } else {
            stringResource(R.string.sesion_fila_sin_puesto, nombre, sufijo)
        }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = Medidas.zonaTactil),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        DatosDeParticipante(p, nombre, detalle, descripcion, Modifier.weight(1f))
        if (reordenable) {
            BotonMover(
                descripcion = stringResource(R.string.sesion_subir, p.miembro.seudonimo),
                etiqueta = ETIQUETA_PANEL_SESION_SUBIR + p.miembro.seudonimo,
                habilitado = puedeSubir,
                icono = Iconos.FlechaArriba,
            ) { onMover(-1) }
            BotonMover(
                descripcion = stringResource(R.string.sesion_bajar, p.miembro.seudonimo),
                etiqueta = ETIQUETA_PANEL_SESION_BAJAR + p.miembro.seudonimo,
                habilitado = puedeBajar,
                icono = Iconos.FlechaAbajo,
            ) { onMover(1) }
        }
    }
}

@Composable
private fun BotonMover(
    descripcion: String,
    etiqueta: String,
    habilitado: Boolean,
    icono: ImageVector,
    onClick: () -> Unit,
) {
    BotonIcono(
        descripcion = descripcion,
        onClick = onClick,
        modifier = Modifier.testTag(etiqueta),
        estado = EstadoBotonIcono(habilitado = habilitado),
    ) {
        Icon(icono, contentDescription = null, modifier = Modifier.size(ICONO_PANEL).clearAndSetSemantics {})
    }
}
