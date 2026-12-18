package app.trombito.rallycopilot.ui.perfil

import app.trombito.rallycopilot.domain.perfil.AnalisisPerfil
import app.trombito.rallycopilot.domain.perfil.TableroPiloto
import app.trombito.rallycopilot.domain.perfil.TemporadaPiloto
import app.trombito.rallycopilot.motor.analisis.ResumenMes
import java.time.YearMonth

/** Lo que cuentan los kilómetros y el resto de cifras del perfil: todo el historial o solo el mes en curso. */
enum class PeriodoKpi { TODO, MES }

/**
 * Estado del perfil del piloto: el [tablero] ya calculado (cabecera, último viaje, los números de ritmo
 * y el [analisis] de actividad y curvas) y la [temporada] (null mientras se calcula, que tarda más que el tablero).
 * [error] si falló la lectura de los viajes; [temporadaError] si solo falló la de la temporada. [periodo] es lo que
 * cuentan las cifras (Todo o Este mes). [mesPoster] es el mes elegido en la hoja de compartir (null: el mes en curso).
 */
data class PerfilUiState(
    val cargando: Boolean = true,
    val error: Boolean = false,
    val tablero: TableroPiloto = TableroPiloto(),
    val temporada: TemporadaPiloto? = null,
    val temporadaError: Boolean = false,
    val periodo: PeriodoKpi = PeriodoKpi.TODO,
    val mesPoster: YearMonth? = null,
) {
    /** Sin ningún viaje terminado: el perfil empieza en el primero. */
    val vacio: Boolean get() = !cargando && !error && tablero.viajes == 0

    /** Los datos de actividad y de curvas: salidas, curvas y velocidad por grado, meses y viajes con G. */
    val analisis: AnalisisPerfil get() = tablero.analisis

    /** Los meses que se pueden compartir (los que tienen viajes y el actual), del más antiguo al más reciente. */
    val mesesPoster: List<YearMonth> get() = temporada?.temporada?.mesesConResumen.orEmpty()

    /** El resumen del mes elegido para el póster: el mes en curso si no se eligió ninguno o ya no existe. */
    val resumenPoster: ResumenMes?
        get() = temporada?.temporada?.let { t -> mesPoster?.let(t::resumenDe) ?: t.resumenMes }
}
