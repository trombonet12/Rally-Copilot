package app.trombito.rallycopilot.ui.repeticion

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.repeticion.VideoRepeticion
import app.trombito.rallycopilot.motor.repeticion.DuracionVideo
import app.trombito.rallycopilot.motor.repeticion.FormatoRender
import app.trombito.rallycopilot.motor.repeticion.FormatoVideo
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import app.trombito.rallycopilot.ui.comun.MantenerPantallaEncendida
import app.trombito.rallycopilot.ui.comun.PantallaWrc
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Espacio

const val ETIQUETA_REPETICION_LISTA = "repeticion-lista"

private val ALTO_PREVIA_UNA = 260.dp
private val ALTO_PREVIA_DOS = 140.dp
private val ANCHO_PREVIA_HORIZONTAL = 320.dp

/** Todo lo que la pantalla puede pedir; sin lógica: cada callback lo atiende el ViewModel o la ruta. */
data class AccionesRepeticion(
    val onVolver: () -> Unit = {},
    val onFormato: (FormatoVideo) -> Unit = {},
    val onDuracion: (DuracionVideo) -> Unit = {},
    val onRecorteInicio: (Double) -> Unit = {},
    val onRecorteFin: (Double) -> Unit = {},
    val onMostrarVelocidad: (Boolean) -> Unit = {},
    val onLogo: (Boolean) -> Unit = {},
    val onExageracion: (Double) -> Unit = {},
    val onIntensidadDestacados: (Double) -> Unit = {},
    val onIntensidadOrbitas: (Double) -> Unit = {},
    val onMusica: (String?) -> Unit = {},
    val onVozCopiloto: (Boolean) -> Unit = {},
    val onPrevia: (String) -> Unit = {},
    val onZonaActiva: (String, Boolean) -> Unit = { _, _ -> },
    val onEditarZonas: () -> Unit = {},
    val onGenerar: () -> Unit = {},
    val onCancelar: () -> Unit = {},
    val onConfirmarDatos: (Boolean) -> Unit = {},
    val onCancelarConfirmacion: () -> Unit = {},
    val onVolverAOpciones: () -> Unit = {},
    val onReproducir: (VideoRepeticion) -> Unit = {},
    val onGuardarEnGaleria: (VideoRepeticion) -> Unit = {},
    val onCompartir: (VideoRepeticion) -> Unit = {},
    val onBorrar: (VideoRepeticion) -> Unit = {},
    val onMensajeVisto: () -> Unit = {},
)

/** Dibuja un fotograma de ejemplo del [FormatoRender] con las opciones de ahora; el render real puede sustituirlo. */
typealias VistaPrevia = @Composable (FormatoRender, OpcionesRepeticion, Modifier) -> Unit

private val PREVIA_PLACEHOLDER: VistaPrevia = { formato, opciones, modificador ->
    VistaPreviaPlaceholder(formato, opciones, modificador)
}

/**
 * Pantalla «Repetición»: vista previa del fotograma, las opciones agrupadas (cambian la vista previa al instante),
 * el botón «Generar» (con lo que falta por descargar), el progreso con «Cancelar» y la lista de vídeos del viaje con
 * reproducir, guardar en la galería, compartir y borrar. Sin lógica: estado inmutable y callbacks.
 */
@Composable
fun RepeticionScreen(
    estado: RepeticionUiState,
    acciones: AccionesRepeticion,
    modifier: Modifier = Modifier,
    vistaPrevia: VistaPrevia = PREVIA_PLACEHOLDER,
) {
    val avisos = remember { SnackbarHostState() }
    val confirmarSalida = remember { mutableStateOf(false) }
    val videoABorrar = remember { mutableStateOf<VideoRepeticion?>(null) }
    // Atrás (gesto o flecha) con la generación en marcha pregunta antes de tirar lo hecho.
    val volver: () -> Unit = { if (estado.generando) confirmarSalida.value = true else acciones.onVolver() }
    BackHandler(enabled = estado.generando) { confirmarSalida.value = true }
    val accionesLista = remember(acciones) { acciones.copy(onBorrar = { videoABorrar.value = it }) }
    AvisoRepeticion(estado, avisos, acciones.onMensajeVisto)
    // Mientras se descarga o se pinta no se apaga la pantalla: la generación va con la app abierta.
    if (estado.generando) MantenerPantallaEncendida()
    PantallaWrc(
        titulo = stringResource(R.string.repeticion_titulo),
        onVolver = volver,
        modifier = modifier,
    ) {
        Box(Modifier.weight(1f)) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().testTag(ETIQUETA_REPETICION_LISTA),
                contentPadding = PaddingValues(Espacio.l),
                verticalArrangement = Arrangement.spacedBy(Espacio.m),
            ) {
                item(key = "previa") { ZonaPrevia(estado.opciones, vistaPrevia) }
                contenidoSegunFase(estado, acciones)
                item(key = "videos") {
                    ListaVideos(estado.videos, accionesLista, galeriaDisponible = estado.galeriaDisponible)
                }
            }
            SnackbarHost(avisos, Modifier.align(Alignment.BottomCenter).padding(Espacio.l))
        }
        if (estado.editable) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                BarraGenerar(
                    textoPreparacion = textoDePreparacion(estado.preparacion),
                    duracionS = (estado.preparacion as? EstadoPreparacion.Lista)?.preparacion?.duracionVideoS,
                    onGenerar = acciones.onGenerar,
                    generarActivo = estado.puedeGenerar,
                )
            }
        }
    }
    DialogosRepeticion(estado, acciones, confirmarSalida, videoABorrar)
}

