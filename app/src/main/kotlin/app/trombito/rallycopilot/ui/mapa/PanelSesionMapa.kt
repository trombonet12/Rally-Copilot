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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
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
import app.trombito.rallycopilot.ui.comunidad.AccionesRadio
import app.trombito.rallycopilot.ui.comunidad.ETIQUETA_RADIO_AVISO
import app.trombito.rallycopilot.ui.comunidad.FlechaMiembro
import app.trombito.rallycopilot.ui.comunidad.IconosComunidad
import app.trombito.rallycopilot.ui.comunidad.ParticipanteSesion
import app.trombito.rallycopilot.ui.comunidad.SalirJuntosUi
import app.trombito.rallycopilot.ui.comunidad.filaDeSesion
import app.trombito.rallycopilot.ui.comunidad.filaMovida
import app.trombito.rallycopilot.ui.comunidad.textoFalloRadio
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Radios
import app.trombito.rallycopilot.ui.theme.SobreMapa
import app.trombito.rallycopilot.ui.tramos.formatearDelta

const val ETIQUETA_PANEL_SESION = "mapa-sesion-panel"

/** El chip pequeño de la salida en la barrita de la hoja (grupo y número de coches). */
const val ETIQUETA_PANEL_SESION_CHIP = "mapa-sesion-chip"
const val ETIQUETA_PANEL_SESION_COCHES = "mapa-sesion-coches"
const val ETIQUETA_PANEL_SESION_AVISO = "mapa-sesion-aviso"
const val ETIQUETA_PANEL_SESION_SIN_CONEXION = "mapa-sesion-sin-conexion"
const val ETIQUETA_PANEL_SESION_ESPERANDO = "mapa-sesion-esperando"
const val ETIQUETA_PANEL_SESION_FALLO = "mapa-sesion-fallo"
const val ETIQUETA_PANEL_SESION_FILA = "mapa-sesion-fila-"
const val ETIQUETA_PANEL_SESION_SUBIR = "mapa-sesion-subir-"
const val ETIQUETA_PANEL_SESION_BAJAR = "mapa-sesion-bajar-"
const val ETIQUETA_PANEL_SESION_TERMINAR = "mapa-sesion-terminar"
const val ETIQUETA_PANEL_SESION_ORDEN_PARADO = "mapa-sesion-orden-parado"
const val ETIQUETA_PANEL_SESION_RUTA = "mapa-sesion-ruta"
const val ETIQUETA_PANEL_SESION_PIE = "mapa-sesion-pie"
const val ETIQUETA_PANEL_SESION_CEDER = "mapa-sesion-ceder"
const val ETIQUETA_PANEL_SESION_CEDER_PARADO = "mapa-sesion-ceder-parado"
const val ETIQUETA_PANEL_RADIO_FALLO = "mapa-radio-fallo"

private val ALTO_MAX_LISTA_VERTICAL = 96.dp
private val ALTO_MAX_LISTA_APAISADO = 96.dp
private val ANCHO_MAX_NOMBRE_GRUPO = 72.dp
private val ICONO_CHIP = 14.dp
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
 * La salida en vivo y todo lo que el mapa necesita de ella: la sesión con su radio y sus acciones (su chip va en la
 * barrita de la hoja y el resto en el desplegable del panel inferior, con las notas grandes y sin ellas) y el botón
 * «Salir juntos» del desplegable, que existe sin salida y con grupos creados. [fallo] es que la última orden de la
 * salida falló. Que el coche esté parado (para reordenar la fila o ceder el liderazgo) lo sabe [MapaScreen] por el
 * único «en marcha» de la pantalla.
 */
@Suppress("LongParameterList") // todo lo de la salida en un solo bloque, cada parte con su valor por defecto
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
 * Lo que la salida añade al desplegable del panel inferior ([DesplegableConduccion]), debajo de los botones de acción:
 * la lista de coches (con la ruta al final) se desplaza dentro de su alto máximo; «Ceder liderazgo» y terminar van
 * FIJOS al pie, siempre a la vista aunque haya muchos coches. [compacto] (apaisado) deja menos alto a la lista y pone
 * «Ceder liderazgo» y «Terminar» en la misma fila.
 */
