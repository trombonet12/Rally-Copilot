package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.LADO_TACTIL
import app.trombito.rallycopilot.ui.comun.PlacaCarretera
import app.trombito.rallycopilot.ui.comun.TamanoPlaca
import app.trombito.rallycopilot.ui.fuerzas.MedidorGEnVivo
import app.trombito.rallycopilot.ui.navegacion.BotonBuscarGuiando
import app.trombito.rallycopilot.ui.navegacion.BotonSalirMapa
import app.trombito.rallycopilot.ui.navegacion.BotonTerminar
import app.trombito.rallycopilot.ui.navegacion.guiado.PieGuiado
import app.trombito.rallycopilot.ui.navegacion.guiado.proximaParada
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.LocalColoresRally
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Radios
import app.trombito.rallycopilot.ui.tramos.CronoMiniEnPanel
import app.trombito.rallycopilot.ui.tramos.EscalaCronoMini
import kotlinx.coroutines.delay

/** La hoja de conducción (96-112 dp): ✕ a la izquierda, el centro de cada modo y la lupa a la derecha. */
const val ETIQUETA_HOJA = "panel"

/** Etiqueta de la lupa de la hoja en el modo libre, que lleva al campo «¿A dónde?». */
const val ETIQUETA_BUSCAR_DESTINO = "mapa-buscar-destino"

/** Etiqueta de los kilómetros recorridos del modo libre. */
const val ETIQUETA_KM_RECORRIDOS = "hoja-km-recorridos"

/** Etiqueta del «Trip a cero» que sustituye un momento a los km tras reiniciar el trip. */
const val ETIQUETA_TRIP_CONFIRMACION = "hoja-trip-confirmacion"

/** Etiqueta de la fila de la vía en la hoja (placa y nombre). */
const val ETIQUETA_VIA = "panel-via"

private const val MAX_PLACAS = 2

/** Lo que la hoja de conducción necesita pintar, agrupado. */
internal class DatosHoja(
    val estado: MapaUiState,
    val control: EstadoNavegacion,
    val crono: CronoEnCurso?,
    /** Tras el primer toque a la ✕ (con crono o grabación en marcha): espera el segundo; la ✕ se resalta en ámbar. */
    val cierreArmado: Boolean = false,
)

/** Lo que hace cada botón de la hoja. */
internal class AccionesHoja(
    val onSalir: () -> Unit,
    val onTerminar: () -> Unit,
    /** La lupa en modo libre: lleva al campo «¿A dónde?»; null (sin campo, en notas grandes) no la pinta. */
    val onBuscarDestino: (() -> Unit)?,
    /** La lupa guiando: abre la búsqueda sobre el mapa. */
    val onBuscarGuiando: () -> Unit,
    /** Mantener pulsado el trip del modo libre lo pone a cero; null (sin acción) no deja reiniciarlo desde aquí. */
    val onTripACero: (() -> Unit)? = null,
)

/**
 * La hoja de conducción que sube hasta arriba del todo de la pantalla: el [control] (abierta o plegada, silencio y
 * salida en vivo), el [estado] de su arrastre y los [extras] (acciones y salida) que descubre debajo de su fila.
 */
internal class HojaDesplegable(
    val control: ControlDesplegable,
    val estado: EstadoHoja,
    val extras: @Composable () -> Unit,
)

/** Los `ref` de OSM separados por «;», sin vacíos ni repetidos y como mucho [MAX_PLACAS]. */
internal fun refsDePlaca(ref: String?): List<String> =
    ref
        .orEmpty()
        .split(';')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .take(MAX_PLACAS)

/**
 * La hoja compacta de la conducción, anclada abajo. Libre: ✕ (cierra el mapa) · cronómetro grande ámbar (o «LISTO» y
 * el botón «SALIDA» de la salida manual) con, debajo, la carretera y los kilómetros recorridos · lupa. Guiado: ✕
 * (termina) · tiempo restante, kilómetros y hora de llegada con el cronómetro pequeño al lado · lupa. Sin señal de
 * GPS el cronómetro lleva un icono de pausa. Con tramo conocido el cronómetro grande va arriba (HUD): aquí no se
 * repite. Con [desplegable] la hoja es arrastrable: su borde de arriba sube con el dedo hasta casi arriba del todo de
 * la pantalla y descubre debajo de su fila las acciones y la salida en vivo.
 */
@Composable
internal fun HojaConduccion(
    datos: DatosHoja,
    acciones: AccionesHoja,
    modifier: Modifier = Modifier,
    reloj: () -> Long = System::currentTimeMillis,
    desplegable: HojaDesplegable? = null,
) {
    val fila: @Composable () -> Unit = { FilaDeLaHoja(datos, acciones, reloj) }
    Surface(
        modifier = modifier.testTag(ETIQUETA_HOJA).fillMaxWidth(),
        shape = Radios.formaHoja,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        if (desplegable == null) {
            Column(
                modifier =
                    Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = Espacio.l)
                        .padding(bottom = Espacio.s),
            ) {
                Spacer(Modifier.height(MARGEN_SUPERIOR_HOJA))
                fila()
            }
        } else {
            CuerpoSubible(desplegable, fila)
        }
    }
}

