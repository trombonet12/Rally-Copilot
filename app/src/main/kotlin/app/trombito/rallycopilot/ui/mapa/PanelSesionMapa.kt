@file:Suppress("TooManyFunctions") // el panel de la salida agrupa su línea, lista, filas y líneas de estado

package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.pluralStringResource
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
import app.trombito.rallycopilot.domain.comunidad.HablaPorRadio
import app.trombito.rallycopilot.ui.comun.BotonIcono
import app.trombito.rallycopilot.ui.comun.EstadoBotonIcono
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.VarianteTarjeta
import app.trombito.rallycopilot.ui.comunidad.AccionesRadio
import app.trombito.rallycopilot.ui.comunidad.BotonRadio
import app.trombito.rallycopilot.ui.comunidad.DialogoTerminarSesion
import app.trombito.rallycopilot.ui.comunidad.ETIQUETA_RADIO_AVISO
import app.trombito.rallycopilot.ui.comunidad.FlechaMiembro
import app.trombito.rallycopilot.ui.comunidad.IconosComunidad
import app.trombito.rallycopilot.ui.comunidad.ParticipanteSesion
import app.trombito.rallycopilot.ui.comunidad.SalirJuntosUi
import app.trombito.rallycopilot.ui.comunidad.filaDeSesion
import app.trombito.rallycopilot.ui.comunidad.filaMovida
import app.trombito.rallycopilot.ui.comunidad.textoFalloRadio
import app.trombito.rallycopilot.ui.theme.AmbarSobreCarbon
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Radios
import app.trombito.rallycopilot.ui.theme.RojoAcento
import app.trombito.rallycopilot.ui.theme.TextoSecundarioSobreCarbon
import app.trombito.rallycopilot.ui.theme.TextoSobreCarbon
import app.trombito.rallycopilot.ui.tramos.formatearDelta

const val ETIQUETA_PANEL_SESION = "mapa-sesion-panel"

/** La línea mínima del panel plegado (chip del grupo y número de coches); al tocarla se despliega. */
const val ETIQUETA_PANEL_SESION_CABECERA = "mapa-sesion-cabecera"
const val ETIQUETA_PANEL_SESION_CHIP = "mapa-sesion-chip"
const val ETIQUETA_PANEL_SESION_COCHES = "mapa-sesion-coches"
const val ETIQUETA_PANEL_SESION_AVISO = "mapa-sesion-aviso"
const val ETIQUETA_PANEL_SESION_SIN_CONEXION = "mapa-sesion-sin-conexion"
const val ETIQUETA_PANEL_SESION_FALLO = "mapa-sesion-fallo"
const val ETIQUETA_PANEL_SESION_FILA = "mapa-sesion-fila-"
const val ETIQUETA_PANEL_SESION_SUBIR = "mapa-sesion-subir-"
const val ETIQUETA_PANEL_SESION_BAJAR = "mapa-sesion-bajar-"
const val ETIQUETA_PANEL_SESION_TERMINAR = "mapa-sesion-terminar"
const val ETIQUETA_PANEL_SESION_ORDEN_PARADO = "mapa-sesion-orden-parado"
const val ETIQUETA_PANEL_SESION_RUTA = "mapa-sesion-ruta"
const val ETIQUETA_PANEL_SESION_CEDER = "mapa-sesion-ceder"
const val ETIQUETA_PANEL_SESION_CEDER_PARADO = "mapa-sesion-ceder-parado"
const val ETIQUETA_PANEL_RADIO_FALLO = "mapa-radio-fallo"

private val ALTO_MAX_LISTA_VERTICAL = 168.dp
private val ALTO_MAX_LISTA_APAISADO = 120.dp
private val ANCHO_MAX_NOMBRE_GRUPO = 116.dp
private val ICONO_PANEL = 18.dp
private const val OPACIDAD_CHIP = 0.18f

/** Callbacks del panel de la salida. */
class AccionesPanelSesion(
    val onTerminar: () -> Unit = {},
    val onReordenar: (List<String>) -> Unit = {},
    /** «Ceder liderazgo» al coche de [autor] (el siguiente de la fila): solo parado y solo el líder. */
    val onCeder: (autor: String) -> Unit = {},
)

