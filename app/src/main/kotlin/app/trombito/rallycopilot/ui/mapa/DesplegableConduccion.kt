package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.comun.ConBotonesEnPanel
import app.trombito.rallycopilot.ui.comun.ConLadoBotonMapa
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.VarianteTarjeta
import app.trombito.rallycopilot.ui.comunidad.BotonRadio
import app.trombito.rallycopilot.ui.comunidad.DialogoTerminarSesion
import app.trombito.rallycopilot.ui.comunidad.filaDeSesion
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Radios

/** El desplegable cuando no hay salida en vivo (con ella la tarjeta es [ETIQUETA_PANEL_SESION]). */
const val ETIQUETA_DESPLEGABLE = "mapa-desplegable"

/** La fila o rejilla de botones de acción del desplegable. */
const val ETIQUETA_DESPLEGABLE_ACCIONES = "mapa-desplegable-acciones"

/** El altavoz tachado que recuerda el silencio con el desplegable plegado. */
const val ETIQUETA_DESPLEGABLE_SILENCIO = "mapa-desplegable-silencio"

/** La barrita de arriba de la hoja de conducción: es el asa del desplegable. */
const val ETIQUETA_DESPLEGABLE_ASA = "mapa-desplegable-asa"

/** El fondo transparente que cierra el desplegable al tocar el mapa. */
const val ETIQUETA_DESPLEGABLE_FONDO = "mapa-desplegable-fondo"

private val UMBRAL_DESLIZAR = 24.dp
internal val ALTO_ASA = 16.dp
private val ALTO_ASA_CON_SALIDA = 24.dp
private const val OPACIDAD_ASA = 0.5f
private const val MAX_POR_FILA = 4

/**
 * Cómo está el desplegable del panel inferior: [abierto] (lo abre arrastrar hacia arriba la hoja de conducción o tocar
 * su asa; lo cierra arrastrar hacia abajo o tocar el mapa), si el copiloto está [silenciado] (la barrita de la hoja lo
 * recuerda con un icono), la [sesion] en vivo (su chip va en la barrita y sus avisos bajo ella) y [onAbrir] para
 * cambiarlo.
 */
internal class ControlDesplegable(
    val abierto: Boolean = false,
    val silenciado: Boolean = false,
    val sesion: SesionEnMapa = SesionEnMapa(),
    val onAbrir: (Boolean) -> Unit = {},
) {
    /** El mismo control con otro valor de [abierto]. */
    fun conAbierto(abierto: Boolean) = ControlDesplegable(abierto, silenciado, sesion, onAbrir)
}

/**
 * Arrastrar hacia arriba abre y hacia abajo cierra (más de 24 dp). Solo mira lo que sus hijos no consumen: la lista de
 * coches y los botones siguen funcionando.
 */
internal fun Modifier.deslizarDesplegable(
    abierto: Boolean,
    onAbrir: (Boolean) -> Unit,
): Modifier =
    pointerInput(abierto) {
        val umbral = UMBRAL_DESLIZAR.toPx()
        var total = 0f
        detectVerticalDragGestures(
            onDragStart = { total = 0f },
            onDragEnd = {
                if (!abierto && total < -umbral) onAbrir(true)
                if (abierto && total > umbral) onAbrir(false)
            },
            onVerticalDrag = { _, dy -> total += dy },
        )
    }

/**
 * La barrita de arriba de la hoja de conducción: el asa del desplegable. Un toque (o la acción de accesibilidad) lo
 * abre y lo cierra. Con una salida en vivo lleva a la izquierda un chip pequeño con el grupo y los coches, y con el
 * copiloto en silencio el altavoz tachado a la derecha.
 */
@Composable
internal fun AsaDesplegable(
    control: ControlDesplegable,
    modifier: Modifier = Modifier,
) {
    val activa = control.sesion.activa
    val coches = activa?.let { filaDeSesion(it).size } ?: 0
    val numero = pluralStringResource(R.plurals.sesion_coches, coches, coches)
    val descripcion =
        when {
            activa != null -> stringResource(R.string.sesion_linea_descripcion, activa.grupo.nombre, numero)
            control.silenciado -> stringResource(R.string.desplegable_descripcion_silencio)
            else -> stringResource(R.string.desplegable_descripcion)
        }
    val textoEstado =
        when {
            activa != null && control.abierto -> R.string.sesion_panel_abierto
            activa != null -> R.string.sesion_panel_cerrado
            control.abierto -> R.string.desplegable_abierto
            else -> R.string.desplegable_cerrado
        }
    val estado = stringResource(textoEstado)
    val accion = stringResource(R.string.desplegable_accion)
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(if (activa != null) ALTO_ASA_CON_SALIDA else ALTO_ASA)
                .testTag(ETIQUETA_DESPLEGABLE_ASA)
                .clickable(onClickLabel = accion, role = Role.Button) { control.onAbrir(!control.abierto) }
                .semantics(mergeDescendants = true) {
                    contentDescription = descripcion
                    stateDescription = estado
                },
        contentAlignment = Alignment.Center,
    ) {
        if (activa != null) ChipDeSesion(activa, coches, Modifier.align(Alignment.CenterStart))
        Box(
            Modifier
                .size(Medidas.asaAncho, Medidas.asaAlto)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = OPACIDAD_ASA), Radios.formaPildora),
        )
        if (control.silenciado) IconoSilencioEnLinea(Modifier.align(Alignment.CenterEnd))
    }
}

