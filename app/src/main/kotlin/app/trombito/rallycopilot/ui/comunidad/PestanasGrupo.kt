package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.comunidad.ResumenGrupo
import app.trombito.rallycopilot.motor.comunidad.PasadaCompartida
import app.trombito.rallycopilot.ui.comun.ChipIconoWrc
import app.trombito.rallycopilot.ui.comun.EstadoVacioWrc
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.PoseMascota
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.TrombitoAnimado
import app.trombito.rallycopilot.ui.theme.AmbarSobreCarbon
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

const val ETIQUETA_GRUPO_LEYENDA = "comunidad-grupo-leyenda"
const val ETIQUETA_GRUPO_SIN_MAPA = "comunidad-grupo-sin-mapa"
const val ETIQUETA_GRUPO_ACTIVIDAD_VACIO = "comunidad-grupo-actividad-vacio"
const val ETIQUETA_GRUPO_ACTIVIDAD = "comunidad-grupo-actividad"

private val ALTO_MINIMO_MAPA = 220.dp
private val ICONO_ESTRELLA = 20.dp
private val FORMATO_DIA = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("es-ES"))

/** El día `2026-11-20` como «20 nov 2026»; si no se entiende, tal cual. */
fun formatoDia(dia: String): String =
    try {
        LocalDate.parse(dia).format(FORMATO_DIA)
    } catch (_: DateTimeParseException) {
        dia
    }

/**
 * Pestaña «Ranking»: el mapa de la región con cada tramo con tiempos del color de su líder (tocar uno abre su
 * clasificación en una hoja) y, debajo, quién lidera cuántos. Sin tiempos, Trombito lo cuenta; con tiempos pero sin la
 * rejilla descargada (no hay mapa), la lista de tramos con su líder.
 */
@Composable
@Suppress("LongParameterList") // el grupo, quién soy, los bloqueados, el tramo abierto y su callback
internal fun PestanaRanking(
    resumen: ResumenGrupo,
    yoAutor: String?,
    bloqueados: Set<String>,
    elegida: String?,
    onElegir: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        resumen.lideres.isEmpty() -> {
            EstadoVacioWrc(
                icono = IconosComunidad.Grupo,
                titulo = stringResource(R.string.comunidad_ranking_vacio_titulo),
                texto = stringResource(R.string.comunidad_lideres_vacio),
                etiqueta = ETIQUETA_GRUPO_LIDERES_VACIO,
                ilustracion = { TrombitoAnimado(PoseMascota.BANDERA) },
                modifier = modifier,
            )
        }

        resumen.rejilla.isEmpty() -> {
            ListaLideresSinMapa(resumen, yoAutor, onElegir, modifier)
        }

        else -> {
            RankingConMapa(resumen, bloqueados, elegida, onElegir, modifier)
        }
    }
    val abierta = elegida?.let { id -> resumen.lideres.firstOrNull { it.celdaId == id } }
    if (abierta != null) HojaCeldaGrupo(abierta, yoAutor, alCerrar = { onElegir(null) })
}

@Composable
private fun RankingConMapa(
    resumen: ResumenGrupo,
    bloqueados: Set<String>,
    elegida: String?,
    onElegir: (String?) -> Unit,
    modifier: Modifier,
) {
    val celdas = remember(resumen) { celdasDelMapa(resumen) }
    val lideres = remember(resumen, bloqueados) { estadisticasMiembros(resumen, bloqueados).filter { it.lidera > 0 } }
    val acciones =
        resumen.lideres.mapNotNull { c ->
            c.puestos.firstOrNull()?.let { lider ->
                val texto = stringResource(R.string.comunidad_mapa_accion, nombreDeTramo(c), lider.miembro.seudonimo)
                AccionCelda(c.celdaId, texto)
            }
        }
    val descripcion =
        pluralStringResource(
            R.plurals.comunidad_mapa_descripcion,
            resumen.tramosConTiempos,
            resumen.tramosConTiempos,
        )
    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Espacio.m)) {
        MapaRankingGrupo(
            celdas = celdas,
            elegida = elegida,
            onCelda = onElegir,
            descripcion = descripcion,
            acciones = acciones,
            modifier = Modifier.weight(1f).fillMaxWidth().heightIn(min = ALTO_MINIMO_MAPA),
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth().testTag(ETIQUETA_GRUPO_LEYENDA),
            horizontalArrangement = Arrangement.spacedBy(Espacio.s),
        ) {
            itemsIndexed(lideres, key = { _, e -> e.miembro.autor }) { _, e ->
                ChipIconoWrc(
                    icono = Iconos.Rumbo,
                    texto = stringResource(R.string.comunidad_leyenda_lider, e.miembro.seudonimo, e.lidera),
                    tinteIcono = Color(e.miembro.color),
                )
            }
        }
    }
}

