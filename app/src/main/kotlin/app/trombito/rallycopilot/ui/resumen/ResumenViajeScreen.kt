package app.trombito.rallycopilot.ui.resumen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.fuerzas.EstiloConduccion
import app.trombito.rallycopilot.domain.resumen.ViajeResumido
import app.trombito.rallycopilot.motor.analisis.ResumenViaje
import app.trombito.rallycopilot.motor.fuerzas.MAXIMO_PICOS_G
import app.trombito.rallycopilot.motor.fuerzas.PicoG
import app.trombito.rallycopilot.ui.analisis.LeyendaVelocidad
import app.trombito.rallycopilot.ui.comun.CargandoWrc
import app.trombito.rallycopilot.ui.comun.EstadoVacioWrc
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.PantallaWrc
import app.trombito.rallycopilot.ui.comun.VarianteVacio
import app.trombito.rallycopilot.ui.mistramos.formatearFechaHora
import app.trombito.rallycopilot.ui.repeticion.BotonRepeticion
import app.trombito.rallycopilot.ui.theme.Espacio
import kotlinx.coroutines.launch

const val ETIQUETA_RESUMEN_LISTA = "resumen-lista"
const val ETIQUETA_RESUMEN_CABECERA = "resumen-cabecera"
const val ETIQUETA_RESUMEN_VACIO = "resumen-vacio"
const val ETIQUETA_RESUMEN_ERROR = "resumen-error"
const val ETIQUETA_RESUMEN_SIN_MAPA = "resumen-sin-mapa"
const val ETIQUETA_RESUMEN_KM = "resumen-km"
const val ETIQUETA_RESUMEN_EN_MARCHA = "resumen-en-marcha"
const val ETIQUETA_RESUMEN_MEDIA = "resumen-media"

private val ALTO_MAPA = 260.dp
private const val SEGUNDOS_HORA = 3_600L
private const val SEGUNDOS_MINUTO = 60L

/**
 * Resumen del viaje al terminar un recorrido (o al reabrirlo desde la lista de viajes): el mapa coloreado por
 * velocidad con los picos de G numerados, las cifras del viaje, la llegada frente a lo previsto, las fuerzas G (anillo
 * de suavidad, rosa de calor y lista de picos), los tramos cronometrados y las carreteras frente a tu media. Sin
 * lógica de negocio: estado inmutable y un callback; el mapa lo pone [mapa] para poder probar la pantalla sin MapLibre.
 * [seccionGrupo] añade, si la hay, tu puesto en el grupo y [estiloViaje] (si hay datos de fuerzas G) las dos tarjetas
 * de fuerzas; con [onRepeticion] la cabecera lleva el botón «Repetición».
 */
