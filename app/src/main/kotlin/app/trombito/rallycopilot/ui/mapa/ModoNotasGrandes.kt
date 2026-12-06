package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import app.trombito.rallycopilot.ui.mapa.cuaderno.CuadernoNotas
import app.trombito.rallycopilot.ui.navegacion.guiado.BannerGuiado
import app.trombito.rallycopilot.ui.navegacion.notas.NotasUiState
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.tramos.CronoSuperior

const val ETIQUETA_NOTAS_GRANDES_BOTON = "mapa-notas-grandes-boton"
const val ETIQUETA_ROADBOOK = "mapa-roadbook"
const val ETIQUETA_ROADBOOK_VACIO = "mapa-roadbook-vacio"

private val MARGEN = 8.dp

// Lo que ocupan la hoja de conducción (abajo) y la columna de botones (a la derecha): el roadbook no las pisa.
private val RESERVA_HOJA = 208.dp
private val RESERVA_COLUMNA = 72.dp
private val ANCHO_CABECERA_LATERAL = 320.dp

/** El botón del panel que alterna entre el mapa y el modo de notas grandes (se recuerda en los ajustes). */
@Composable
internal fun BotonNotasGrandes(
    activo: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val estadoBoton =
        if (activo) R.string.notas_grandes_boton_estado_activo else R.string.notas_grandes_boton_estado_inactivo
    BotonRedondoMapa(
        descripcion = stringResource(R.string.notas_grandes_boton),
        onClick = onClick,
        modifier = modifier.testTag(ETIQUETA_NOTAS_GRANDES_BOTON),
        activo = activo,
        descripcionEstado = stringResource(estadoBoton),
    ) { Icon(Iconos.NotasGrandes, contentDescription = null) }
}

/**
 * Lo que pinta el modo de notas grandes, agrupado. [ventana] son las notas por delante que alimentan el cuaderno (más
 * que las tres de la franja pequeña); si viene vacía se usan las [notas] visibles.
 */
internal class ContenidoRoadbook(
    val notas: NotasUiState,
    val guiando: EstadoNavegacion.Guiando?,
    val alertas: AlertasUiState,
    val crono: CronoEnCurso?,
    val sesion: SesionEnMapa = SesionEnMapa(),
    val ventana: List<NotaVisible> = emptyList(),
)

/**
 * Modo de solo notas en lugar del mapa: un cuaderno de copiloto con páginas de roadbook (6 notas por página), la nota
 * actual subrayada y las páginas que se pasan deslizando ([CuadernoNotas]). El banner de maniobra, el de alerta y el HUD
 * del cronómetro van compactos arriba (en apaisado, en una columna a la izquierda y el cuaderno a la derecha). La
 * velocidad y el límite siguen en el panel. Sin notas por delante dice que no hay nada que cantar.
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
        modifier =
            Modifier.fillMaxSize().padding(
                start = MARGEN,
                top = MARGEN,
                end = RESERVA_COLUMNA,
                bottom = RESERVA_HOJA,
            ),
        verticalArrangement = Arrangement.spacedBy(MARGEN),
    ) {
        Cabecera(c, compacto = false)
        Cuaderno(c, Modifier.weight(1f).fillMaxWidth())
    }
}

/** En apaisado la hoja de conducción solo ocupa abajo a la izquierda: el cuaderno aprovecha todo el alto a su derecha. */
@Composable
private fun RoadbookHorizontal(c: ContenidoRoadbook) {
    Row(
        modifier =
            Modifier.fillMaxSize().padding(
                start = MARGEN,
                top = MARGEN,
                end = RESERVA_COLUMNA,
                bottom = MARGEN,
            ),
        horizontalArrangement = Arrangement.spacedBy(MARGEN),
    ) {
        Column(Modifier.width(ANCHO_CABECERA_LATERAL).fillMaxHeight().padding(bottom = RESERVA_HOJA - MARGEN)) {
            Cabecera(c, compacto = true)
        }
        Cuaderno(c, Modifier.weight(1f).fillMaxHeight())
    }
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
        CuadernoNotas(ventana, c.notas.simplificadas, modifier)
    }
}

/** Maniobra, alerta y cronómetro, compactos. */
@Composable
private fun Cabecera(
    c: ContenidoRoadbook,
    compacto: Boolean,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MARGEN)) {
        SesionCompacta(c.sesion)
        c.guiando?.let { BannerGuiado(it, compacto = true) }
        BannerAlerta(c.alertas.aviso, c.alertas.frescura, compacto = true)
        BandaSinGps()
        CronoSuperior(c.crono, compacto = compacto || c.guiando != null)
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
