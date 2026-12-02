package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.comunidad.PuestoCelda
import app.trombito.rallycopilot.domain.comunidad.claveRival
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Titulo

const val ETIQUETA_FICHA_GRUPO_TITULO = "comunidad-ficha-titulo"
const val ETIQUETA_FICHA_GRUPO_SIN_REJILLA = "comunidad-ficha-sin-rejilla"
const val ETIQUETA_FICHA_GRUPO_NOMBRE_PREFIJO = "comunidad-ficha-grupo-"
const val ETIQUETA_FICHA_CELDA_PREFIJO = "comunidad-ficha-celda-"
const val ETIQUETA_RESUMEN_GRUPO_TITULO = "comunidad-resumen-titulo"
const val ETIQUETA_RESUMEN_GRUPO_PREFIJO = "comunidad-resumen-grupo-"
const val ETIQUETA_RESUMEN_GRUPO_FILA_PREFIJO = "comunidad-resumen-fila-"

/** Botón «Correr contra él» de la fila de un miembro; lleva detrás la celda, un guion y el autor. */
const val ETIQUETA_RIVAL_PREFIJO = "comunidad-rival-"

private const val MAX_FILAS_RESUMEN = 5

/**
 * La pestaña «Grupo» de la ficha de un tramo, como sección de su lista: por cada uno de mis grupos, la clasificación
 * de cada celda que cubre el tramo (los tres primeros y mi puesto aunque esté más abajo). Si la rejilla no está
 * descargada, solo un aviso; si no hay grupos ni tiempos, no añade nada. Con [alCorrerContra], cada miembro que no soy
 * yo y tiene curva en la celda ofrece «Correr contra él» (su fantasma en el mapa en lugar del líder) o, si ya es el
 * rival fijado, «Quitar».
 */
fun LazyListScope.seccionGrupoTramo(
    estado: ClasificacionUiState,
    alCorrerContra: ((celdaId: String, grupoId: String, autor: String?) -> Unit)? = null,
) {
    if (!estado.visible) return
    item(key = "grupo-titulo") {
        Text(
            text = stringResource(R.string.comunidad_ficha_titulo),
            style = Titulo,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = Espacio.s).testTag(ETIQUETA_FICHA_GRUPO_TITULO).semantics { heading() },
        )
    }
    if (estado.sinRejilla) {
        item(key = "grupo-sin-rejilla") {
            Text(
                text = stringResource(R.string.comunidad_ficha_sin_rejilla),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(ETIQUETA_FICHA_GRUPO_SIN_REJILLA),
            )
        }
        return
    }
    estado.grupos.forEach { conjunto ->
        item(key = "grupo-${conjunto.grupo.id}") {
            Text(
                text = stringResource(R.string.comunidad_ficha_grupo, conjunto.grupo.nombre),
                style = Cuerpo.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier =
                    Modifier
                        .testTag(ETIQUETA_FICHA_GRUPO_NOMBRE_PREFIJO + conjunto.grupo.id)
                        .semantics { heading() },
            )
        }
        conjunto.celdas.forEach { celda ->
            item(key = "grupo-${conjunto.grupo.id}-${celda.celdaId}") {
                TarjetaWrc(Modifier.fillMaxWidth().testTag(ETIQUETA_FICHA_CELDA_PREFIJO + celda.celdaId)) {
                    Text(
                        text = nombreDeTramo(celda),
                        style = Cuerpo.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    puestosVisibles(celda.puestos, estado.yoAutor).forEach {
                        val esYo = it.miembro.autor == estado.yoAutor
                        FilaPuesto(it, esYo = esYo)
                        if (alCorrerContra != null && !esYo && it.curva != null) {
                            val fijado =
                                estado.rivales[claveRival(celda.celdaId, conjunto.grupo.id)] == it.miembro.autor
                            BotonRival(celda.celdaId, it, fijado) { autor ->
                                alCorrerContra(celda.celdaId, conjunto.grupo.id, autor)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Tu puesto en el grupo en el resumen de un viaje, como sección de su lista: por cada grupo en el que tienes tiempo en
 * alguna celda recorrida, en cuántas lideras y, celda a celda, tu puesto y a cuánto estás del líder. No añade nada si
 * no hay ninguno (sin grupos, sin rejilla o sin celdas completas en el viaje).
 */
fun LazyListScope.seccionGrupoViaje(estado: ClasificacionUiState) {
    val puestos = puestosEnViaje(estado.grupos, estado.yoAutor)
    if (estado.cargando || puestos.isEmpty()) return
    item(key = "viaje-grupo-titulo") {
        Text(
            text = stringResource(R.string.comunidad_resumen_titulo),
            style = Titulo,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = Espacio.s).testTag(ETIQUETA_RESUMEN_GRUPO_TITULO).semantics { heading() },
        )
    }
    puestos.forEach { puesto ->
        item(key = "viaje-grupo-${puesto.grupo.id}") { TarjetaPuestoViaje(puesto) }
    }
}

@Composable
private fun TarjetaPuestoViaje(puesto: PuestoEnViaje) {
    val total = stringResource(R.string.comunidad_resumen_total, puesto.lidero, puesto.filas.size)
    val descripcion = stringResource(R.string.comunidad_resumen_descripcion, puesto.grupo.nombre, total)
    TarjetaWrc(Modifier.fillMaxWidth().testTag(ETIQUETA_RESUMEN_GRUPO_PREFIJO + puesto.grupo.id), acentoRojo = true) {
        Text(
            text = puesto.grupo.nombre,
            style = Cuerpo.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { contentDescription = descripcion },
        )
        Text(text = total, style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
        puesto.filas.take(MAX_FILAS_RESUMEN).forEachIndexed { i, fila ->
            Text(
                text = nombreDeTramo(fila.celda),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.padding(top = Espacio.s).testTag(ETIQUETA_RESUMEN_GRUPO_FILA_PREFIJO + i),
            )
            FilaPuesto(fila.mio, esYo = true)
        }
    }
}

/**
 * «Correr contra él» bajo la fila de [puesto]: fija a ese miembro como rival de la celda; si ya lo es, «Quitar» vuelve
 * al líder. [alElegir] recibe el autor a fijar o null para quitarlo.
 */
@Composable
private fun BotonRival(
    celdaId: String,
    puesto: PuestoCelda,
    fijado: Boolean,
    alElegir: (autor: String?) -> Unit,
) {
    val nombre = puesto.miembro.seudonimo
    val descripcion =
        stringResource(if (fijado) R.string.rival_descripcion_quitar else R.string.rival_descripcion_correr, nombre)
    TextButton(
        onClick = { alElegir(if (fijado) null else puesto.miembro.autor) },
        modifier =
            Modifier
                .padding(start = Espacio.m)
                .testTag(ETIQUETA_RIVAL_PREFIJO + celdaId + "-" + puesto.miembro.autor)
                .semantics { contentDescription = descripcion },
    ) {
        Text(
            text = stringResource(if (fijado) R.string.rival_quitar else R.string.rival_correr_contra),
            style = Ayuda,
        )
    }
}