/** Los avisos de la salida (líder parado, reagrupad, sin conexión, quién habla) bajo la barrita de la hoja. */
@Composable
internal fun AvisosDeSesionEnHoja(control: ControlDesplegable) {
    val activa = control.sesion.activa ?: return
    EstadosDeSesion(activa, control.sesion.fallo, control.sesion.radio)
}

/**
 * El desplegable del panel inferior de conducción, encima de la píldora de velocidad y a la izquierda de los botones.
 * Plegado no existe: la hoja de conducción es su asa y la salida en vivo es solo un chip en su barrita. Desplegado:
 * arriba una fila o rejilla de botones de acción con icono y etiqueta (silencio, micrófono, notas, «Salir juntos» y,
 * con la salida, la radio) y debajo la información de la salida: lista desplazable de coches y pie fijo con «Ceder
 * liderazgo» y «Terminar». [compacto] (apaisado) pone los botones en una sola fila y deja menos alto a la lista.
 */
@Composable
internal fun DesplegableConduccion(
    botones: BotonesMapa,
    control: ControlDesplegable,
    parado: Boolean,
    compacto: Boolean,
    modifier: Modifier = Modifier,
) {
    val sesion = control.sesion
    val activa = sesion.activa
    if (!control.abierto || (activa == null && botones.acciones.isEmpty())) return
    var confirmando by rememberSaveable { mutableStateOf(false) }
    val fila = remember(activa) { activa?.let { filaDeSesion(it) }.orEmpty() }
    val radio: List<@Composable () -> Unit> =
        if (activa != null && sesion.radio.disponible) {
            listOf { BotonRadio(sesion.radio, sesion.accionesRadio) }
        } else {
            emptyList()
        }
    TarjetaWrc(
        modifier =
            modifier
                .fillMaxWidth()
                .testTag(if (activa != null) ETIQUETA_PANEL_SESION else ETIQUETA_DESPLEGABLE)
                .deslizarDesplegable(true, control.onAbrir),
        variante = VarianteTarjeta.MAPA,
        relleno = Espacio.s,
        acentoRojo = activa?.aviso != null,
    ) {
        RejillaDeAcciones(botones.acciones + radio, compacto)
        if (activa != null) {
            ContenidoDeSesion(activa, fila, EstadoDelCoche(parado, compacto), sesion.acciones) { confirmando = true }
        }
    }
    if (confirmando && activa != null) {
        DialogoTerminarSesion(
            onConfirmar = {
                confirmando = false
                sesion.acciones.onTerminar()
            },
            onCancelar = { confirmando = false },
        )
    }
}

/** Botones por fila: hasta 4 en vertical (con más, repartidos en dos filas) y una sola fila en apaisado. */
internal fun botonesPorFila(
    total: Int,
    compacto: Boolean,
): Int =
    when {
        total <= 1 || compacto -> total.coerceAtLeast(1)
        total <= MAX_POR_FILA -> total
        else -> (total + 1) / 2
    }

/**
 * Los botones de acción en filas de celdas iguales: cada uno con su icono de 48 dp y su etiqueta debajo, siempre con
 * un objetivo táctil de 48 dp o más.
 */
@Composable
private fun RejillaDeAcciones(
    botones: List<@Composable () -> Unit>,
    compacto: Boolean,
) {
    if (botones.isEmpty()) return
    val porFila = botonesPorFila(botones.size, compacto)
    ConBotonesEnPanel {
        ConLadoBotonMapa(Medidas.zonaTactil) {
            Column(
                Modifier.fillMaxWidth().padding(top = Espacio.xs).testTag(ETIQUETA_DESPLEGABLE_ACCIONES),
                verticalArrangement = Arrangement.spacedBy(Espacio.s),
            ) {
                botones.chunked(porFila).forEach { fila ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        fila.forEach { boton ->
                            Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) { boton() }
                        }
                        repeat(porFila - fila.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/**
 * Con el desplegable abierto, un fondo transparente a pantalla completa (detrás de la zona de abajo y encima del mapa)
 * cierra el desplegable al tocarlo. No pinta nada.
 */
@Composable
internal fun FondoQueCierraElDesplegable(onCerrar: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .testTag(ETIQUETA_DESPLEGABLE_FONDO)
            .pointerInput(Unit) { detectTapGestures(onTap = { onCerrar() }) },
    )
}
