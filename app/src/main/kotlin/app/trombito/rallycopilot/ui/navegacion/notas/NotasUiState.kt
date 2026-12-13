package app.trombito.rallycopilot.ui.navegacion.notas

import androidx.compose.runtime.Immutable
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.GrupoAvisos
import app.trombito.rallycopilot.motor.notas.GruposAvisos
import app.trombito.rallycopilot.motor.notas.NotaVisible

/**
 * Lo que enseña la franja de notas: los próximos elementos de la hoja (el primero se pinta grande) y si las notas van
 * simplificadas (CERRADA / MEDIA / SUAVE en vez del grado). Vacío = no hay franja. [enPausa]: el copiloto no canta
 * notas nuevas porque no se fía de la posición; la franja lo indica con un rótulo discreto. [cuaderno] son más
 * notas por delante (hasta 12) para las páginas del modo de notas grandes. [grupos]: los avisos sueltos seguidos del
 * mismo tipo van en una sola nota («3 resaltos»); está indexado por su primer aviso, que es el único que queda en
 * [visibles] y [cuaderno].
 */
@Immutable
data class NotasUiState(
    val visibles: List<NotaVisible> = emptyList(),
    val cuaderno: List<NotaVisible> = emptyList(),
    val simplificadas: Boolean = false,
    val enPausa: Boolean = false,
    val grupos: Map<ElementoHoja, GrupoAvisos> = emptyMap(),
)

/**
 * Junta en una sola nota los grupos de avisos de [delante] (los elementos de [hoja] que vienen ahora): se queda el
 * primer aviso de cada grupo y se quitan los demás. Devuelve la lista resultante y los grupos por su primer aviso.
 */
internal fun agruparAvisos(
    hoja: List<ElementoHoja>,
    delante: List<NotaVisible>,
): Pair<List<NotaVisible>, Map<ElementoHoja, GrupoAvisos>> {
    val grupos = LinkedHashMap<ElementoHoja, GrupoAvisos>()
    val lista =
        delante.filter { visible ->
            val aviso = visible.elemento as? ElementoHoja.DeAviso
            val grupo = aviso?.let { GruposAvisos.deAviso(hoja, it) }
            when {
                grupo == null -> true
                grupo.primero == aviso -> true.also { grupos[aviso] = grupo }
                else -> false
            }
        }
    return lista to grupos
}