@Composable
@Suppress("LongParameterList") // estado, mapa y los bloques opcionales (grupo y estilo) de la pantalla
fun ResumenViajeScreen(
    estado: ResumenViajeUiState,
    onVolver: () -> Unit,
    mapa: MapaDelResumen,
    modifier: Modifier = Modifier,
    seccionGrupo: LazyListScope.() -> Unit = {},
    estiloViaje: EstiloConduccion? = null,
    onRepeticion: (() -> Unit)? = null,
) {
    val viaje = estado.viaje
    PantallaWrc(
        titulo = stringResource(R.string.resumen_titulo),
        onVolver = onVolver,
        modifier = modifier,
        subtitulo = viaje?.let { subtituloDe(it) },
        acciones = { if (viaje != null && onRepeticion != null) BotonRepeticion(onRepeticion) },
    ) {
        when {
            estado.cargando -> {
                CargandoWrc(stringResource(R.string.resumen_cargando), Modifier.fillMaxSize())
            }

            estado.error -> {
                EstadoVacioWrc(
                    icono = Iconos.Informacion,
                    titulo = stringResource(R.string.resumen_error_titulo),
                    texto = stringResource(R.string.resumen_error_texto),
                    etiqueta = ETIQUETA_RESUMEN_ERROR,
                    variante = VarianteVacio.ERROR,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            viaje == null -> {
                EstadoVacioWrc(
                    icono = Iconos.Bandera,
                    titulo = stringResource(R.string.resumen_vacio_titulo),
                    texto = stringResource(R.string.resumen_vacio_texto),
                    etiqueta = ETIQUETA_RESUMEN_VACIO,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            else -> {
                ContenidoResumen(
                    viaje.resumen,
                    estado.estiloMapaJson,
                    mapa,
                    Modifier.weight(1f),
                    seccionGrupo,
                    estiloViaje,
                )
            }
        }
    }
}

/** «23 nov 2026 · 18:42» y, si se guió, «· destino». */
@Composable
private fun subtituloDe(viaje: ViajeResumido): String {
    val fecha = formatearFechaHora(viaje.inicioMs)
    val destino = viaje.destinoNombre?.takeIf { it.isNotBlank() }
    return if (destino == null) fecha else stringResource(R.string.resumen_subtitulo_destino, fecha, destino)
}

@Composable
@Suppress("LongParameterList") // lo que pinta la lista, con sus bloques opcionales
private fun ContenidoResumen(
    resumen: ResumenViaje,
    estiloMapaJson: String?,
    mapa: MapaDelResumen,
    modifier: Modifier = Modifier,
    seccionGrupo: LazyListScope.() -> Unit = {},
    estiloViaje: EstiloConduccion? = null,
) {
    val lista = rememberLazyListState()
    val alcance = rememberCoroutineScope()
    var enfocado by rememberSaveable { mutableStateOf<Int?>(null) }
    val picos =
        remember(estiloViaje) {
            estiloViaje
                ?.picos
                .orEmpty()
                .sortedByDescending { it.g }
                .take(MAXIMO_PICOS_G)
        }
    LazyColumn(
        state = lista,
        modifier = modifier.fillMaxWidth().testTag(ETIQUETA_RESUMEN_LISTA),
        contentPadding = PaddingValues(Espacio.l),
        verticalArrangement = Arrangement.spacedBy(Espacio.m),
    ) {
        item(key = "mapa") {
            // Tocar el símbolo de un pico en el mapa enfoca su fila (otro toque en el mismo, lo suelta).
            CompositionLocalProvider(LocalAlTocarPicoEnMapa provides { i -> enfocado = alternarEnfoque(enfocado, i) }) {
                ZonaMapa(resumen, estiloMapaJson, mapa, picos, enfocado)
            }
        }
        item(key = "cabecera") { CabeceraResumen(resumen) }
        if (resumen.llegada.previstoS != null) {
            item(key = "llegada") { TarjetaLlegada(resumen) }
        }
        if (estiloViaje != null) {
            item(key = "estilo") { TarjetaFuerzasG(estiloViaje, picos) }
        }
        if (picos.isNotEmpty()) {
            item(key = "picos") {
                TarjetaPicos(picos, resumen.tiempoTotalS.toDouble(), enfocado) { i ->
                    val abrir = enfocado != i
                    enfocado = alternarEnfoque(enfocado, i)
                    // El mapa está arriba: al elegir un pico se sube a él para ver dónde fue.
                    if (abrir) alcance.launch { lista.animateScrollToItem(0) }
                }
            }
        }
        seccionGrupo()
        if (resumen.tramos.isNotEmpty()) {
            item(key = "tramos") { SeccionTramos(resumen) }
        }
        if (resumen.vias.isNotEmpty()) {
            item(key = "vias") { SeccionVias(resumen) }
        }
    }
}

/** El pico enfocado tras tocar el [tocado]: ese mismo, o ninguno si ya era el enfocado. */
internal fun alternarEnfoque(
    enfocado: Int?,
    tocado: Int,
): Int? = if (enfocado == tocado) null else tocado

/**
 * El mapa con los picos numerados, el área de velocidad y la leyenda de velocidad debajo; sin datos de mapa instalados,
 * un aviso en su lugar.
 */
@Composable
private fun ZonaMapa(
    resumen: ResumenViaje,
    estiloMapaJson: String?,
    mapa: MapaDelResumen,
    picos: List<PicoG>,
    enfocado: Int?,
) {
    if (resumen.segmentos.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(Espacio.xs)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(ALTO_MAPA)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest),
        ) {
            if (estiloMapaJson != null) {
                mapa(estiloMapaJson, resumen, picos, enfocado, Modifier.fillMaxSize())
            } else {
                Text(
                    text = stringResource(R.string.resumen_sin_mapa),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(Espacio.xl).testTag(ETIQUETA_RESUMEN_SIN_MAPA),
                )
            }
        }
        AreaVelocidad(resumen, Modifier.padding(horizontal = Espacio.xs))
        if (estiloMapaJson != null) LeyendaVelocidad(resumen.escala, Modifier.padding(horizontal = Espacio.xs))
    }
}

/** Cifra y unidad de una tarjeta estrecha: «12:34 min» por debajo de la hora y «1:05 h» desde ella. */
internal data class DuracionTarjeta(
    val cifra: String,
    val unidad: String,
)

internal fun duracionDeTarjeta(segundos: Long): DuracionTarjeta {
    val s = segundos.coerceAtLeast(0L)
    return if (s >= SEGUNDOS_HORA) {
        val minutos = s % SEGUNDOS_HORA / SEGUNDOS_MINUTO
        DuracionTarjeta("${s / SEGUNDOS_HORA}:${minutos.toString().padStart(2, '0')}", "h")
    } else {
        DuracionTarjeta(formatearDuracion(s), "min")
    }
}