/** Callbacks del botón «Salir juntos» del mapa: [onSalir] con el id del grupo elegido (el último, de un toque). */
class AccionesSalirJuntos(
    val onSalir: (grupoId: String) -> Unit = {},
    val onFalloVisto: () -> Unit = {},
)

/**
 * La salida en vivo y todo lo que el mapa necesita de ella: la sesión con su radio y sus acciones (el panel inferior
 * desplegable, que existe con las notas grandes y sin ellas) y el botón «Salir juntos» de la columna, que existe sin
 * salida y con grupos creados. [fallo] es que la última orden de la salida falló. Que el coche esté parado (para
 * reordenar la fila o ceder el liderazgo) lo sabe [MapaScreen] por el único «en marcha» de la pantalla.
 */
class SesionEnMapa(
    val activa: EstadoSesion.Activa? = null,
    val radio: EstadoRadio = EstadoRadio(),
    val accionesRadio: AccionesRadio = AccionesRadio(),
    val acciones: AccionesPanelSesion = AccionesPanelSesion(),
    val fallo: Boolean = false,
    val salirJuntos: SalirJuntosUi = SalirJuntosUi(),
    val accionesSalirJuntos: AccionesSalirJuntos = AccionesSalirJuntos(),
)

/**
 * Antes era la pastilla «Compartiendo posición con…» sobre el roadbook; ahora la salida vive en el panel inferior
 * desplegable ([PanelSesion], en la zona de abajo de todo el mapa). Se queda vacía hasta que el modo de notas grandes
 * deje de llamarla.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
internal fun SesionCompacta(
    sesion: SesionEnMapa,
    modifier: Modifier = Modifier,
) = Unit

/**
 * El panel de la salida, abajo del mapa (en vertical sobre la píldora de velocidad y a la izquierda de los botones; en
 * apaisado junto a la hoja): plegado es una línea mínima con el chip de color del
 * grupo (el del líder) y «3 coches»; con avisos (líder parado, reagrupad, sin conexión, quién habla) sube encima de la
 * línea. Desplegado (se toca la línea) lista a los participantes con su color e intervalo y quién es el líder, la ruta,
 * «Ceder liderazgo» (solo el líder y solo parado), la radio y terminar. Nunca flota en medio del mapa. [compacto]
 * (apaisado) deja menos alto a la lista, que se desliza.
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
    compacto: Boolean = false,
) {
    var abierto by rememberSaveable { mutableStateOf(false) }
    var confirmando by rememberSaveable { mutableStateOf(false) }
    // El líder de ahora (no quien convocó) es quien lleva el distintivo en la fila.
    val fila =
        remember(activa) {
            filaDeSesion(activa).map { it.copy(esLider = it.miembro.autor == activa.liderActual.autor) }
        }
    TarjetaWrc(
        modifier = modifier.fillMaxWidth().testTag(ETIQUETA_PANEL_SESION),
        variante = VarianteTarjeta.MAPA,
        relleno = Espacio.s,
        acentoRojo = activa.aviso != null,
    ) {
        EstadosDeSesion(activa, fallo, radio)
        Linea(activa, fila.size, abierto) { abierto = !abierto }
        if (abierto) {
            Desplegado(
                activa = activa,
                fila = fila,
                datos = DatosDesplegado(parado, compacto, radio, accionesRadio),
                acciones = acciones,
                onTerminar = { confirmando = true },
            )
        }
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

/** Lo que cambia con el estado del coche y la pantalla en el desplegable. */
private class DatosDesplegado(
    val parado: Boolean,
    val compacto: Boolean,
    val radio: EstadoRadio,
    val accionesRadio: AccionesRadio,
)

