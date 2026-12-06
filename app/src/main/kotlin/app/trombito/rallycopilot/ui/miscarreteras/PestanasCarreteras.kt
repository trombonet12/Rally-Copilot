package app.trombito.rallycopilot.ui.miscarreteras

import androidx.annotation.Keep
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.tramos.FiltroTramos
import app.trombito.rallycopilot.ui.comun.OpcionSegmento
import app.trombito.rallycopilot.ui.comun.PantallaWrc
import app.trombito.rallycopilot.ui.comun.SelectorSegmentadoWrc
import app.trombito.rallycopilot.ui.mistramos.AccionesMisTramos
import app.trombito.rallycopilot.ui.mistramos.BotonesCrear
import app.trombito.rallycopilot.ui.mistramos.EstadoImportacion
import app.trombito.rallycopilot.ui.mistramos.FILTROS_PESTANA_TRAMOS
import app.trombito.rallycopilot.ui.mistramos.MisTramosScreen
import app.trombito.rallycopilot.ui.mistramos.MisTramosUiState
import app.trombito.rallycopilot.ui.theme.Espacio
import kotlinx.serialization.Serializable

const val ETIQUETA_CARRETERAS_PESTANAS = "carreteras-pestanas"

/**
 * Las tres pestañas de «Mis carreteras», en este orden: el mapa de calor con la ficha de cada carretera, los tramos
 * (Todos y Favoritos) y los viajes (el historial de trayectos). Los viajes van en pestaña propia y no como filtro de
 * los tramos porque son otra cosa: historial, no carreteras que repetir.
 */
@Keep
@Serializable
enum class PestanaCarreteras { MAPA, TRAMOS, VIAJES }

/**
 * El filtro que hay que pedir a la lista de tramos al cambiar a [pestana] estando en [actual], o null si ya vale.
 * «Tramos» admite Todos y Favoritos; «Viajes», solo Viajes; «Mapa» no usa la lista.
 */
fun filtroAlElegirPestana(
    pestana: PestanaCarreteras,
    actual: FiltroTramos,
): FiltroTramos? =
    when (pestana) {
        PestanaCarreteras.MAPA -> null
        PestanaCarreteras.VIAJES -> FiltroTramos.VIAJES.takeIf { actual != FiltroTramos.VIAJES }
        PestanaCarreteras.TRAMOS -> FiltroTramos.TODOS.takeIf { actual !in FILTROS_PESTANA_TRAMOS }
    }

/** La lista de tramos ya trae el filtro que pide la [pestana] (si no, aún está cambiando y se enseña como cargando). */
fun filtroCoincideConPestana(
    pestana: PestanaCarreteras,
    filtro: FiltroTramos,
): Boolean = filtroAlElegirPestana(pestana, filtro) == null

/**
 * «Mis carreteras» con pestañas Mapa · Tramos · Viajes bajo una sola barra. En «Tramos» la barra lleva los botones de
 * importar y dibujar (si [accionesTramos] los ofrece). [pestana] la lleva quien llama; [onPestana] avisa del cambio.
 */
@Composable
@Suppress("LongParameterList") // dos estados con sus acciones, la pestaña elegida y los sustitutos de prueba
fun MisCarreterasPestanasScreen(
    pestana: PestanaCarreteras,
    onPestana: (PestanaCarreteras) -> Unit,
    carreteras: MisCarreterasUiState,
    accionesCarreteras: AccionesMisCarreteras,
    tramos: MisTramosUiState,
    accionesTramos: AccionesMisTramos,
    modifier: Modifier = Modifier,
    importacion: EstadoImportacion = EstadoImportacion.Inactivo,
    mapa: MapaDelCalor = MapaCalorReal,
) {
    val opciones =
        listOf(
            OpcionSegmento(PestanaCarreteras.MAPA, stringResource(R.string.carreteras_pestana_mapa)),
            OpcionSegmento(PestanaCarreteras.TRAMOS, stringResource(R.string.carreteras_pestana_tramos)),
            OpcionSegmento(PestanaCarreteras.VIAJES, stringResource(R.string.carreteras_pestana_viajes)),
        )
    PantallaWrc(
        titulo = stringResource(R.string.carreteras_titulo),
        onVolver = accionesCarreteras.onVolver,
        modifier = modifier,
        acciones = { if (pestana == PestanaCarreteras.TRAMOS) BotonesCrear(accionesTramos) },
    ) {
        SelectorSegmentadoWrc(
            opciones = opciones,
            seleccionada = pestana,
            onSeleccion = onPestana,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Espacio.l, vertical = Espacio.s)
                    .testTag(ETIQUETA_CARRETERAS_PESTANAS),
        )
        Box(Modifier.weight(1f).fillMaxSize()) {
            when (pestana) {
                PestanaCarreteras.MAPA -> {
                    MisCarreterasScreen(carreteras, accionesCarreteras, mapa = mapa, conMarco = false)
                }

                PestanaCarreteras.TRAMOS, PestanaCarreteras.VIAJES -> {
                    val coincide = filtroCoincideConPestana(pestana, tramos.filtro)
                    MisTramosScreen(
                        estado = if (coincide) tramos else tramos.copy(cargando = true),
                        acciones = accionesTramos,
                        importacion = importacion,
                        conMarco = false,
                        filtros = if (pestana == PestanaCarreteras.TRAMOS) FILTROS_PESTANA_TRAMOS else emptyList(),
                    )
                }
            }
        }
    }
}
