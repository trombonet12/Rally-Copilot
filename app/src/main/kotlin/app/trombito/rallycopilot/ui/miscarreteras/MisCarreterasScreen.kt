package app.trombito.rallycopilot.ui.miscarreteras

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.analisis.FichaCarretera
import app.trombito.rallycopilot.motor.analisis.OrdenCarreteras
import app.trombito.rallycopilot.ui.comun.CargandoWrc
import app.trombito.rallycopilot.ui.comun.EstadoVacioWrc
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.OpcionSegmento
import app.trombito.rallycopilot.ui.comun.PantallaWrc
import app.trombito.rallycopilot.ui.comun.SelectorSegmentadoWrc
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.VarianteVacio
import app.trombito.rallycopilot.ui.mapa.ModoCalor
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas

/** El mapa de la lista es más bajo que el de la ficha: las filas son lo que se busca. */
private val ALTO_MAPA_LISTA = 200.dp

const val ETIQUETA_CARRETERAS_VACIO = "carreteras-vacio"
const val ETIQUETA_CARRETERAS_ERROR = "carreteras-error"
const val ETIQUETA_CARRETERAS_LISTA = "carreteras-lista"
const val ETIQUETA_CARRETERAS_ORDEN = "carreteras-orden"
const val ETIQUETA_CARRETERAS_CALLES = "carreteras-calles"

/** Lo que se puede hacer en «Mis carreteras»: volver, abrir una ficha y cambiar el orden y el modo del mapa. */
@Immutable
class AccionesMisCarreteras(
    val onVolver: () -> Unit = {},
    val onFicha: (String) -> Unit = {},
    val onOrden: (OrdenCarreteras) -> Unit = {},
    val onModo: (ModoCalor) -> Unit = {},
)

/**
 * La pestaña «Mapa» de «Mis carreteras»: arriba el mapa de calor de lo conducido (por uso o por velocidad media) y
 * debajo una fila por carretera con placa, barra, kilómetros y pasadas, ordenable por uso, curvas o reciente; las
 * calles sin referencia van plegadas en «Calles · N». Cada fila abre su ficha. Cierra con las curvas por grado de todo
 * lo conducido. Con [conMarco] es una pantalla entera con su barra superior; sin él es solo el contenido, para la
 * pantalla con pestañas.
 */
@Composable
fun MisCarreterasScreen(
    estado: MisCarreterasUiState,
    acciones: AccionesMisCarreteras,
    modifier: Modifier = Modifier,
    mapa: MapaDelCalor = MapaCalorReal,
    conMarco: Boolean = true,
) {
    if (conMarco) {
        PantallaWrc(
            titulo = stringResource(R.string.carreteras_titulo),
            onVolver = acciones.onVolver,
            modifier = modifier,
        ) { CuerpoCarreteras(estado, acciones, mapa) }
    } else {
        Box(modifier.fillMaxSize()) { CuerpoCarreteras(estado, acciones, mapa) }
    }
}

@Composable
private fun CuerpoCarreteras(
    estado: MisCarreterasUiState,
    acciones: AccionesMisCarreteras,
    mapa: MapaDelCalor,
) {
    when {
        estado.cargando -> {
            CargandoWrc(stringResource(R.string.carreteras_calculando), Modifier.fillMaxSize())
        }

        estado.error -> {
            EstadoVacioWrc(
                icono = Iconos.Informacion,
                titulo = stringResource(R.string.carreteras_error_titulo),
                texto = stringResource(R.string.carreteras_error_texto),
                etiqueta = ETIQUETA_CARRETERAS_ERROR,
                variante = VarianteVacio.ERROR,
                modifier = Modifier.fillMaxSize(),
            )
        }

        estado.vacio -> {
            EstadoVacioWrc(
                icono = Iconos.Curvas,
                titulo = stringResource(R.string.carreteras_vacio_titulo),
                texto = stringResource(R.string.carreteras_vacio_texto),
                etiqueta = ETIQUETA_CARRETERAS_VACIO,
                modifier = Modifier.fillMaxSize(),
            )
        }

        else -> {
            Contenido(estado, acciones, mapa)
        }
    }
}