/** Lo desplegado: participantes, ruta, ceder liderazgo, radio y terminar. */
@Composable
private fun Desplegado(
    activa: EstadoSesion.Activa,
    fila: List<ParticipanteSesion>,
    datos: DatosDesplegado,
    acciones: AccionesPanelSesion,
    onTerminar: () -> Unit,
) {
    val alto = if (datos.compacto) ALTO_MAX_LISTA_APAISADO else ALTO_MAX_LISTA_VERTICAL
    val reordenable = fila.any { it.orden != null }
    Column(Modifier.heightIn(max = alto).verticalScroll(rememberScrollState())) {
        fila.forEach { p ->
            FilaDeSesion(
                participante = p,
                reordenable = reordenable && datos.parado,
                puedeSubir = filaMovida(fila, p.miembro.autor, -1) != null,
                puedeBajar = filaMovida(fila, p.miembro.autor, 1) != null,
                onMover = { delta -> filaMovida(fila, p.miembro.autor, delta)?.let(acciones.onReordenar) },
            )
        }
        if (reordenable && !datos.parado) {
            Text(
                text = stringResource(R.string.sesion_orden_parado),
                style = Ayuda,
                color = TextoSecundarioSobreCarbon,
                modifier = Modifier.testTag(ETIQUETA_PANEL_SESION_ORDEN_PARADO),
            )
        }
        LineaDeRuta(activa)
        siguienteDeLaFila(fila)?.takeIf { activa.soyLider }?.let { CederLiderazgo(it, datos.parado, acciones.onCeder) }
        Row(
            Modifier.fillMaxWidth().padding(top = Espacio.xs),
            horizontalArrangement = Arrangement.spacedBy(Espacio.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BotonTerminar(onTerminar, Modifier.weight(1f))
            if (datos.radio.disponible) BotonRadio(datos.radio, datos.accionesRadio)
        }
    }
}

/** Qué ruta lleva la salida: la del líder (que se sigue) o ninguna. */
@Composable
private fun LineaDeRuta(activa: EstadoSesion.Activa) {
    val texto =
        when {
            activa.rutaPolyline == null -> stringResource(R.string.sesion_sin_ruta)
            activa.soyLider -> stringResource(R.string.sesion_lider_eres)
            else -> stringResource(R.string.sesion_ruta_lider)
        }
    Row(
        Modifier.fillMaxWidth().heightIn(min = Medidas.zonaTactil).testTag(ETIQUETA_PANEL_SESION_RUTA),
        horizontalArrangement = Arrangement.spacedBy(Espacio.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Iconos.Direcciones,
            contentDescription = null,
            tint = AmbarSobreCarbon,
            modifier = Modifier.size(ICONO_PANEL),
        )
        Text(text = texto, style = Ayuda, color = TextoSecundarioSobreCarbon)
    }
}

/** El coche que va justo detrás de mí en la fila (o, sin fila, el primero de los demás): a él se cede el liderazgo. */
private fun siguienteDeLaFila(fila: List<ParticipanteSesion>): ParticipanteSesion? {
    val yo = fila.indexOfFirst { it.esYo }
    return fila.getOrNull(yo + 1) ?: fila.firstOrNull { !it.esYo }
}

/** «Ceder liderazgo» al [siguiente]: solo parado (en marcha el botón no se puede pulsar y se explica por qué). */
@Composable
private fun CederLiderazgo(
    siguiente: ParticipanteSesion,
    parado: Boolean,
    onCeder: (autor: String) -> Unit,
) {
    val descripcion = stringResource(R.string.sesion_ceder_descripcion, siguiente.miembro.seudonimo)
    OutlinedButton(
        onClick = { onCeder(siguiente.miembro.autor) },
        enabled = parado,
        modifier =
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Medidas.zonaTactil)
                .testTag(ETIQUETA_PANEL_SESION_CEDER)
                .semantics { contentDescription = descripcion },
    ) {
        Icon(IconosComunidad.Grupo, contentDescription = null, modifier = Modifier.size(ICONO_PANEL))
        Text(
            text = stringResource(R.string.sesion_ceder),
            modifier = Modifier.padding(start = Espacio.s),
            color = if (parado) TextoSobreCarbon else TextoSecundarioSobreCarbon,
        )
    }
    if (!parado) {
        Text(
            text = stringResource(R.string.sesion_ceder_parado),
            style = Ayuda,
            color = TextoSecundarioSobreCarbon,
            modifier = Modifier.testTag(ETIQUETA_PANEL_SESION_CEDER_PARADO),
        )
    }
}

