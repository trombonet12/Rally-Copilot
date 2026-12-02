package app.trombito.rallycopilot.ui.comunidad

import android.database.sqlite.SQLiteException
import androidx.compose.runtime.Immutable
import app.trombito.rallycopilot.domain.comunidad.ClasificacionCelda
import app.trombito.rallycopilot.domain.comunidad.Grupo
import app.trombito.rallycopilot.domain.comunidad.PuestoCelda
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * Qué tramos de la rejilla cubre un tramo guardado o un viaje. Lo implementa la capa de datos (la rejilla y las
 * pasadas por celda viven allí); la interfaz solo necesita los ids de celda para pedir su clasificación al grupo.
 */
interface CeldasCubiertas {
    /**
     * Ids de las celdas que cubre el tramo guardado [tramoId] (un tramo de vía las recorre entero). Lista vacía si no
     * coincide con ninguna; null si la rejilla no está descargada.
     */
    suspend fun deTramo(tramoId: String): List<String>?

    /**
     * Ids de las celdas que el viaje [recorridoId] recorrió de principio a fin (las que tienen pasada propia). Lista
     * vacía si no recorrió ninguna; null si la rejilla no está descargada.
     */
    suspend fun deViaje(recorridoId: Long): List<String>?
}

/** Un grupo con la clasificación de las celdas que interesan (solo las que tienen algún tiempo). */
@Immutable
data class GrupoConClasificacion(
    val grupo: Grupo,
    val celdas: List<ClasificacionCelda>,
)

/**
 * La clasificación de un grupo en las celdas de un tramo o de un viaje. [sinRejilla] es verdad si no se puede saber qué
 * celdas son (rejilla sin descargar); [yoAutor] es el piloto de este móvil, para resaltar su fila. [rivales] son los
 * rivales fijados («Correr contra él»): el autor de cada [claveRival]. Sin grupos o sin tiempos, [grupos] queda vacío y
 * no hay nada que enseñar ([visible]).
 */
@Immutable
data class ClasificacionUiState(
    val cargando: Boolean = true,
    val sinRejilla: Boolean = false,
    val yoAutor: String? = null,
    val grupos: List<GrupoConClasificacion> = emptyList(),
    val rivales: Map<String, String> = emptyMap(),
) {
    /** Hay algo que enseñar: el aviso de rejilla sin descargar o alguna clasificación. */
    val visible: Boolean get() = !cargando && (sinRejilla || grupos.isNotEmpty())
}

/**
 * Junta lo que responde el repositorio celda a celda (un mapa grupo → clasificación por celda) en una lista por grupo,
 * en el orden en que aparecen, descartando las clasificaciones sin ningún puesto.
 */
fun agruparPorGrupo(porCelda: List<Map<Grupo, ClasificacionCelda>>): List<GrupoConClasificacion> {
    val celdasDe = LinkedHashMap<String, MutableList<ClasificacionCelda>>()
    val grupos = LinkedHashMap<String, Grupo>()
    porCelda.forEach { mapa ->
        mapa.forEach { (grupo, clasificacion) ->
            if (clasificacion.puestos.isNotEmpty()) {
                grupos.getOrPut(grupo.id) { grupo }
                celdasDe.getOrPut(grupo.id) { mutableListOf() } += clasificacion
            }
        }
    }
    return grupos.map { (id, grupo) -> GrupoConClasificacion(grupo, celdasDe.getValue(id)) }
}

/** Lo que cuenta el resumen de un viaje de un grupo: mis puestos en las celdas recorridas y en cuántas lidero. */
@Immutable
data class PuestoEnViaje(
    val grupo: Grupo,
    val filas: List<FilaPuestoViaje>,
) {
    /** En cuántas de las celdas recorridas voy el primero. */
    val lidero: Int get() = filas.count { it.mio.puesto == 1 }
}

/** Mi puesto [mio] en la clasificación [celda]. */
@Immutable
data class FilaPuestoViaje(
    val celda: ClasificacionCelda,
    val mio: PuestoCelda,
)

/** Mis puestos en cada grupo, solo en los que tengo tiempo en alguna celda recorrida. */
fun puestosEnViaje(
    grupos: List<GrupoConClasificacion>,
    yoAutor: String?,
): List<PuestoEnViaje> {
    if (yoAutor == null) return emptyList()
    return grupos.mapNotNull { conjunto ->
        val filas =
            conjunto.celdas.mapNotNull { celda ->
                celda.puestos.firstOrNull { it.miembro.autor == yoAutor }?.let { FilaPuestoViaje(celda, it) }
            }
        if (filas.isEmpty()) null else PuestoEnViaje(conjunto.grupo, filas)
    }
}

private fun esFalloDeLectura(fallo: Throwable) =
    fallo is SQLiteException || fallo is IOException || fallo is IllegalStateException

/**
 * Observa la clasificación de las celdas que devuelve [celdas] en todos mis grupos. Si [celdas] es null, avisa de la
 * rejilla sin descargar; si es vacía, no hay nada que enseñar. Un fallo de lectura se trata como «nada que enseñar»:
 * es información de apoyo y no debe romper la pantalla en la que va.
 */
internal fun clasificacionDe(
    repositorio: RepositorioComunidad,
    rivales: Flow<Map<String, String>> = flowOf(emptyMap()),
    celdas: suspend () -> List<String>?,
): Flow<ClasificacionUiState> =
    flow {
        val ids = celdas()
        when {
            ids == null -> {
                emit(ClasificacionUiState(cargando = false, sinRejilla = true))
            }

            ids.isEmpty() -> {
                emit(ClasificacionUiState(cargando = false))
            }

            else -> {
                val porCelda = combine(ids.map { repositorio.clasificacion(it) }) { it.toList() }
                val yo = repositorio.estado.map { it.yo?.autor }
                emitAll(
                    combine(yo, porCelda, rivales) { autor, lista, fijados ->
                        ClasificacionUiState(
                            cargando = false,
                            yoAutor = autor,
                            grupos = agruparPorGrupo(lista),
                            rivales = fijados,
                        )
                    },
                )
            }
        }
    }.catch { fallo ->
        if (esFalloDeLectura(fallo)) emit(ClasificacionUiState(cargando = false)) else throw fallo
    }
