package app.trombito.rallycopilot.ui.mapasoffline

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.region.EstadoRegion
import app.trombito.rallycopilot.domain.region.EstadoRegiones
import app.trombito.rallycopilot.ui.comun.FilaWrc
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.comun.HojaInferiorWrc
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Radios
import java.text.Collator
import java.util.Locale

const val ETIQUETA_REGIONES = "mapas-regiones"
const val ETIQUETA_REGIONES_MAPA = "mapas-regiones-mapa"
const val ETIQUETA_REGIONES_LISTA = "mapas-regiones-lista"
const val ETIQUETA_REGION_PREFIJO = "mapas-region-"
const val ETIQUETA_REGION_HOJA = "mapas-region-hoja"
const val ETIQUETA_REGION_DESCARGAR = "mapas-region-descargar"
const val ETIQUETA_REGION_ACTUALIZAR = "mapas-region-actualizar"
const val ETIQUETA_REGION_BORRAR = "mapas-region-borrar"
const val ETIQUETA_REGION_BORRAR_CONFIRMAR = "mapas-region-borrar-confirmar"
const val ETIQUETA_REGION_PROGRESO = "mapas-region-progreso"
const val ETIQUETA_REGION_PREPARANDO = "mapas-region-preparando"
const val ETIQUETA_REGIONES_BUSCANDO = "mapas-regiones-buscando"
const val ETIQUETA_REGIONES_ERROR = "mapas-regiones-error"
const val ETIQUETA_REGIONES_REINTENTAR = "mapas-regiones-reintentar"

private const val RELACION_MAPA = 1.2f
private val PUNTO_LEYENDA = 12.dp
private val ICONO_BOTON = 20.dp
private const val ALPHA_PRONTO = 0.5f

/** Cómo se pinta el mapa de comunidades (regiones, elegida, toque, modificador): slot para probar sin MapLibre. */
typealias ContenidoMapaRegiones =
    @Composable (List<EstadoRegion>, String?, (String?) -> Unit, Modifier) -> Unit

/** El mapa de verdad ([MapaRegiones]). */
internal val MapaRegionesReal: ContenidoMapaRegiones = { regiones, elegida, onToque, modificador ->
    MapaRegiones(regiones, elegida, onToque, modificador)
}

/** El texto que dice en qué estado está una comunidad (el mismo en la lista y en la hoja). */
@Composable
internal fun textoEstadoRegion(region: EstadoRegion): String {
    val tamano = FormatoEs.tamano(region.bytes)
    return when (region.estadoVisual()) {
        EstadoVisualRegion.DESCARGANDO -> {
            region.porcentaje()?.let { stringResource(R.string.regiones_estado_descargando, it) }
                ?: stringResource(R.string.regiones_estado_descargando_sin_total)
        }

        EstadoVisualRegion.ACTUALIZABLE -> {
            stringResource(R.string.regiones_estado_actualizable, tamano)
        }

        EstadoVisualRegion.INSTALADA -> {
            stringResource(R.string.regiones_estado_instalada, tamano)
        }

        EstadoVisualRegion.NO_INSTALADA -> {
            stringResource(R.string.regiones_estado_no_instalada, tamano)
        }

        EstadoVisualRegion.PRONTO -> {
            stringResource(R.string.regiones_estado_pronto)
        }
    }
}

/**
 * «Regiones»: el mapa de España donde cada comunidad se pinta según su estado y se elige tocándola, la leyenda y,
 * debajo, la lista con lo mismo para TalkBack. Elegir una comunidad (en el mapa o en la lista) abre una hoja con su
 * tamaño (datos y relieve opcional) y Descargar / Actualizar / Borrar. Sin regiones (aún no hay `regiones.json`) la
 * sección sigue ahí: «Buscando regiones…» mientras se baja el índice, o el error con «Reintentar» si no se pudo.
 */
