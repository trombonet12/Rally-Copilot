package app.trombito.rallycopilot.ui.navegacion.guiado

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.motor.ruta.EstadoRuta
import app.trombito.rallycopilot.motor.ruta.FrasesManiobra
import app.trombito.rallycopilot.motor.ruta.Maniobra
import app.trombito.rallycopilot.motor.ruta.TipoManiobra
import app.trombito.rallycopilot.motor.velocidad.MS_POR_S
import app.trombito.rallycopilot.ui.alertas.AlertasUiState
import app.trombito.rallycopilot.ui.alertas.BannerAlerta
import app.trombito.rallycopilot.ui.comun.BandaSinGps
import app.trombito.rallycopilot.ui.maniobras.BannerManiobra
import app.trombito.rallycopilot.ui.maniobras.formatearDistanciaManiobra
import app.trombito.rallycopilot.ui.mapa.LocalZonaInferior
import app.trombito.rallycopilot.ui.navegacion.notas.CarreteNotas
import app.trombito.rallycopilot.ui.navegacion.notas.NotasUiState
import app.trombito.rallycopilot.ui.tramos.CronoSuperior
import kotlin.math.roundToInt

const val ETIQUETA_PANEL_GUIADO = "panel_guiado"

private val MARGEN = 8.dp

// Con los 8 dp de la zona del mapa, el banner queda a 12 dp de los bordes.
private val MARGEN_LATERAL = 4.dp

/** Lo que enseña el banner: maniobra, distancia hasta ella y la siguiente; [frase] null = «destino» (sin maniobras). */
internal data class DatosBanner(
    val tipo: TipoManiobra,
    val distanciaM: Double,
    val frase: String?,
    /** `ref` de la vía de la maniobra, para la placa; la [frase] ya no lo lleva. */
    val via: String?,
    val salidaRotonda: Int?,
    val siguiente: Pair<TipoManiobra, String>?,
    /** Ordinal de salida y vía de la maniobra siguiente (para la línea «Luego» compacta de las rotondas). */
    val siguienteSalida: Int? = null,
    val siguienteVia: String? = null,
    /** Nombre de la calle de la maniobra (y de la siguiente), si la frase acaba en uno: va aparte de la frase. */
    val calle: String? = null,
    val siguienteCalle: String? = null,
)

/**
 * Con progreso: la maniobra actual y su distancia. Sin progreso: la primera maniobra que no sea la salida, a la
 * distancia desde el inicio de la ruta.
 * Si ya no quedan maniobras por delante (último tramo), «destino» a la distancia restante.
 */
internal fun datosBanner(estado: EstadoNavegacion.Guiando): DatosBanner? {
    val progreso = estado.progreso
    val actual: Maniobra?
    val siguiente: Maniobra?
    val distanciaM: Double
    if (progreso == null) {
        // Aún sin fijación: el banner nunca anuncia la salida; enseña el primer giro y lo que falta hasta él.
        val maniobras = estado.ruta.maniobras
        val indice = maniobras.indexOfFirst { it.tipo != TipoManiobra.SALIDA }
        actual = maniobras.getOrNull(indice)
        siguiente = if (indice >= 0) maniobras.getOrNull(indice + 1) else null
        distanciaM = if (indice > 0) maniobras.take(indice).sumOf { it.longitudM } else 0.0
    } else {
        actual = progreso.maniobraActual
        siguiente = progreso.maniobraSiguiente
        distanciaM = if (actual == null) progreso.distanciaRestanteM else progreso.distanciaAManiobraM
    }
    return when {
        actual != null -> {
            val completa = FrasesManiobra.frase(actual)
            val (frase, via) = separarViaDeFrase(completa, actual.vias)
            DatosBanner(
                tipo = actual.tipo,
                distanciaM = distanciaM,
                frase = frase,
                via = via,
                salidaRotonda = actual.salidaRotonda,
                siguiente = siguiente?.let { it.tipo to FrasesManiobra.frase(it) },
                siguienteSalida = siguiente?.salidaRotonda,
                siguienteVia =
                    siguiente?.let { s ->
                        val frase = FrasesManiobra.frase(s)
                        s.vias.map { it.trim() }.firstOrNull { it.isNotEmpty() && frase.endsWith(", $it") }
                    },
                calle = calleDeFrase(completa, actual.vias),
                siguienteCalle = siguiente?.let { calleDeFrase(FrasesManiobra.frase(it), it.vias) },
            )
        }

        progreso != null -> {
            DatosBanner(TipoManiobra.DESTINO, distanciaM, null, null, null, null)
        }

        else -> {
            null
        }
    }
}

/**
 * Capa de guiado sobre el mapa (ocupa todo el espacio que se le da y no tapa el centro): arriba el banner de la
 * maniobra actual y la siguiente, a todo el ancho (los botones están en el panel inferior), con el aviso de
 * recálculo debajo (y la banda de «Sin señal GPS» si se perdió el GPS). La llegada, el tiempo y los km van en la hoja
 * de conducción de abajo. Entre el banner y el aviso va la carrete de notas (a todo
 * el ancho; no pinta nada si no hay notas) y, bajo ella, el banner de alerta de radar o incidencia (entra deslizando
 * y sale al pasar; no pinta nada sin alerta) y, bajo ellos, el HUD del cronómetro si el tramo es conocido o la
 * tarjeta de meta ([crono]).
 */
