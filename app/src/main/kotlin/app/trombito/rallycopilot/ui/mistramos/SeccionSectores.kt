package app.trombito.rallycopilot.ui.mistramos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.tramos.ResumenTramo
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TarjetaDato
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Rotulo
import app.trombito.rallycopilot.ui.theme.Titulo
import app.trombito.rallycopilot.ui.tramos.descripcionTiempo
import app.trombito.rallycopilot.ui.tramos.formatearTiempo

const val ETIQUETA_DETALLE_IDEAL = "detalle-ideal"
const val ETIQUETA_DETALLE_PASADAS_SECTOR = "detalle-pasadas-sector"
const val ETIQUETA_SECTORES_TITULO = "detalle-sectores-titulo"

/** Fila de un sector: `detalle-sector-0`, `detalle-sector-1`… */
const val ETIQUETA_SECTOR_FILA_PREFIJO = "detalle-sector-"

private const val METROS_KM = 1000.0
private val ALTO_FILA_SECTOR = 56.dp
private val CifraSector = Rotulo.copy(fontSize = 20.sp, lineHeight = 24.sp, letterSpacing = 0.sp)

/** Dos datos de un tramo que ha crecido y no tiene pasada completa: el tiempo ideal («≈») y sus pasadas de sector. */
@Composable
internal fun MedidasSectores(tramo: ResumenTramo) {
    val sinDato = stringResource(R.string.mistramos_sin_tiempo)
    val recursos = LocalContext.current.resources
    val ideal = tramo.idealMs
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Espacio.s)) {
        TarjetaDato(
            cifra = ideal?.let { stringResource(R.string.mistramos_tiempo_ideal, formatearTiempo(it)) } ?: sinDato,
            etiqueta = stringResource(R.string.detalle_ideal),
            modifier =
                Modifier.weight(1f).testTag(ETIQUETA_DETALLE_IDEAL).semantics {
                    if (ideal != null) {
                        contentDescription =
                            recursos.getString(
                                R.string.mistramos_tiempo_ideal_descripcion,
                                descripcionTiempo(recursos, ideal),
                            )
                    }
                },
            icono = Iconos.Cronometro,
        )
        TarjetaDato(
            cifra = tramo.pasadasSector.toString(),
            etiqueta = stringResource(R.string.detalle_pasadas_sector),
            modifier = Modifier.weight(1f).testTag(ETIQUETA_DETALLE_PASADAS_SECTOR),
            icono = Iconos.Bandera,
        )
    }
}

/** La sección «Récords por sector»: título y una tarjeta por sector; con la lista vacía no añade nada. */
fun LazyListScope.seccionSectores(sectores: List<FilaSector>) {
    if (sectores.isEmpty()) return
    item(key = "sectores-titulo") {
        Text(
            text = stringResource(R.string.detalle_sectores_titulo),
            style = Titulo,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = Espacio.s).testTag(ETIQUETA_SECTORES_TITULO).semantics { heading() },
        )
    }
    items(sectores, key = { "sector-${it.indice}" }) { fila -> TarjetaSector(fila) }
}

/** «km 20,1 → 22,5», su mejor tiempo y cuántas veces se ha pasado por él. */
@Composable
private fun TarjetaSector(fila: FilaSector) {
    val recursos = LocalContext.current.resources
    val desde = FormatoEs.decimal(fila.desdeKm ?: (fila.desdeM / METROS_KM))
    val hasta = FormatoEs.decimal(fila.hastaKm ?: (fila.hastaM / METROS_KM))
    val rango = stringResource(R.string.detalle_subtramo_rango, desde, hasta)
    val pasadas = pluralStringResource(R.plurals.mistramos_pasadas_sector, fila.pasadas, fila.pasadas)
    val descripcion =
        recursos.getString(
            R.string.detalle_sector_descripcion,
            desde,
            hasta,
            descripcionTiempo(recursos, fila.mejorMs),
            pasadas,
        )
    TarjetaWrc(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = ALTO_FILA_SECTOR)
                .testTag(ETIQUETA_SECTOR_FILA_PREFIJO + fila.indice)
                .clearAndSetSemantics { contentDescription = descripcion },
        relleno = Espacio.m,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espacio.s)) {
            Column(Modifier.weight(1f)) {
                Text(text = pasadas, style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = rango,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = formatearTiempo(fila.mejorMs),
                style = CifraSector,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