@Composable
internal fun ContenidoDeSesion(
    activa: EstadoSesion.Activa,
    fila: List<ParticipanteSesion>,
    estado: EstadoDelCoche,
    acciones: AccionesPanelSesion,
    onTerminar: () -> Unit,
) {
    val alto = if (estado.compacto) ALTO_MAX_LISTA_APAISADO else ALTO_MAX_LISTA_VERTICAL
    val reordenable = fila.any { it.orden != null }
    Column(Modifier.heightIn(max = alto).verticalScroll(rememberScrollState())) {
        fila.forEach { p ->
            FilaDeSesion(
                participante = p,
                reordenable = reordenable && estado.parado,
                puedeSubir = filaMovida(fila, p.miembro.autor, -1) != null,
                puedeBajar = filaMovida(fila, p.miembro.autor, 1) != null,
                onMover = { delta -> filaMovida(fila, p.miembro.autor, delta)?.let(acciones.onReordenar) },
            )
        }
        if (reordenable && !estado.parado) {
            Text(
                text = stringResource(R.string.sesion_orden_parado),
                style = Ayuda,
                color = SobreMapa.textoSecundario,
                modifier = Modifier.testTag(ETIQUETA_PANEL_SESION_ORDEN_PARADO),
            )
        }
        LineaDeRuta(activa)
    }
    // Pie fijo: fuera del desplazable, con 2 coches o con 6 «Terminar» no se va de la vista.
    Column(Modifier.testTag(ETIQUETA_PANEL_SESION_PIE)) {
        val siguiente = siguienteDeLaFila(fila)?.takeIf { activa.soyLider }
        if (estado.compacto) {
            Row(
                Modifier.fillMaxWidth().padding(top = Espacio.xs),
                horizontalArrangement = Arrangement.spacedBy(Espacio.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                siguiente?.let { CederLiderazgo(it, estado.parado, acciones.onCeder, Modifier.weight(1f)) }
                BotonTerminar(onTerminar, Modifier.weight(1f))
            }
            if (siguiente != null && !estado.parado) AvisoCederParado()
        } else {
            siguiente?.let {
                CederLiderazgo(it, estado.parado, acciones.onCeder)
                if (!estado.parado) AvisoCederParado()
            }
            BotonTerminar(onTerminar, Modifier.padding(top = Espacio.xs))
        }
    }
}

/** Si el coche está parado o en marcha, y si la pantalla es la apaisada (compacta). */
internal class EstadoDelCoche(
    val parado: Boolean,
    val compacto: Boolean,
)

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
            tint = SobreMapa.acento,
            modifier = Modifier.size(ICONO_PANEL),
        )
        Text(text = texto, style = Ayuda, color = SobreMapa.textoSecundario)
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
    modifier: Modifier = Modifier,
) {
    val descripcion = stringResource(R.string.sesion_ceder_descripcion, siguiente.miembro.seudonimo)
    OutlinedButton(
        onClick = { onCeder(siguiente.miembro.autor) },
        enabled = parado,
        modifier =
            modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Medidas.zonaTactil)
                .testTag(ETIQUETA_PANEL_SESION_CEDER)
                .semantics { contentDescription = descripcion },
    ) {
        Icon(IconosComunidad.Grupo, contentDescription = null, modifier = Modifier.size(ICONO_PANEL))
        Text(
            text = stringResource(R.string.sesion_ceder),
            modifier = Modifier.padding(start = Espacio.s),
            color = if (parado) SobreMapa.texto else SobreMapa.textoSecundario,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AvisoCederParado() {
    Text(
        text = stringResource(R.string.sesion_ceder_parado),
        style = Ayuda,
        color = SobreMapa.textoSecundario,
        modifier = Modifier.testTag(ETIQUETA_PANEL_SESION_CEDER_PARADO),
    )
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
            color = SobreMapa.texto,
        )
    }
}

/**
 * Las líneas de estado de la salida, dentro de la tarjeta y encima de la línea: sin conexión (o «Esperando al grupo»
 * si estoy solo pero con relays conectados), el aviso de la fila («Líder parado», «Reagrupad», «Alguien sin señal»),
 * el fallo de la última orden y lo de la radio (quién habla y su último fallo). TalkBack las anuncia al aparecer o
 * cambiar.
 */
