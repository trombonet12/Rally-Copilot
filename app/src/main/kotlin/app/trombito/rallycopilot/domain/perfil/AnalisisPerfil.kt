package app.trombito.rallycopilot.domain.perfil

import app.trombito.rallycopilot.motor.analisis.ConclusionesPiloto
import app.trombito.rallycopilot.motor.analisis.CurvasPorGrado
import app.trombito.rallycopilot.motor.analisis.Marcha
import app.trombito.rallycopilot.motor.analisis.VelocidadPorGrado
import app.trombito.rallycopilot.motor.analisis.ViajeParaFichas
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToInt

/** Franjas del día del mapa de calor, de arriba abajo: 5-11 h, 11-17 h, 17-22 h y 22-5 h. */
const val FRANJAS_CALOR = 4

/** Días de la semana del mapa de calor, de lunes a domingo. */
const val DIAS_CALOR = 7

private const val MS_POR_HORA = 3_600_000.0

/** Primera hora de la mañana (5-11 h), de la tarde-media (11-17 h), del atardecer (17-22 h) y de la noche (22-5 h). */
private const val HORA_MANANA = 5
private const val HORA_MEDIODIA = 11
private const val HORA_TARDE = 17
private const val HORA_NOCHE = 22

/**
 * Lo que conduce un [mes]: [horas] al volante, [ritmoKmh] en marcha (null con menos de
 * [ConclusionesPiloto.MIN_METROS_RITMO] en marcha o sin vías instaladas) y [curvas] tomadas.
 */
data class MesPerfil(
    val mes: YearMonth,
    val horas: Double,
    val ritmoKmh: Int?,
    val curvas: Int,
)

/**
 * Lo que el perfil dibuja además del tablero: todo es opcional y cada bloque sale solo con su dato. [salidas] son las
 * salidas por franja y día (`franja * 7 + dia`, 28 enteros, lunes primero); [curvas] y [velocidad] las curvas por grado
 * y su velocidad de paso de todos los viajes; [viajesConG] cuántos viajes tienen estilo con datos de fuerzas G (los
 * que cuentan en la suavidad y los picos); [meses] las horas, el ritmo y las curvas de cada mes con viajes, en
 * orden cronológico.
 */
data class AnalisisPerfil(
    val salidas: List<Int>? = null,
    val curvas: CurvasPorGrado? = null,
    val velocidad: VelocidadPorGrado? = null,
    val viajesConG: Int? = null,
    val meses: List<MesPerfil> = emptyList(),
) {
    init {
        require(salidas == null || salidas.size == FRANJAS_CALOR * DIAS_CALOR) { "Las salidas son 28 celdas" }
    }

    /** Lo conducido en el [mes], o null si ese mes no hubo viajes. */
    fun delMes(mes: YearMonth): MesPerfil? = meses.firstOrNull { it.mes == mes }
}

/** Cuánto duró un viaje que empezó en [inicioMs] (epoch ms). */
data class DuracionViaje(
    val inicioMs: Long,
    val duracionMs: Long,
)

/** Cálculos puros del historial para el perfil: el mapa de calor de salidas y lo conducido mes a mes. */
object AnalisisHistorial {
    /** La franja del día (0..3, ver [FRANJAS_CALOR]) a la que pertenece la [hora] (0..23). */
    fun franja(hora: Int): Int =
        when (hora) {
            in HORA_MANANA until HORA_MEDIODIA -> 0
            in HORA_MEDIODIA until HORA_TARDE -> 1
            in HORA_TARDE until HORA_NOCHE -> 2
            else -> 3
        }

    /**
     * Las 28 celdas `franja * 7 + dia` con el número de viajes que empezaron en cada una, según la [zona]; el día va de
     * 0 (lunes) a 6 (domingo).
     */
    fun salidas(
        iniciosMs: List<Long>,
        zona: ZoneId,
    ): List<Int> {
        val celdas = IntArray(FRANJAS_CALOR * DIAS_CALOR)
        for (inicio in iniciosMs) {
            val salida = Instant.ofEpochMilli(inicio).atZone(zona)
            celdas[franja(salida.hour) * DIAS_CALOR + (salida.dayOfWeek.value - 1)]++
        }
        return celdas.toList()
    }

    private class AcumuladoMes {
        var duracionMs = 0L
        var curvas = 0
        var marcha = Marcha()
    }

    /**
     * Horas, curvas y ritmo en marcha de cada mes con algún viaje. Las horas salen de [duraciones] y las curvas y el
     * ritmo de [viajes] (los viajes ya analizados); un mes solo presente en una de las dos listas sale con lo que haya.
     */
    fun meses(
        duraciones: List<DuracionViaje>,
        viajes: List<ViajeParaFichas>,
        zona: ZoneId,
    ): List<MesPerfil> {
        val porMes = sortedMapOf<YearMonth, AcumuladoMes>()

        fun deMes(inicioMs: Long) =
            porMes.getOrPut(YearMonth.from(Instant.ofEpochMilli(inicioMs).atZone(zona))) { AcumuladoMes() }

        for (d in duraciones) deMes(d.inicioMs).duracionMs += d.duracionMs.coerceAtLeast(0L)
        for (viaje in viajes) {
            val mes = deMes(viaje.inicioMs)
            mes.curvas += viaje.carreteras.curvas.total
            mes.marcha = viaje.marcha.usos.fold(mes.marcha) { suma, uso -> suma + uso.total }
        }
        return porMes.map { (mes, acumulado) ->
            val ritmo =
                acumulado.marcha.velMediaKmh
                    ?.takeIf { acumulado.marcha.metros >= ConclusionesPiloto.MIN_METROS_RITMO }
                    ?.roundToInt()
            MesPerfil(mes, acumulado.duracionMs / MS_POR_HORA, ritmo, acumulado.curvas)
        }
    }
}