/** Sin mapa (rejilla sin descargar): una tarjeta por tramo con su líder; tocarla abre la clasificación. */
@Composable
private fun ListaLideresSinMapa(
    resumen: ResumenGrupo,
    yoAutor: String?,
    onElegir: (String?) -> Unit,
    modifier: Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag(ETIQUETA_GRUPO_SIN_MAPA),
        contentPadding = PaddingValues(vertical = Espacio.s),
        verticalArrangement = Arrangement.spacedBy(Espacio.m),
    ) {
        item(key = "aviso") {
            Text(
                text = stringResource(R.string.comunidad_ranking_sin_mapa),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        resumen.lideres.forEach { clasificacion ->
            val lider = clasificacion.puestos.firstOrNull() ?: return@forEach
            item(key = "lider-${clasificacion.celdaId}") {
                TarjetaWrc(
                    modifier = Modifier.fillMaxWidth().testTag(ETIQUETA_GRUPO_LIDER_PREFIJO + clasificacion.celdaId),
                    onClick = { onElegir(clasificacion.celdaId) },
                ) {
                    Text(
                        text = nombreDeTramo(clasificacion),
                        style = Cuerpo.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    FilaPuesto(lider, esYo = lider.miembro.autor == yoAutor)
                }
            }
        }
    }
}

/** Pestaña «Actividad»: los últimos récords del grupo, con quién, tiempo, tramo y día; marca los que son líder. */
@Composable
internal fun PestanaActividad(
    resumen: ResumenGrupo,
    modifier: Modifier = Modifier,
) {
    if (resumen.ultimos.isEmpty()) {
        EstadoVacioWrc(
            icono = IconosComunidad.Grupo,
            titulo = stringResource(R.string.comunidad_actividad_vacio_titulo),
            texto = stringResource(R.string.comunidad_actividad_vacio_texto),
            etiqueta = ETIQUETA_GRUPO_ACTIVIDAD_VACIO,
            modifier = modifier,
        )
        return
    }
    val nombres = remember(resumen) { resumen.lideres.associate { it.celdaId to it.nombre } }
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag(ETIQUETA_GRUPO_ACTIVIDAD),
        contentPadding = PaddingValues(vertical = Espacio.s),
        verticalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        itemsIndexed(resumen.ultimos, key = { i, p -> "$i-${p.celda}-${p.autor}-${p.dia}" }) { i, pasada ->
            TarjetaActividad(i, pasada, nombres[pasada.celda], esTiempoLider(pasada, resumen))
        }
    }
}

@Composable
private fun TarjetaActividad(
    indice: Int,
    pasada: PasadaCompartida,
    nombreTramo: String?,
    lider: Boolean,
) {
    val tramo = nombreTramo?.takeIf { it.isNotBlank() } ?: stringResource(R.string.comunidad_tramo_sin_nombre)
    val tiempo = FormatoEs.tiempo(pasada.totalMs)
    val dia = formatoDia(pasada.dia)
    val linea = stringResource(R.string.comunidad_ultimo_fila, pasada.seudonimo, tiempo, dia)
    val avisoLider = stringResource(R.string.comunidad_actividad_lider)
    val descripcion = if (lider) "$linea, $tramo, $avisoLider" else "$linea, $tramo"
    TarjetaWrc(Modifier.fillMaxWidth(), relleno = Espacio.m) {
        Row(
            modifier =
                Modifier
                    .testTag(ETIQUETA_GRUPO_ULTIMO_PREFIJO + indice)
                    .semantics(mergeDescendants = true) { contentDescription = descripcion },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espacio.m),
        ) {
            FlechaMiembro(pasada.color)
            Column(Modifier.weight(1f)) {
                Text(
                    text = linea,
                    style = Cuerpo.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = tramo,
                    style = Ayuda,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (lider) {
                Icon(
                    imageVector = Iconos.Estrella,
                    contentDescription = null,
                    tint = AmbarSobreCarbon,
                    modifier = Modifier.size(ICONO_ESTRELLA).clearAndSetSemantics {},
                )
            }
        }
    }
}
