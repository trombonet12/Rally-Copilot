package app.trombito.rallycopilot.domain.perfil

import app.trombito.rallycopilot.motor.analisis.Temporada
import app.trombito.rallycopilot.motor.analisis.UsoVia
import app.trombito.rallycopilot.motor.perfil.ResumenVias
import kotlinx.coroutines.flow.Flow

/** Una carretera del carné: su nombre para mostrar (el `ref` o, sin él, el nombre) y en cuántos viajes se condujo. */
data class CarreteraCarne(
    val nombre: String,
    val viajes: Int,
)

/**
 * La [temporada] del piloto con su [carne] de carreteras, las más repetidas primero. Para las medallas, [vias] dice
 * por dónde conduce (null sin vías instaladas), [tramosGuardados] cuántos tramos hay guardados y [curvas] cuántas
 * curvas ha tomado en total (null si no se midieron), [horquillas] cuántas de ellas son horquillas y [aportes] lo
 * que sumó cada viaje (para el ritmo semanal de los trofeos).
 */
data class TemporadaPiloto(
    val temporada: Temporada,
    val carne: List<CarreteraCarne>,
    val vias: ResumenVias? = null,
    val tramosGuardados: Int = 0,
    val curvas: Int? = null,
    val horquillas: Int? = null,
    val aportes: List<AporteViaje> = emptyList(),
)

/** Lo que un viaje (empezado en [fechaMs], epoch ms) suma a las curvas y a las horquillas del piloto. */
data class AporteViaje(
    val fechaMs: Long,
    val curvas: Int,
    val horquillas: Int,
)

/** Cálculo de la temporada sobre los viajes terminados y las pasadas guardadas. */
interface CalculoTemporada {
    /** Emite la temporada al empezar y cada vez que cambian los viajes o las pasadas. */
    fun observar(): Flow<TemporadaPiloto>
}

/**
 * Carné de carreteras: las vías distintas de los viajes (una lista de [UsoVia] por viaje), por `ref` sin distinguir
 * mayúsculas o, sin `ref`, por nombre, con el mismo criterio que `Temporada.carreterasDistintas`. Cuenta en cuántos
 * viajes aparece cada una; orden: más viajes primero y, a igualdad, por nombre.
 */
object CarneCarreteras {
    fun de(usosPorViaje: List<List<UsoVia>>): List<CarreteraCarne> {
        val nombres = LinkedHashMap<String, String>()
        val viajes = HashMap<String, Int>()
        for (usos in usosPorViaje) {
            val delViaje = HashSet<String>()
            for (uso in usos.sortedByDescending { it.metros }) {
                val ref =
                    uso.via.ref
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                val nombre =
                    uso.via.nombre
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                val clave = ref?.let { "ref:${it.uppercase()}" } ?: nombre?.let { "nombre:${it.lowercase()}" }
                val visible = ref ?: nombre
                if (clave != null && visible != null && delViaje.add(clave)) {
                    nombres.getOrPut(clave) { visible }
                    viajes.merge(clave, 1, Int::plus)
                }
            }
        }
        return nombres
            .map { (clave, nombre) -> CarreteraCarne(nombre, viajes.getValue(clave)) }
            .sortedWith(compareByDescending<CarreteraCarne> { it.viajes }.thenBy { it.nombre.lowercase() })
    }
}