@Composable
internal fun SeccionRegiones(
    estado: EstadoRegiones,
    acciones: AccionesMapasOffline,
    mapa: ContenidoMapaRegiones,
) {
    val regiones = estado.regiones
    if (regiones.isEmpty()) {
        SeccionRegionesSinIndice(estado.errorIndice && !estado.buscando, acciones.onReintentarRegiones)
        return
    }
    var elegida by rememberSaveable { mutableStateOf<String?>(null) }
    var borrando by rememberSaveable { mutableStateOf<String?>(null) }
    Column(
        modifier = Modifier.fillMaxWidth().testTag(ETIQUETA_REGIONES),
        verticalArrangement = Arrangement.spacedBy(Espacio.m),
    ) {
        TarjetaWrc(Modifier.fillMaxWidth()) {
            TituloTarjeta(stringResource(R.string.regiones_titulo))
            Text(
                text = stringResource(R.string.regiones_ayuda),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Espacio.xs, bottom = Espacio.s),
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(RELACION_MAPA)
                    .clip(Radios.formaTarjeta)
                    .testTag(ETIQUETA_REGIONES_MAPA),
            ) {
                mapa(regiones, elegida, { elegida = it }, Modifier.fillMaxSize())
            }
            Leyenda(Modifier.padding(top = Espacio.s))
        }
        ListaRegiones(regiones) { elegida = it }
    }
    val actual = elegida?.let { id -> regiones.firstOrNull { it.id == id } }
    if (actual != null) {
        HojaRegion(
            region = actual,
            acciones = acciones,
            onBorrar = { borrando = actual.id },
            onCerrar = { elegida = null },
        )
    }
    val aBorrar = borrando?.let { id -> regiones.firstOrNull { it.id == id } }
    if (aBorrar != null) {
        DialogoBorrarRegion(
            region = aBorrar,
            onConfirmar = {
                borrando = null
                elegida = null
                acciones.onBorrarRegion(aBorrar.id)
            },
            onCancelar = { borrando = null },
        )
    }
}

/** La sección sin índice de regiones: la búsqueda en curso o el error con su botón para reintentar. */
@Composable
private fun SeccionRegionesSinIndice(
    conError: Boolean,
    onReintentar: () -> Unit,
) {
    TarjetaWrc(
        Modifier.fillMaxWidth().testTag(ETIQUETA_REGIONES),
        acentoRojo = conError,
    ) {
        TituloTarjeta(stringResource(R.string.regiones_titulo))
        if (conError) {
            Text(
                text = stringResource(R.string.regiones_error_indice),
                style = Cuerpo,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(vertical = Espacio.s).testTag(ETIQUETA_REGIONES_ERROR),
            )
            Button(
                onClick = onReintentar,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = Medidas.zonaTactil)
                        .testTag(ETIQUETA_REGIONES_REINTENTAR),
            ) { Text(stringResource(R.string.mapas_reintentar)) }
        } else {
            Text(
                text = stringResource(R.string.regiones_buscando),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Espacio.xs).testTag(ETIQUETA_REGIONES_BUSCANDO),
            )
        }
    }
}

/** Lista equivalente al mapa: una fila por comunidad (orden alfabético) con su estado; pulsarla abre la hoja. */
@Composable
private fun ListaRegiones(
    regiones: List<EstadoRegion>,
    onElegir: (String) -> Unit,
) {
    val ordenadas = regiones.sortedWith(compareBy(Collator.getInstance(Locale.forLanguageTag("es"))) { it.nombre })
    Column(
        modifier = Modifier.fillMaxWidth().testTag(ETIQUETA_REGIONES_LISTA),
        verticalArrangement = Arrangement.spacedBy(Espacio.xs),
    ) {
        ordenadas.forEach { region ->
            FilaWrc(
                titulo = region.nombre,
                detalle = textoEstadoRegion(region),
                navega = true,
                onClick = { onElegir(region.id) },
                modifier =
                    Modifier
                        .testTag(ETIQUETA_REGION_PREFIJO + region.id)
                        .alpha(if (region.disponible) 1f else ALPHA_PRONTO),
            )
        }
    }
}

