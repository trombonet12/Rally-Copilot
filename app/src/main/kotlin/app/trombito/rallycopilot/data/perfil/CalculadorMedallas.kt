package app.trombito.rallycopilot.data.perfil

import app.trombito.rallycopilot.data.recorridos.Recorrido
import app.trombito.rallycopilot.data.recorridos.RepositorioRecorridos
import app.trombito.rallycopilot.domain.fuerzas.EstiloConduccion
import app.trombito.rallycopilot.domain.fuerzas.RepositorioEstilo
import app.trombito.rallycopilot.domain.perfil.CalculoMedallas
import app.trombito.rallycopilot.domain.perfil.ConduccionPerfil
import app.trombito.rallycopilot.domain.perfil.TemporadaPiloto
import app.trombito.rallycopilot.motor.analisis.CategoriaHito
import app.trombito.rallycopilot.motor.perfil.EstiloResumen
import app.trombito.rallycopilot.motor.perfil.HorarioViaje
import app.trombito.rallycopilot.motor.perfil.Medallas
import app.trombito.rallycopilot.motor.perfil.ResumenConduccion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.ZoneId
import javax.inject.Inject

private const val MS_POR_HORA = 3_600_000.0
private const val M_POR_KM = 1_000.0
private const val MIN_DISTANCIA_POR_100_M = 1_000.0
private const val METROS_CIEN_KM = 100_000.0

/** Semanas completas anteriores a la actual sobre las que se mide cuánto sube cada trofeo por semana. */
internal const val SEMANAS_RITMO = 8

/**
 * Arma el resumen de conducción desde lo que ya hay (la temporada con sus vías, curvas y hitos, el estilo de todos los
 * viajes y los recorridos) y evalúa los trofeos, con las fechas de los hitos y el ritmo semanal; sin migraciones: lo
 * que no existe (vías sin instalar, estilo sin datos) llega como null y el trofeo que lo necesita sale con candado.
 */
class CalculadorMedallas
    @Inject
    constructor(
        private val estilo: RepositorioEstilo,
        private val recorridos: RepositorioRecorridos,
    ) : CalculoMedallas {
        override fun observar(
            temporada: Flow<TemporadaPiloto>,
            zona: () -> ZoneId,
        ): Flow<ConduccionPerfil> =
            combine(temporada, estilo.total(), recorridos.listar()) { piloto, estiloTotal, lista ->
                val resumen = armarResumen(piloto, estiloTotal, lista, zona())
                ConduccionPerfil(resumen, Medallas.evaluar(resumen, piloto.temporada.hitos))
            }
    }

internal fun armarResumen(
    piloto: TemporadaPiloto,
    estilo: EstiloConduccion?,
    recorridos: List<Recorrido>,
    zona: ZoneId,
): ResumenConduccion {
    val temporada = piloto.temporada
    return ResumenConduccion(
        kmTotales = temporada.kmTotales,
        viajes = temporada.viajes,
        horas = recorridos.sumOf { (it.finMs - it.inicioMs).coerceAtLeast(0L) } / MS_POR_HORA,
        vias = piloto.vias,
        tramos = piloto.tramosGuardados,
        records = temporada.records.size,
        // Sin curvas tomadas no se midieron (rectas o sin vías): el trofeo sale con candado, no al 0 %.
        curvas = piloto.curvas?.takeIf { it > 0 },
        horquillas = piloto.horquillas?.takeIf { (piloto.curvas ?: 0) > 0 },
        carreterasDistintas = temporada.carreterasDistintas.takeIf { piloto.vias != null },
        mejorRachaSemanas = temporada.racha.mejor,
        viajeMasLargoKm = (recorridos.maxOfOrNull { it.distanciaM } ?: 0.0) / M_POR_KM,
        viajesMadrugada = recorridos.count { HorarioViaje.esMadrugada(it.inicioMs, zona) },
        viajesNocturnos = recorridos.count { HorarioViaje.esNocturno(it.inicioMs, zona) },
        estilo = estilo?.let(::estiloResumen),
        ritmoSemanal = ritmoSemanal(piloto, recorridos, zona),
        historial = historialDe(piloto, recorridos),
    )
}

/**
 * Lo acumulado por trofeo en cada fecha, para saber cuándo se alcanzó cada nivel aunque no coincida con un hito: km,
 * curvas, horquillas, carreteras y racha salen de la temporada; horas, viajes y récords, de recorridos y pasadas.
 */
