package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.motor.notas.NotaVisible
import app.trombito.rallycopilot.ui.alertas.AlertasUiState
import app.trombito.rallycopilot.ui.alertas.BannerAlerta
import app.trombito.rallycopilot.ui.comun.BandaSinGps
import app.trombito.rallycopilot.ui.comun.BotonRedondoMapa
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.mapa.cuaderno.BotonVolverAlMapa
import app.trombito.rallycopilot.ui.mapa.cuaderno.ConduccionRoadbook
import app.trombito.rallycopilot.ui.mapa.cuaderno.CronoRoadbook
import app.trombito.rallycopilot.ui.mapa.cuaderno.CuadernoNotas
import app.trombito.rallycopilot.ui.mapa.cuaderno.ManiobraRoadbook
import app.trombito.rallycopilot.ui.navegacion.notas.NotasUiState
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas

const val ETIQUETA_NOTAS_GRANDES_BOTON = "mapa-notas-grandes-boton"
const val ETIQUETA_ROADBOOK = "mapa-roadbook"
const val ETIQUETA_ROADBOOK_VACIO = "mapa-roadbook-vacio"

private val MARGEN = 8.dp
private val HUECO = 6.dp
private val ANCHO_COLUMNA_LATERAL = 208.dp

/** El botón del panel que alterna entre el mapa y el modo de notas grandes (se recuerda en los ajustes). */
@Composable
internal fun BotonNotasGrandes(
    activo: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    etiqueta: String? = null,
) {
    val estadoBoton =
        if (activo) R.string.notas_grandes_boton_estado_activo else R.string.notas_grandes_boton_estado_inactivo
    BotonRedondoMapa(
        descripcion = stringResource(R.string.notas_grandes_boton),
        onClick = onClick,
        modifier = modifier.testTag(ETIQUETA_NOTAS_GRANDES_BOTON),
        activo = activo,
        etiqueta = etiqueta,
        descripcionEstado = stringResource(estadoBoton),
    ) { Icon(Iconos.NotasGrandes, contentDescription = null, modifier = Modifier.size(Medidas.iconoBotonMapa)) }
}

/**
 * Lo que pinta el modo de notas grandes, agrupado. [ventana] son las notas por delante que alimentan el cuaderno (más
 * que las tres de la franja pequeña); si viene vacía se usan las [notas] visibles. [conduccion] es la velocidad y el
 * límite, que siguen a la vista; [onSalirModo] vuelve al mapa; [aviso] es lo que sale en el flujo bajo la cabecera
 * (el segundo toque para terminar).
 */
@Suppress("LongParameterList") // los bloques de la pantalla, agrupados para no pasarlos uno a uno
internal class ContenidoRoadbook(
    val notas: NotasUiState,
    val guiando: EstadoNavegacion.Guiando?,
    val alertas: AlertasUiState,
    val crono: CronoEnCurso?,
    val ventana: List<NotaVisible> = emptyList(),
    val conduccion: ConduccionRoadbook = ConduccionRoadbook(),
    val onSalirModo: () -> Unit = {},
    val aviso: @Composable () -> Unit = {},
)

/**
 * Modo de solo notas en lugar del mapa: el cuaderno de copiloto ocupa casi toda la pantalla, con páginas de roadbook
 * (6 notas por página), la nota actual subrayada y las páginas que se pasan deslizando ([CuadernoNotas]). Nada
 * flota ni hay columna de botones: arriba una línea fina con la próxima maniobra, el tiempo con su delta y un botón
 * discreto para volver al mapa; abajo la velocidad y el límite. En apaisado esa línea es una columna estrecha a la
 * izquierda y el cuaderno ocupa todo el alto a su derecha. Las alertas y la falta de GPS salen sobre el cuaderno solo
 * mientras duran. Sin notas por delante dice que no hay nada que cantar.
 */
@Composable
internal fun ZonaRoadbook(
    contenido: ContenidoRoadbook,
    horizontal: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag(ETIQUETA_ROADBOOK)) {
        if (horizontal) RoadbookHorizontal(contenido) else RoadbookVertical(contenido)
    }
}

@Composable
private fun RoadbookVertical(c: ContenidoRoadbook) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = MARGEN, vertical = HUECO),
        verticalArrangement = Arrangement.spacedBy(HUECO),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MARGEN),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            c.guiando?.let { ManiobraRoadbook(it) }
            CronoRoadbook(c.crono)
            Spacer(Modifier.weight(1f))
            BotonVolverAlMapa(c.onSalirModo)
        }
        Avisos(c)
        Cuaderno(c, Modifier.weight(1f).fillMaxWidth())
        Velocidad(c)
    }
}

/** En apaisado, la cabecera es una columna estrecha a la izquierda y el cuaderno aprovecha todo el alto. */
@Composable
private fun RoadbookHorizontal(c: ContenidoRoadbook) {
    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = MARGEN, vertical = HUECO),
        horizontalArrangement = Arrangement.spacedBy(MARGEN),
    ) {
        Column(
            Modifier.width(ANCHO_COLUMNA_LATERAL).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(HUECO),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { BotonVolverAlMapa(c.onSalirModo) }
            c.guiando?.let { ManiobraRoadbook(it) }
            CronoRoadbook(c.crono)
            Spacer(Modifier.weight(1f))
            Velocidad(c)
        }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(HUECO)) {
            Avisos(c)
            Cuaderno(c, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

/** Alerta de radar o incidencia, falta de GPS y el aviso del segundo toque: en el flujo, solo mientras duran. */
@Composable
private fun Avisos(c: ContenidoRoadbook) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(HUECO)) {
        BannerAlerta(c.alertas.aviso, c.alertas.frescura, compacto = true)
        BandaSinGps()
        c.aviso()
    }
}

/** La velocidad y el límite, mínimos, siempre a la vista. */
@Composable
private fun Velocidad(c: ContenidoRoadbook) {
    val conduccion = c.conduccion
    PildoraConduccion(
        velocidadKmh = conduccion.velocidadKmh,
        limiteKmh = conduccion.limiteKmh,
        alertas = c.alertas.panel,
        sinSenal = conduccion.sinSenal,
        limiteDesconocido = conduccion.limiteDesconocido,
    )
}

@Composable
private fun Cuaderno(
    c: ContenidoRoadbook,
    modifier: Modifier,
) {
    val ventana = c.ventana.ifEmpty { c.notas.visibles }
    if (ventana.isEmpty()) {
        SinNotas(modifier)
    } else {
        CuadernoNotas(ventana, c.notas.simplificadas, modifier, c.notas.grupos)
    }
}

@Composable
private fun SinNotas(modifier: Modifier) {
    Column(
        modifier.testTag(ETIQUETA_ROADBOOK_VACIO),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Espacio.m, Alignment.CenterVertically),
    ) {
        Icon(
            Iconos.NotasGrandes,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(72.dp),
        )
        Text(
            text = stringResource(R.string.notas_grandes_vacio_titulo),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.notas_grandes_vacio_texto),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
