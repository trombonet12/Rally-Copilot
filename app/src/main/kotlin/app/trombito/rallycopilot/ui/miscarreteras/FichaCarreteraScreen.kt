package app.trombito.rallycopilot.ui.miscarreteras

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.analisis.FichaCarretera
import app.trombito.rallycopilot.ui.comun.CargandoWrc
import app.trombito.rallycopilot.ui.comun.EstadoVacioWrc
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.PantallaWrc
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.VarianteVacio
import app.trombito.rallycopilot.ui.mapa.ModoCalor
import app.trombito.rallycopilot.ui.theme.CifraPequena
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import kotlin.math.roundToInt

private const val CIFRAS_GRANDES = 3

const val ETIQUETA_FICHA_LISTA = "ficha-lista"
const val ETIQUETA_FICHA_CABECERA = "ficha-cabecera"
const val ETIQUETA_FICHA_ERROR = "ficha-error"
const val ETIQUETA_FICHA_NO_ENCONTRADA = "ficha-no-encontrada"
const val ETIQUETA_FICHA_CURVAS = "ficha-curvas"
const val ETIQUETA_FICHA_CURVAS_FILA_PREFIJO = "ficha-curvas-"

/** Lo que se puede hacer en la ficha: volver, abrir un tramo, tocar una franja de la regla y cambiar el mapa. */
@Immutable
class AccionesFichaCarretera(
    val onVolver: () -> Unit = {},
    val onAbrirTramo: (String) -> Unit = {},
    val onFranja: (String) -> Unit = {},
    val onModo: (ModoCalor) -> Unit = {},
)

/**
 * Ficha de una carretera: cuatro cifras arriba (kilómetros, viajes, km/h y curvas por km), el mapa con solo lo
 * conducido en ella, el ritmo en cada sentido con sus curvas por grado y un solo bloque de tramos: la regla de
 * kilómetros con las franjas y el detalle del que se toque.
 */
@Composable
fun FichaCarreteraScreen(
    estado: FichaCarreteraUiState,
    acciones: AccionesFichaCarretera,
    modifier: Modifier = Modifier,
    mapa: MapaDelCalor = MapaCalorReal,
) {
    val ficha = estado.ficha
    PantallaWrc(
        titulo = ficha?.let { it.ref ?: it.nombre } ?: stringResource(R.string.ficha_titulo),
        onVolver = acciones.onVolver,
        modifier = modifier,
    ) {
        when {
            estado.cargando -> {
                CargandoWrc(stringResource(R.string.ficha_cargando), Modifier.fillMaxSize())
            }

            estado.error -> {
                EstadoVacioWrc(
                    icono = Iconos.Informacion,
                    titulo = stringResource(R.string.ficha_error_titulo),
                    texto = stringResource(R.string.ficha_error_texto),
                    etiqueta = ETIQUETA_FICHA_ERROR,
                    variante = VarianteVacio.ERROR,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            ficha == null -> {
                EstadoVacioWrc(
                    icono = Iconos.Curvas,
                    titulo = stringResource(R.string.ficha_no_encontrada_titulo),
                    texto = stringResource(R.string.ficha_no_encontrada_texto),
                    etiqueta = ETIQUETA_FICHA_NO_ENCONTRADA,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            else -> {
                Contenido(estado, ficha, acciones, mapa)
            }
        }
    }
}

@Composable
private fun Contenido(
    estado: FichaCarreteraUiState,
    ficha: FichaCarretera,
    acciones: AccionesFichaCarretera,
    mapa: MapaDelCalor,
) {
    val zona =
        DatosZonaMapa(
            modo = estado.modoCalor,
            trazos = estado.trazos,
            geoJson = estado.geoJson,
            esquinas = estado.esquinas,
            estiloMapaJson = estado.estiloMapaJson,
            hayVias = true,
        )
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag(ETIQUETA_FICHA_LISTA),
        contentPadding = PaddingValues(Espacio.l),
        verticalArrangement = Arrangement.spacedBy(Espacio.m),
    ) {
        item(key = "cabecera") { CabeceraFicha(ficha) }
        item(key = "mapa") { ZonaMapaCalor(zona, acciones.onModo, mapa) }
        item(key = "sentidos") {
            TarjetaWrc {
                SentidosFicha(ficha, estado.destinos, ritmos = estado.ritmos)
                HorizontalDivider(
                    Modifier.padding(vertical = Espacio.m),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                ColumnasCurvas(
                    ficha.curvas,
                    etiqueta = ETIQUETA_FICHA_CURVAS,
                    prefijoFila = ETIQUETA_FICHA_CURVAS_FILA_PREFIJO,
                )
            }
        }
        item(key = "tramos") {
            TarjetaWrc { BloqueTramosFicha(estado, acciones.onFranja, acciones.onAbrirTramo) }
        }
    }
}

/** Las cuatro cifras de la carretera arriba: kilómetros, viajes, ritmo en marcha y curvas por kilómetro. */
@Composable
private fun CabeceraFicha(ficha: FichaCarretera) {
    val sinDato = stringResource(R.string.carreteras_sin_dato)
    val cifras =
        listOf(
            CifraFicha(formatoCifra(ficha.km), stringResource(R.string.ficha_kpi_km)),
            CifraFicha(ficha.viajes.toString(), pluralStringResource(R.plurals.ficha_kpi_viajes, ficha.viajes)),
            CifraFicha(ficha.velMediaKmh?.roundToInt()?.toString() ?: sinDato, stringResource(R.string.ficha_kpi_kmh)),
            CifraFicha(
                curvasPorKmSiFiable(ficha)?.let { formatoCurvasPorKm(it) } ?: sinDato,
                stringResource(R.string.ficha_kpi_curvas_km),
            ),
        )
    Column(verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
        // Con placa en la barra superior, el nombre de la carretera va en una línea; sin placa ya es el título.
        if (ficha.ref != null) {
            ficha.nombre?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().testTag(ETIQUETA_FICHA_CABECERA),
            horizontalArrangement = Arrangement.spacedBy(Espacio.s),
        ) {
            cifras.forEach { KpiCarretera(it, Modifier.weight(1f)) }
        }
    }
}

private class CifraFicha(
    val cifra: String,
    val etiqueta: String,
)

/** Una cifra grande con su etiqueta de una palabra debajo, en una tarjeta baja. */
@Composable
private fun KpiCarretera(
    kpi: CifraFicha,
    modifier: Modifier = Modifier,
) {
    TarjetaWrc(modifier, relleno = Espacio.s) {
        Column(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                kpi.cifra,
                // Con 4 o más caracteres la cifra baja de tamaño para no salirse de su cuarto de fila.
                style = if (kpi.cifra.length <= CIFRAS_GRANDES) CifraPequena else MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                kpi.etiqueta,
                style = EtiquetaIcono,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