/**
 * La hoja que sube: la barrita (con sus avisos) y la fila del panel arriba y, debajo, lo que descubre al subir. Los
 * extras solo se pintan con la hoja desplegada o subiendo.
 */
@Composable
private fun CuerpoSubible(
    desplegable: HojaDesplegable,
    fila: @Composable () -> Unit,
) {
    val control = desplegable.control
    val estado = desplegable.estado
    val mostrar = control.abierto || estado.subida
    HojaElastica(
        estado = estado,
        onAbrir = control.onAbrir,
        cabecera = {
            Column(Modifier.padding(horizontal = Espacio.l)) {
                AsaDesplegable(control, Modifier.padding(top = Espacio.xs))
                AvisosDeSesionEnHoja(control)
                fila()
            }
        },
        extras =
            if (mostrar) {
                { Column(Modifier.padding(horizontal = Espacio.l)) { desplegable.extras() } }
            } else {
                null
            },
    )
}

/** La fila del panel: ✕ a la izquierda, el centro de cada modo y la lupa a la derecha. */
@Composable
private fun FilaDeLaHoja(
    datos: DatosHoja,
    acciones: AccionesHoja,
    reloj: () -> Long,
) {
    val guiando = datos.control as? EstadoNavegacion.Guiando
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = ALTO_FILA_HOJA),
        horizontalArrangement = Arrangement.spacedBy(Espacio.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (guiando != null) {
            BotonTerminar(acciones.onTerminar, armado = datos.cierreArmado)
        } else {
            BotonSalirMapa(acciones.onSalir, armado = datos.cierreArmado)
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
            if (guiando != null) {
                CentroGuiado(guiando, datos, reloj)
            } else {
                CentroLibre(datos, reloj, acciones.onTripACero)
            }
        }
        if (guiando != null) {
            BotonBuscarGuiando(acciones.onBuscarGuiando)
        } else if (acciones.onBuscarDestino != null) {
            BotonBuscarGuiando(
                onClick = acciones.onBuscarDestino,
                etiqueta = ETIQUETA_BUSCAR_DESTINO,
                descripcion = R.string.mapa_buscar_destino,
            )
        } else {
            Spacer(Modifier.size(LADO_TACTIL))
        }
    }
}

private val ALTO_FILA_HOJA = 72.dp

/** El hueco de arriba para el asa del desplegable (4 + 16 dp), con o sin ella: el contenido de la hoja no se mueve. */
private val MARGEN_SUPERIOR_HOJA = Espacio.xs + ALTO_ASA

/** Cronómetro (o LISTO / SALIDA) y, debajo, la carretera y los kilómetros recorridos. */
@Composable
private fun CentroLibre(
    datos: DatosHoja,
    reloj: () -> Long,
    onTripACero: (() -> Unit)?,
) {
    val libre = datos.control as? EstadoNavegacion.Libre
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Cronometro(datos, EscalaCronoMini.GRANDE, reloj)
        Row(horizontalArrangement = Arrangement.spacedBy(Espacio.m), verticalAlignment = Alignment.CenterVertically) {
            // La vía cede ancho (con puntos suspensivos) para que los kilómetros se lean siempre enteros.
            FilaVia(datos.estado, Modifier.weight(1f, fill = false))
            libre?.let { KmTrip(it, onTripACero) }
        }
    }
}

/**
 * El trip de la hoja, como el de un roadbook: los km desde el último reinicio (no el total de la conducción, que se
 * guarda aparte). Mantenerlo pulsado (o la acción de accesibilidad, o la voz) lo pone a cero: háptico y, durante
 * [CONFIRMACION_TRIP_MS], «Trip a cero» en su lugar. Sin [onTripACero] no se puede reiniciar desde aquí.
 */