private fun LazyListScope.contenidoSegunFase(
    estado: RepeticionUiState,
    acciones: AccionesRepeticion,
) {
    when (val fase = estado.fase) {
        is FaseRepeticion.Generando -> {
            item(key = "progreso") { PanelProgreso(fase.progreso, acciones.onCancelar) }
        }

        is FaseRepeticion.Terminada -> {
            item(key = "listo") { PanelListo(acciones.onVolverAOpciones) }
        }

        is FaseRepeticion.Fallida -> {
            item(key = "fallo") { PanelFallo(fase.motivo, acciones.onVolverAOpciones) }
        }

        is FaseRepeticion.Ajustando, is FaseRepeticion.ConfirmandoDatos -> {
            item(key = "formato") { OpcionesFormatoDuracion(estado.opciones, acciones) }
            item(key = "recorte") { OpcionesRecorte(estado.opciones, estado.limiteRecorteM, acciones) }
            item(key = "pantalla") { OpcionesPantalla(estado.opciones, acciones) }
            item(key = "aspecto") { OpcionesAspecto(estado.opciones, acciones) }
            item(key = "musica") { OpcionesMusica(estado.opciones, acciones, estado.pistaSonando) }
            item(key = "privacidad") { OpcionesPrivacidad(estado.zonas, estado.zonasExcluidas, acciones) }
        }
    }
}

@Composable
private fun textoDePreparacion(preparacion: EstadoPreparacion): String =
    when (preparacion) {
        is EstadoPreparacion.Lista -> textoDeLaPreparacion(preparacion.preparacion)
        EstadoPreparacion.Calculando -> stringResource(R.string.repeticion_prep_cargando)
        EstadoPreparacion.Error -> stringResource(R.string.repeticion_prep_error)
    }

/** El fotograma (o los dos, si se piden los dos formatos) centrado, con una línea de «vista previa de ejemplo». */
@Composable
private fun ZonaPrevia(
    opciones: OpcionesRepeticion,
    vistaPrevia: VistaPrevia,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Espacio.xs),
    ) {
        val formatos = opciones.formato.formatos()
        Row(horizontalArrangement = Arrangement.spacedBy(Espacio.m), verticalAlignment = Alignment.CenterVertically) {
            formatos.forEach { formato -> Previa(formato, formatos.size, opciones, vistaPrevia) }
        }
        Text(
            text = stringResource(R.string.repeticion_previa_pie),
            style = Ayuda,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Previa(
    formato: FormatoRender,
    cuantos: Int,
    opciones: OpcionesRepeticion,
    vistaPrevia: VistaPrevia,
) {
    val vertical = formato == FormatoRender.VERTICAL_9_16
    val relacion = formato.ancho.toFloat() / formato.alto
    val tamano =
        when {
            cuantos > 1 -> Modifier.height(ALTO_PREVIA_DOS)
            vertical -> Modifier.height(ALTO_PREVIA_UNA)
            else -> Modifier.width(ANCHO_PREVIA_HORIZONTAL)
        }
    vistaPrevia(formato, opciones, tamano.aspectRatio(relacion))
}

/** Enseña un aviso breve (guardado, borrado) una vez y lo da por visto. */
@Composable
private fun AvisoRepeticion(
    estado: RepeticionUiState,
    avisos: SnackbarHostState,
    onVisto: () -> Unit,
) {
    val texto =
        when (estado.mensaje) {
            MensajeRepeticion.GUARDADO -> stringResource(R.string.repeticion_guardado)
            MensajeRepeticion.GUARDADO_ERROR -> stringResource(R.string.repeticion_guardado_error)
            MensajeRepeticion.BORRADO -> stringResource(R.string.repeticion_borrado)
            null -> null
        }
    LaunchedEffect(estado.mensaje) {
        if (texto != null) {
            avisos.showSnackbar(texto)
            onVisto()
        }
    }
}