/** Los cuatro colores del mapa con su significado, en dos filas. */
@Composable
private fun Leyenda(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Espacio.xs)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Espacio.m)) {
            EntradaLeyenda(EstadoVisualRegion.INSTALADA, R.string.regiones_leyenda_instalada, Modifier.weight(1f))
            EntradaLeyenda(
                EstadoVisualRegion.ACTUALIZABLE,
                R.string.regiones_leyenda_actualizable,
                Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Espacio.m)) {
            EntradaLeyenda(EstadoVisualRegion.DESCARGANDO, R.string.regiones_leyenda_descargando, Modifier.weight(1f))
            EntradaLeyenda(
                EstadoVisualRegion.NO_INSTALADA,
                R.string.regiones_leyenda_no_instalada,
                Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun EntradaLeyenda(
    estado: EstadoVisualRegion,
    texto: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        Box(Modifier.size(PUNTO_LEYENDA).background(Color(colorDe(estado)), CircleShape))
        Text(stringResource(texto), style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** La hoja de una comunidad: nombre, estado, tamaños y las acciones que tocan. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HojaRegion(
    region: EstadoRegion,
    acciones: AccionesMapasOffline,
    onBorrar: () -> Unit,
    onCerrar: () -> Unit,
) {
    val descripcion = stringResource(R.string.regiones_hoja_descripcion, region.nombre)
    ModalBottomSheet(
        onDismissRequest = onCerrar,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.testTag(ETIQUETA_REGION_HOJA).semantics { contentDescription = descripcion },
        sheetMaxWidth = Dp.Unspecified,
        shape = Radios.formaHoja,
        containerColor = Color.Transparent,
        dragHandle = null,
    ) {
        HojaInferiorWrc {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
                Text(
                    text = region.nombre,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Text(textoEstadoRegion(region), style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (region.disponible) {
                    FilaTamano(R.string.regiones_hoja_datos, region.bytes)
                    if (region.bytesRelieve > 0) FilaTamano(R.string.regiones_hoja_relieve, region.bytesRelieve)
                    AccionesRegion(region, acciones, onBorrar)
                } else {
                    Text(
                        text = stringResource(R.string.regiones_hoja_preparando),
                        style = Cuerpo,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag(ETIQUETA_REGION_PREPARANDO),
                    )
                }
            }
        }
    }
}

@Composable
private fun FilaTamano(
    texto: Int,
    bytes: Long,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = Medidas.zonaTactil / 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(texto),
            style = Cuerpo,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            FormatoEs.tamano(bytes),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** Con descarga en curso, la barra con el porcentaje; si no, un botón principal (Descargar o Actualizar) y Borrar. */
@Composable
private fun AccionesRegion(
    region: EstadoRegion,
    acciones: AccionesMapasOffline,
    onBorrar: () -> Unit,
) {
    val progreso = region.progreso
    if (region.descargando) {
        val porcentaje = region.porcentaje()
        val barra = Modifier.fillMaxWidth().testTag(ETIQUETA_REGION_PROGRESO)
        if (progreso == null || porcentaje == null) {
            LinearProgressIndicator(barra)
        } else {
            val estado = stringResource(R.string.regiones_hoja_progreso, porcentaje)
            LinearProgressIndicator(
                progress = { progreso.coerceIn(0f, 1f) },
                modifier = barra.semantics { stateDescription = estado },
            )
            Text(estado, style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val principal =
        when {
            !region.instalada -> ETIQUETA_REGION_DESCARGAR to R.string.regiones_descargar
            region.actualizable -> ETIQUETA_REGION_ACTUALIZAR to R.string.regiones_actualizar
            else -> null
        }
    if (principal != null) {
        Button(
            onClick = { acciones.onDescargarRegion(region.id) },
            modifier = Modifier.fillMaxWidth().heightIn(min = Medidas.zonaTactil).testTag(principal.first),
        ) {
            Icon(Iconos.Descarga, contentDescription = null, modifier = Modifier.size(ICONO_BOTON))
            Text(stringResource(principal.second), modifier = Modifier.padding(start = Espacio.s))
        }
    }
    if (region.instalada) BotonBorrar(R.string.regiones_borrar, ETIQUETA_REGION_BORRAR, onBorrar)
}

@Composable
private fun DialogoBorrarRegion(
    region: EstadoRegion,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(stringResource(R.string.regiones_borrar_titulo, region.nombre)) },
        text = { Text(stringResource(R.string.regiones_borrar_texto)) },
        confirmButton = {
            TextButton(
                onClick = onConfirmar,
                modifier = Modifier.heightIn(min = Medidas.zonaTactil).testTag(ETIQUETA_REGION_BORRAR_CONFIRMAR),
            ) { Text(stringResource(R.string.regiones_borrar_confirmar), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = {
            TextButton(onClick = onCancelar, modifier = Modifier.heightIn(min = Medidas.zonaTactil)) {
                Text(stringResource(R.string.regiones_borrar_cancelar))
            }
        },
    )
}
