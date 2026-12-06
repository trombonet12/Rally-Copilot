package app.trombito.rallycopilot.ui.mapa.cuaderno

import androidx.compose.runtime.Immutable
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.NotaVisible

/** Renglones (notas) de cada página del cuaderno. */
internal const val RENGLONES_POR_PAGINA = 6

/**
 * Un renglón del cuaderno. [visible] es lo que el selector enseña ahora de ese elemento (con su distancia); es `null`
 * si ya se pasó. [actual] marca la nota que toca (la primera por delante): la que va subrayada.
 */
@Immutable
internal class EntradaCuaderno(
    val indice: Int,
    val elemento: ElementoHoja,
    val visible: NotaVisible?,
    val actual: Boolean,
)

/**
 * Une lo ya visto con la ventana de notas por delante: añade al final lo nuevo y devuelve la lista acumulada, o `null`
 * si la ventana no encaja con lo visto (otra ruta, ruta recalculada o filtro cambiado) y hay que empezar el cuaderno de
 * nuevo. Las páginas se cortan sobre esta lista, así que no se mueven mientras se conduce: la nota actual baja por la
 * página y las ya cantadas se quedan atrás, como en un cuaderno de papel.
 */
internal fun fusionarElementos(
    previos: List<ElementoHoja>,
    ventana: List<ElementoHoja>,
): List<ElementoHoja>? {
    if (ventana.isEmpty() || previos.isEmpty()) return previos.ifEmpty { ventana }
    val conocidos = previos.toHashSet()
    val ultimaM = previos.last().posicionM
    // Lo que queda por detrás de lo último visto tiene que ser algo ya visto; si no, es otro cuaderno.
    val esOtroCuaderno = ventana.any { it !in conocidos && it.posicionM < ultimaM }
    return if (esOtroCuaderno) null else previos + ventana.filter { it !in conocidos }
}

/**
 * Acumula los elementos vistos mientras el cuaderno está abierto. [generacion] sube cada vez que se empieza de nuevo
 * (ruta distinta) para que la interfaz vuelva a la página de la nota actual.
 */
internal class AcumuladorCuaderno {
    var elementos: List<ElementoHoja> = emptyList()
        private set
    var generacion: Int = 0
        private set

    fun fusionar(ventana: List<NotaVisible>): List<ElementoHoja> {
        if (ventana.isEmpty()) {
            if (elementos.isNotEmpty()) generacion++
            elementos = emptyList()
            return elementos
        }
        val nuevos = ventana.map { it.elemento }
        val fusion = fusionarElementos(elementos, nuevos)
        if (fusion == null) generacion++
        elementos = fusion ?: nuevos
        return elementos
    }
}

/** Los renglones con su estado: la nota actual es la primera de la [ventana]; lo anterior ya se ha cantado. */
internal fun entradasCuaderno(
    elementos: List<ElementoHoja>,
    ventana: List<NotaVisible>,
): List<EntradaCuaderno> {
    val porElemento = ventana.associateBy { it.elemento }
    val actual = ventana.firstOrNull()?.elemento
    return elementos.mapIndexed { i, e -> EntradaCuaderno(i, e, porElemento[e], e == actual) }
}

/** Página (empezando en 0) que contiene la nota actual; 0 si no hay. */
internal fun paginaDeLaActual(entradas: List<EntradaCuaderno>): Int =
    entradas.indexOfFirst { it.actual }.coerceAtLeast(0) / RENGLONES_POR_PAGINA

/** Número de páginas: siempre una por lo menos. */
internal fun totalPaginas(entradas: List<EntradaCuaderno>): Int =
    maxOf(1, (entradas.size + RENGLONES_POR_PAGINA - 1) / RENGLONES_POR_PAGINA)