@Composable
internal fun EstadosDeSesion(
    activa: EstadoSesion.Activa,
    fallo: Boolean,
    radio: EstadoRadio,
) {
    if (activa.sinConexion) {
        LineaDeEstado(
            texto = stringResource(R.string.sesion_sin_conexion),
            color = MaterialTheme.colorScheme.tertiary,
            etiqueta = ETIQUETA_PANEL_SESION_SIN_CONEXION,
        )
    } else if (activa.coches.isEmpty()) {
        // Con relays conectados y nadie más en la salida: estar solo no es estar sin conexión.
        LineaDeEstado(
            texto = stringResource(R.string.sesion_esperando_grupo),
            color = SobreMapa.textoSecundario,
            etiqueta = ETIQUETA_PANEL_SESION_ESPERANDO,
        )
    }
    activa.aviso?.let {
        LineaDeEstado(texto = textoAviso(it), color = SobreMapa.acento, etiqueta = ETIQUETA_PANEL_SESION_AVISO)
    }
    if (fallo) {
        LineaDeEstado(
            texto = stringResource(R.string.sesion_fallo),
            color = MaterialTheme.colorScheme.tertiary,
            etiqueta = ETIQUETA_PANEL_SESION_FALLO,
        )
    }
    radio.hablando?.let { HablaEnLinea(it) }
    radio.fallo?.let {
        LineaDeEstado(
            texto = textoFalloRadio(it),
            color = MaterialTheme.colorScheme.tertiary,
            etiqueta = ETIQUETA_PANEL_RADIO_FALLO,
        )
    }
}

/** El altavoz tachado de la línea plegada: el copiloto está en silencio aunque el panel esté cerrado. */
@Composable
internal fun IconoSilencioEnLinea(modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(R.drawable.ic_modo_silencio),
        contentDescription = null,
        tint = SobreMapa.acento,
        modifier = modifier.size(ICONO_PANEL).testTag(ETIQUETA_DESPLEGABLE_SILENCIO).clearAndSetSemantics {},
    )
}

/**
 * El chip pequeño de la salida en la barrita de la hoja: icono y nombre del grupo en el color del líder, sobre un fondo
 * suave de ese color, y el número de coches. La descripción para TalkBack la lleva la barrita entera.
 */
@Composable
internal fun ChipDeSesion(
    activa: EstadoSesion.Activa,
    coches: Int,
    modifier: Modifier = Modifier,
) {
    val color = Color(activa.liderActual.color)
    Row(
        modifier =
            modifier
                .testTag(ETIQUETA_PANEL_SESION_CHIP)
                .background(color.copy(alpha = OPACIDAD_CHIP), Radios.formaPildora)
                .border(1.dp, color, Radios.formaPildora)
                .padding(horizontal = Espacio.s)
                .clearAndSetSemantics {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.xs),
    ) {
        Icon(
            imageVector = IconosComunidad.Grupo,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(ICONO_CHIP),
        )
        Text(
            text = activa.grupo.nombre,
            style = EtiquetaIcono,
            color = SobreMapa.texto,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = ANCHO_MAX_NOMBRE_GRUPO),
        )
        Text(
            text = coches.toString(),
            style = EtiquetaIcono,
            color = SobreMapa.texto,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.testTag(ETIQUETA_PANEL_SESION_COCHES),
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
            tint = SobreMapa.acento,
            modifier = Modifier.size(ICONO_PANEL),
        )
        Text(
            text = habla.miembro.seudonimo,
            style = Ayuda.copy(fontWeight = FontWeight.Bold),
            color = SobreMapa.texto,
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
                color = SobreMapa.acento,
            )
        }
        FlechaMiembro(p.miembro.color)
        Column(Modifier.weight(1f)) {
            Text(
                text = nombre,
                style = Ayuda.copy(fontWeight = if (p.esYo) FontWeight.Bold else FontWeight.Normal),
                color = SobreMapa.texto,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (detalle.isNotEmpty()) {
                Text(text = detalle, style = Ayuda, color = SobreMapa.textoSecundario, maxLines = 2)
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