@Composable
@Suppress("LongParameterList") // estado, notas, alertas y cronómetro son los bloques de la capa
fun PanelGuiado(
    estado: EstadoNavegacion.Guiando,
    modifier: Modifier = Modifier,
    notas: NotasUiState = NotasUiState(),
    alertas: AlertasUiState = AlertasUiState(),
    crono: CronoEnCurso? = null,
) {
    BoxWithConstraints(modifier = modifier.testTag(ETIQUETA_PANEL_GUIADO)) {
        val horizontal = maxWidth > maxHeight
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = MARGEN_LATERAL, vertical = MARGEN),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(MARGEN),
        ) {
            datosBanner(estado)?.let { Banner(it, compacto = horizontal) }
            CarreteNotas(notas, compacta = horizontal)
            BannerAlerta(alertas.aviso, alertas.frescura, compacto = horizontal)
            AvisoRecalculo(estado.recalculando)
            BandaSinGps()
            // El hueco que queda hasta la zona de abajo (velocidad y hoja): ahí va el tramo, que ocupa su alto.
            HuecoDelTramo(crono, horizontal, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

/**
 * El hueco que queda entre lo de arriba (maniobra, notas, alertas) y la zona de abajo del mapa (píldora de velocidad,
 * desplegable y hoja): ahí va el tramo, que ocupa su alto. El alto de la zona de abajo es el que mide la pantalla del
 * mapa ([LocalZonaInferior]); en apaisado, el de la esquina de abajo a la izquierda. Se lee en su propio ámbito
 * para que, si la zona cambia de alto (el desplegable al abrirse), solo se recomponga este trozo.
 */
@Composable
private fun HuecoDelTramo(
    crono: CronoEnCurso?,
    horizontal: Boolean,
    modifier: Modifier,
) {
    val zona = LocalZonaInferior.current
    val medidaPx = (if (horizontal) zona?.izquierdaPx else zona?.medidaPx)?.intValue ?: 0
    val densidad = LocalDensity.current
    val reserva = with(densidad) { medidaPx.toDp() }
    // Donde acaban el banner, las notas y las alertas (aquí empieza el hueco): los botones no suben más arriba.
    DisposableEffect(zona) { onDispose { zona?.panelPx?.intValue = 0 } }
    Box(
        modifier.onGloballyPositioned { zona?.panelPx?.intValue = it.positionInRoot().y.roundToInt() },
    ) {
        Box(Modifier.padding(bottom = reserva)) { CronoSuperior(crono, compacto = horizontal) }
    }
}

/**
 * Los datos de la próxima parada para el pie: su hora de llegada sale de «ahora» (llegada al final menos lo que falta)
 * más el tiempo hasta ella. Null sin paradas pendientes o mientras se recalcula (no hay distancia fiable).
 */
internal fun proximaParada(
    estado: EstadoNavegacion.Guiando,
    progreso: EstadoRuta,
): ProximaParada? {
    val distanciaM = estado.distanciaAProximaM
    val tiempoS = estado.tiempoAProximaS
    if (distanciaM == null || tiempoS == null) return null
    val ahoraMs = progreso.llegadaMs - (progreso.tiempoRestanteS * MS_POR_S).toLong()
    return ProximaParada(
        numero = estado.paradasHechas + 1,
        llegadaMs = ahoraMs + (tiempoS * MS_POR_S).toLong(),
        tiempoS = tiempoS,
        distanciaM = distanciaM,
    )
}

/** El banner de maniobra del guiado, suelto: lo usa también el modo de notas grandes. */
@Composable
internal fun BannerGuiado(
    estado: EstadoNavegacion.Guiando,
    compacto: Boolean,
) {
    datosBanner(estado)?.let { Banner(it, compacto) }
}

@Composable
private fun Banner(
    datos: DatosBanner,
    compacto: Boolean,
) {
    val frase = datos.frase ?: stringResource(R.string.guiado_destino)
    val distancia = formatearDistanciaManiobra(datos.distanciaM)
    // La descripción hablada lleva la vía en la frase, como la oye el conductor.
    val hablada = datos.via?.let { "$frase, $it" } ?: frase
    val descripcion = stringResource(R.string.guiado_banner_descripcion, hablada, distancia)
    Box(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = descripcion }) {
        BannerManiobra(
            tipo = datos.tipo,
            distanciaM = datos.distanciaM,
            frase = quitarCalle(frase, datos.calle),
            calle = datos.calle?.let(::abreviarVias),
            // La ficha «Luego» enseña la frase sin el nombre de la calle (las placas de carretera sí se quedan).
            siguiente = datos.siguiente?.let { it.first to quitarCalle(it.second, datos.siguienteCalle) },
            modifier = Modifier.fillMaxWidth(),
            salidaRotonda = datos.salidaRotonda,
            via = datos.via,
            compacto = compacto,
            siguienteSalida = datos.siguienteSalida,
            siguienteVia = datos.siguienteVia?.takeIf(::esReferenciaPlaca),
        )
    }
}
