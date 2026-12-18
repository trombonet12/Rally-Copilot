package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.comun.ConBotonesEnPanel
import app.trombito.rallycopilot.ui.comun.ConLadoBotonMapa
import app.trombito.rallycopilot.ui.comunidad.BotonRadio
import app.trombito.rallycopilot.ui.comunidad.DialogoTerminarSesion
import app.trombito.rallycopilot.ui.comunidad.filaDeSesion
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Radios

/** El contenido de la hoja subida cuando no hay salida en vivo (con ella es [ETIQUETA_PANEL_SESION]). */
const val ETIQUETA_DESPLEGABLE = "mapa-desplegable"

/** La fila o rejilla de botones de acción del desplegable. */
const val ETIQUETA_DESPLEGABLE_ACCIONES = "mapa-desplegable-acciones"

/** El altavoz tachado que recuerda el silencio con el desplegable plegado. */
const val ETIQUETA_DESPLEGABLE_SILENCIO = "mapa-desplegable-silencio"

/** La barrita de arriba de la hoja de conducción: es el asa con la que sube y baja. */
const val ETIQUETA_DESPLEGABLE_ASA = "mapa-desplegable-asa"

/** El fondo transparente que pliega la hoja al tocar el mapa. */
const val ETIQUETA_DESPLEGABLE_FONDO = "mapa-desplegable-fondo"

internal val ALTO_ASA = 16.dp
private val ALTO_ASA_CON_SALIDA = 24.dp
private const val OPACIDAD_ASA = 0.5f
private const val MAX_POR_FILA = 4

/**
 * Cómo está la hoja de conducción que sube: [abierto] (no está plegada: la sube arrastrar su borde hacia arriba o
 * tocar su asa; la pliega arrastrar hacia abajo, tocar el mapa o el atrás), si el copiloto está [silenciado] (la
 * barrita de la hoja lo recuerda con un icono), la [sesion] en vivo (su chip va en la barrita y sus avisos bajo ella)
 * y [onAbrir] para cambiarlo.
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
 * Un bloque del desplegable: un título corto (12 sp, apagado) y su [contenido] debajo. Los bloques van separados por
 * 16 dp: «Acciones», «Qué canta» y «Notas».
 */
@Composable
internal fun BloqueConduccion(
    titulo: String,
    modifier: Modifier = Modifier,
    contenido: @Composable () -> Unit,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
        Text(
            text = titulo,
            style = EtiquetaIcono,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Espacio.xs).semantics { heading() },
        )
        contenido()
    }
}

/**
 * El contenido que la hoja de conducción descubre al subir, debajo de su fila, en bloques con título corto:
 * «Acciones» (una fila o rejilla de botones con icono y etiqueta: notas, «Salir juntos», la radio con la salida y,
 * guiando, buscar), debajo la información de la salida (lista desplazable de coches y pie con «Ceder liderazgo» y
 * «Terminar») y al final «Qué canta» y «Notas» ([BotonesMapa.queCanta]: los chips de lo que dice el copiloto y las
 * notas simplificadas), que se desplazan si no caben. No es una tarjeta: crece desde la propia hoja. [compacto]
 * (apaisado) pone los botones en una sola fila, deja menos alto a la lista y da por hecho que el desplazamiento lo
 * pone quien la contiene.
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
    if (activa == null && botones.acciones.isEmpty() && botones.queCanta == null) return
    var confirmando by rememberSaveable { mutableStateOf(false) }
    val fila = remember(activa) { activa?.let { filaDeSesion(it) }.orEmpty() }
    val radio: List<@Composable () -> Unit> =
        if (activa != null && sesion.radio.disponible) {
            listOf { BotonRadio(sesion.radio, sesion.accionesRadio) }
        } else {
            emptyList()
        }
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .testTag(if (activa != null) ETIQUETA_PANEL_SESION else ETIQUETA_DESPLEGABLE),
        verticalArrangement = Arrangement.spacedBy(Espacio.l),
    ) {
        val acciones = botones.acciones + radio
        if (acciones.isNotEmpty()) {
            BloqueConduccion(stringResource(R.string.conduccion_bloque_acciones)) {
                RejillaDeAcciones(acciones, compacto)
            }
        }
        if (activa != null) {
            ContenidoDeSesion(activa, fila, EstadoDelCoche(parado, compacto), sesion.acciones) { confirmando = true }
        }
        botones.queCanta?.let { ZonaQueCanta(compacto, it) }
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

/**
 * El hueco de «Qué canta» al final de la hoja. Con la hoja en vertical ocupa lo que le queda de alto y, si el
 * contenido es más alto, se desplaza por dentro (la salida de arriba no pierde su pie). En apaisado ([compacto]) todo
 * el desplegable ya está en un desplazamiento y va en línea.
 */
@Composable
private fun ColumnScope.ZonaQueCanta(
    compacto: Boolean,
    contenido: @Composable () -> Unit,
) {
    val modificador =
        if (compacto) Modifier else Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
    Column(modificador) { contenido() }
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
                Modifier.fillMaxWidth().testTag(ETIQUETA_DESPLEGABLE_ACCIONES),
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