internal fun historialDe(
    piloto: TemporadaPiloto,
    recorridos: List<Recorrido>,
): Map<String, List<Pair<Long, Double>>> {
    val serie = piloto.temporada.historial
    val ordenados = recorridos.sortedBy { it.inicioMs }
    var horas = 0.0
    val horasAcumuladas =
        ordenados.map {
            horas += (it.finMs - it.inicioMs).coerceAtLeast(0L) / MS_POR_HORA
            it.finMs to horas
        }
    return buildMap {
        serie[CategoriaHito.KM]?.let { put("kilometros", it) }
        serie[CategoriaHito.CURVAS]?.let { put("cazacurvas", it) }
        serie[CategoriaHito.HORQUILLAS]?.let { put("horquillas", it) }
        serie[CategoriaHito.CARRETERAS]?.let { put("explorador", it) }
        serie[CategoriaHito.RACHA]?.let { put("constancia", it) }
        put("horas_de_vuelo", horasAcumuladas)
        put("habitual", ordenados.mapIndexed { i, r -> r.inicioMs to (i + 1).toDouble() })
        put(
            "record_man",
            piloto.temporada.records
                .map { it.fechaMs }
                .sorted()
                .mapIndexed { i, ms -> ms to (i + 1.0) },
        )
    }
}

/**
 * Cuánto sube cada trofeo por semana: lo ganado en las últimas [SEMANAS_RITMO] semanas completas (o en las que haya,
 * y en la semana en curso si es la única) entre las semanas de la ventana. Sale de la temporada, los aportes de cada
 * viaje y los recorridos, sin reprocesar nada. Solo los trofeos que acumulan (no «Viaje largo», ni «Explorador», ni
 * «Tramos», que no tienen fecha por viaje); la constancia sube una semana por semana mientras la racha viva sea la
 * mejor. Sin entrada, el trofeo no sube con el ritmo actual.
 */
internal fun ritmoSemanal(
    piloto: TemporadaPiloto,
    recorridos: List<Recorrido>,
    zona: ZoneId,
): Map<String, Double> {
    val temporada = piloto.temporada
    val semanas = temporada.kmPorSemana.let { if (it.size > 1) it.dropLast(1) else it }.takeLast(SEMANAS_RITMO)
    if (semanas.isEmpty()) return emptyMap()
    val desde =
        semanas
            .first()
            .lunes
            .atStartOfDay(zona)
            .toInstant()
            .toEpochMilli()
    val hasta =
        semanas
            .last()
            .lunes
            .plusWeeks(1)
            .atStartOfDay(zona)
            .toInstant()
            .toEpochMilli()
    val enVentana = { ms: Long -> ms in desde until hasta }
    val n = semanas.size.toDouble()
    val aportes = piloto.aportes.filter { enVentana(it.fechaMs) }
    val ritmos =
        mapOf(
            "kilometros" to semanas.sumOf { it.km },
            "horas_de_vuelo" to
                recorridos.filter { enVentana(it.inicioMs) }.sumOf { (it.finMs - it.inicioMs).coerceAtLeast(0L) } /
                MS_POR_HORA,
            "habitual" to semanas.sumOf { it.viajes }.toDouble(),
            "cazacurvas" to aportes.sumOf { it.curvas }.toDouble(),
            "horquillas" to aportes.sumOf { it.horquillas }.toDouble(),
            "record_man" to temporada.records.count { enVentana(it.fechaMs) }.toDouble(),
        ).mapValues { (_, total) -> total / n }.toMutableMap()
    if (temporada.racha.actual > 0 && temporada.racha.actual == temporada.racha.mejor) ritmos["constancia"] = 1.0
    return ritmos.filterValues { it > 0.0 }
}

private fun porCien(
    eventos: Int,
    distanciaM: Double,
): Double? = if (distanciaM < MIN_DISTANCIA_POR_100_M) null else eventos * METROS_CIEN_KM / distanciaM

private fun estiloResumen(estilo: EstiloConduccion) =
    EstiloResumen(
        km = estilo.distanciaM / M_POR_KM,
        suavidad = estilo.suavidad,
        maxLateralG = estilo.maxLateralG,
        maxFrenadaG = estilo.maxFrenadaG,
        maxAceleracionG = estilo.maxAceleracionG,
        frenadasPor100Km = porCien(estilo.frenadasBruscas, estilo.distanciaM),
        aceleracionesPor100Km = porCien(estilo.aceleracionesBruscas, estilo.distanciaM),
        curvasPor100Km = porCien(estilo.curvasBruscas, estilo.distanciaM),
        fraccionSobreLimite = estilo.fraccionSobreLimite,
        excesoMedioKmh = estilo.excesoMedioKmh,
    )