@Composable
private fun Contenido(
    estado: MisCarreterasUiState,
    acciones: AccionesMisCarreteras,
    mapa: MapaDelCalor,
) {
    val zona =
        DatosZonaMapa(
            modo = estado.modoCalor,
            trazos = estado.trazos,
            geoJson = estado.geoJson,
            esquinas = estado.esquinas,
            estiloMapaJson = estado.estiloMapaJson,
            hayVias = estado.hayVias,
        )
    val (carreteras, calles) = remember(estado.fichas) { separarCalles(estado.fichas) }
    var callesAbiertas by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag(ETIQUETA_CARRETERAS_LISTA),
        contentPadding = PaddingValues(Espacio.l),
        verticalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        item(key = "mapa") {
            ZonaMapaCalor(zona, acciones.onModo, mapa, Modifier.padding(bottom = Espacio.s), ALTO_MAPA_LISTA)
        }
        if (estado.fichas.isNotEmpty()) {
            item(key = "orden") { SelectorOrden(estado.orden, acciones.onOrden) }
            filasCarreteras(carreteras, estado.orden, acciones.onFicha)
            if (calles.isNotEmpty()) {
                item(key = "calles") {
                    GrupoCalles(calles.size, callesAbiertas) { callesAbiertas = !callesAbiertas }
                }
                if (callesAbiertas) filasCarreteras(calles, estado.orden, acciones.onFicha)
            }
        }
        item(key = "curvas") { TarjetaCurvasPorGrado(estado.curvas, Modifier.padding(top = Espacio.s)) }
    }
}

private fun LazyListScope.filasCarreteras(
    fichas: List<FichaCarretera>,
    orden: OrdenCarreteras,
    onFicha: (String) -> Unit,
) {
    val escala = EscalaFilas.de(fichas)
    items(fichas, key = { it.id }) { ficha ->
        TarjetaCarretera(ficha, orden, escala, onClick = { onFicha(ficha.id) })
    }
}

/** El selector de orden con un icono por opción; la cifra destacada de cada fila sigue al orden elegido. */
@Composable
private fun SelectorOrden(
    orden: OrdenCarreteras,
    onOrden: (OrdenCarreteras) -> Unit,
) {
    val opciones =
        listOf(
            OpcionSegmento(OrdenCarreteras.USO, stringResource(R.string.carreteras_orden_uso), Iconos.Regla),
            OpcionSegmento(OrdenCarreteras.CURVAS, stringResource(R.string.carreteras_orden_curvas), Iconos.Curvas),
            OpcionSegmento(
                OrdenCarreteras.RECIENTE,
                stringResource(R.string.carreteras_orden_reciente),
                Iconos.Cronometro,
            ),
        )
    SelectorSegmentadoWrc(opciones, orden, onOrden, Modifier.testTag(ETIQUETA_CARRETERAS_ORDEN))
}

/** «Calles · 30»: las vías sin referencia, plegadas al final de la lista hasta que se tocan. */
@Composable
private fun GrupoCalles(
    cuantas: Int,
    abiertas: Boolean,
    onAlternar: () -> Unit,
) {
    val estado =
        stringResource(if (abiertas) R.string.carreteras_calles_desplegadas else R.string.carreteras_calles_plegadas)
    TarjetaWrc(
        Modifier.testTag(ETIQUETA_CARRETERAS_CALLES).semantics { stateDescription = estado },
        relleno = Espacio.m,
        onClick = onAlternar,
    ) {
        Row(
            Modifier.heightIn(min = Medidas.zonaTactil - Espacio.l),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espacio.m),
        ) {
            Icon(
                if (abiertas) Iconos.ExpandirMenos else Iconos.ExpandirMas,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.carreteras_calles, cuantas),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