@Composable
private fun BotonTerminar(
    onTerminar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onTerminar,
        modifier =
            modifier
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

/**
 * Las líneas de estado de la salida, dentro de la tarjeta y encima de la línea: sin conexión, el aviso de la fila
 * («Líder parado», «Reagrupad», «Alguien sin señal»), el fallo de la última orden y lo de la radio (quién habla y su
 * último fallo). TalkBack las anuncia al aparecer o cambiar.
 */
@Composable
private fun EstadosDeSesion(
    activa: EstadoSesion.Activa,
    fallo: Boolean,
    radio: EstadoRadio,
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
    radio.hablando?.let { HablaEnLinea(it) }
    radio.fallo?.let {
        LineaDeEstado(texto = textoFalloRadio(it), color = RojoAcento, etiqueta = ETIQUETA_PANEL_RADIO_FALLO)
    }
}

/**
 * La línea mínima del panel plegado: el chip de color del grupo (el color del líder, con el nombre del grupo), el
 * número de coches y la flecha de desplegar. Toda ella es el botón de abrir y cerrar, de 48 dp de alto.
 */
@Composable
private fun Linea(
    activa: EstadoSesion.Activa,
    coches: Int,
    abierto: Boolean,
    onAlternar: () -> Unit,
) {
    val numero = pluralStringResource(R.plurals.sesion_coches, coches, coches)
    val texto = stringResource(R.string.sesion_linea_descripcion, activa.grupo.nombre, numero)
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
        ChipDelGrupo(activa)
        Text(
            text = numero,
            style = Ayuda.copy(fontWeight = FontWeight.SemiBold),
            color = TextoSobreCarbon,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.weight(1f).testTag(ETIQUETA_PANEL_SESION_COCHES),
        )
        Icon(
            imageVector = if (abierto) Iconos.ExpandirMenos else Iconos.ExpandirMas,
            contentDescription = null,
            tint = TextoSecundarioSobreCarbon,
            modifier = Modifier.size(ICONO_PANEL),
        )
    }
}

/** El chip del grupo: icono y nombre en el color del líder, sobre un fondo suave de ese color. */
@Composable
private fun ChipDelGrupo(activa: EstadoSesion.Activa) {
    val color = Color(activa.liderActual.color)
    Row(
        modifier =
            Modifier
                .widthIn(max = ANCHO_MAX_NOMBRE_GRUPO + 36.dp)
                .testTag(ETIQUETA_PANEL_SESION_CHIP)
                .background(color.copy(alpha = OPACIDAD_CHIP), Radios.formaPildora)
                .border(1.5.dp, color, Radios.formaPildora)
                .padding(horizontal = Espacio.s, vertical = Espacio.xs)
                .clearAndSetSemantics {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.xs),
    ) {
        Icon(
            imageVector = IconosComunidad.Grupo,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(ICONO_PANEL),
        )
        Text(
            text = activa.grupo.nombre,
            style = Ayuda.copy(fontWeight = FontWeight.Bold),
            color = TextoSobreCarbon,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = ANCHO_MAX_NOMBRE_GRUPO),
        )
    }
}

/** Quién habla por la radio mientras suena su nota, dentro de la tarjeta: la flecha de su color y su nombre. */
@Composable
private fun HablaEnLinea(habla: HablaPorRadio) {
    val texto = stringResource(R.string.radio_habla, habla.miembro.seudonimo)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Medidas.zonaTactil / 2)
                .testTag(ETIQUETA_RADIO_AVISO)
                .semantics {
                    contentDescription = texto
                    liveRegion = LiveRegionMode.Polite
                },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        FlechaMiembro(habla.miembro.color)
        Icon(
            imageVector = Iconos.Microfono,
            contentDescription = null,
            tint = AmbarSobreCarbon,
            modifier = Modifier.size(ICONO_PANEL),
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

/** Línea de estado dentro de la tarjeta (con el color de aviso): TalkBack la anuncia al aparecer o cambiar. */
@Composable
private fun LineaDeEstado(
    texto: String,
    color: Color,
    etiqueta: String,
) {
    Text(
        text = texto,
        style = Ayuda.copy(fontWeight = FontWeight.Bold),
        color = color,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = Espacio.xs)
                .testTag(etiqueta)
                .semantics { liveRegion = LiveRegionMode.Polite },
    )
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