@Composable
private fun KmTrip(
    libre: EstadoNavegacion.Libre,
    onTripACero: (() -> Unit)?,
) {
    val km = FormatoEs.kilometrosDesdeMetros(libre.tripM)
    val haptico = LocalHapticFeedback.current
    var avisos by remember(libre.desdeMs) { mutableIntStateOf(0) }
    var confirmando by remember(libre.desdeMs) { mutableStateOf(false) }
    var anteriorM by remember(libre.desdeMs) { mutableDoubleStateOf(libre.tripM) }
    // Un trip que baja es un reinicio, venga de la pulsación o de la voz: se confirma igual.
    LaunchedEffect(libre.tripM) {
        if (libre.tripM < anteriorM) avisos++
        anteriorM = libre.tripM
    }
    LaunchedEffect(avisos) {
        if (avisos > 0) {
            confirmando = true
            delay(CONFIRMACION_TRIP_MS)
            confirmando = false
        }
    }
    val reiniciar: () -> Unit = {
        haptico.performHapticFeedback(HapticFeedbackType.LongPress)
        onTripACero?.invoke()
        avisos++
    }
    val aviso = stringResource(R.string.hoja_trip_a_cero)
    val descripcion = if (confirmando) aviso else stringResource(R.string.hoja_km_recorridos, km)
    val etiquetaAccion = stringResource(R.string.hoja_trip_accion)
    Text(
        text = if (confirmando) aviso else km,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = if (confirmando) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        softWrap = false,
        modifier =
            Modifier
                .testTag(if (confirmando) ETIQUETA_TRIP_CONFIRMACION else ETIQUETA_KM_RECORRIDOS)
                // Objetivo táctil de 48 dp (el texto mide ~20 dp): la pulsación larga cubre todo el alto.
                .heightIn(min = Medidas.zonaTactil)
                .then(
                    if (onTripACero != null) {
                        Modifier.pointerInput(onTripACero) { detectTapGestures(onLongPress = { reiniciar() }) }
                    } else {
                        Modifier
                    },
                ).wrapContentHeight(Alignment.CenterVertically)
                .padding(horizontal = Espacio.s)
                .semantics {
                    contentDescription = descripcion
                    if (confirmando) liveRegion = LiveRegionMode.Polite
                    if (onTripACero != null) {
                        customActions =
                            listOf(
                                CustomAccessibilityAction(etiquetaAccion) {
                                    reiniciar()
                                    true
                                },
                            )
                    }
                },
    )
}

private const val CONFIRMACION_TRIP_MS = 1_500L

/** El tiempo restante, kilómetros y llegada; el cronómetro pequeño a su lado. */
@Composable
private fun CentroGuiado(
    guiando: EstadoNavegacion.Guiando,
    datos: DatosHoja,
    reloj: () -> Long,
) {
    val progreso = guiando.progreso
    val adelanta = (datos.crono?.deltaMs ?: 0L) < 0L
    Row(horizontalArrangement = Arrangement.spacedBy(Espacio.m), verticalAlignment = Alignment.CenterVertically) {
        if (progreso != null) {
            PieGuiado(progreso, proxima = proximaParada(guiando, progreso), adelanta = adelanta)
        }
        Cronometro(datos, EscalaCronoMini.COMPACTO, reloj)
    }
}

/**
 * El cronómetro con el icono de pausa si se perdió el GPS y, al lado, el medidor G; con HUD arriba no se repite. El
 * medidor solo se pinta si tras las cifras queda su ancho: si no cabe, se esconde él, nunca los datos.
 */
@Composable
private fun Cronometro(
    datos: DatosHoja,
    escala: EscalaCronoMini,
    reloj: () -> Long,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(Espacio.xs), verticalAlignment = Alignment.CenterVertically) {
            CronoMiniEnPanel(datos.crono, reloj = reloj, escala = escala)
            if (datos.estado.sinSenalGps && datos.crono != null) {
                Icon(
                    imageVector = Iconos.Pausa,
                    contentDescription = stringResource(R.string.hoja_crono_en_pausa),
                    tint = LocalColoresRally.current.aviso,
                    modifier = Modifier.size(if (escala == EscalaCronoMini.GRANDE) 28.dp else 20.dp),
                )
            }
        }
        // Junto al cronómetro: solo conduciendo, con la fuerza G de ahora y solo si cabe tras las cifras.
        MedidorGEnVivo(Modifier.soloSiCabe(Espacio.s))
    }
}

/** Mide el contenido con [separacion] a la izquierda solo si cabe en el ancho que sobra; si no, no ocupa nada. */
private fun Modifier.soloSiCabe(separacion: Dp): Modifier =
    layout { medible, restricciones ->
        val hueco = separacion.roundToPx()
        val ancho = medible.maxIntrinsicWidth(restricciones.maxHeight)
        if (!restricciones.hasBoundedWidth || ancho + hueco > restricciones.maxWidth) {
            layout(0, 0) {}
        } else {
            val colocable = medible.measure(restricciones.copy(maxWidth = restricciones.maxWidth - hueco))
            layout(colocable.width + hueco, colocable.height) { colocable.placeRelative(hueco, 0) }
        }
    }

/**
 * La placa (28 dp) de la vía en la que se va, o su nombre si no tiene `ref`. Solo con la vía que coincide con el
 * camino al que se ajustó la posición ([MapaUiState.viaDelPanel]): si no, no se enseña nada antes que una placa falsa.
 */
@Composable
private fun FilaVia(
    estado: MapaUiState,
    modifier: Modifier = Modifier,
) {
    val via = estado.viaDelPanel
    val refs = refsDePlaca(via?.ref)
    val nombre = via?.nombre?.trim()?.takeIf { it.isNotEmpty() }
    if (refs.isEmpty() && nombre == null) return
    Row(
        modifier = modifier.testTag(ETIQUETA_VIA),
        horizontalArrangement = Arrangement.spacedBy(Espacio.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        refs.forEach { PlacaCarretera(it, tamano = TamanoPlaca.PEQUENA) }
        if (refs.isEmpty() && nombre != null) {
            Text(
                text = nombre,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
