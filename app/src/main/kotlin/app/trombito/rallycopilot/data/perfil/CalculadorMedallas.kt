package app.trombito.rallycopilot.data.perfil

import app.trombito.rallycopilot.data.recorridos.Recorrido
import app.trombito.rallycopilot.data.recorridos.RepositorioRecorridos
import app.trombito.rallycopilot.domain.fuerzas.EstiloConduccion
import app.trombito.rallycopilot.domain.fuerzas.RepositorioEstilo
import app.trombito.rallycopilot.domain.perfil.CalculoMedallas
import app.trombito.rallycopilot.domain.perfil.ConduccionPerfil
import app.trombito.rallycopilot.domain.perfil.TemporadaPiloto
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

/**
 * Arma el resumen de conducción desde lo que ya hay (la temporada con sus vías, el estilo de todos los viajes y los
 * recorridos) y evalúa las medallas; sin migraciones: lo que no existe (vías sin instalar, estilo sin datos) llega
 * como null y la medalla que lo necesita no se evalúa.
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
                ConduccionPerfil(resumen, Medallas.evaluar(resumen))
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
        curvas = piloto.curvas,
        carreterasDistintas = temporada.carreterasDistintas.takeIf { piloto.vias != null },
        mejorRachaSemanas = temporada.racha.mejor,
        viajeMasLargoKm = (recorridos.maxOfOrNull { it.distanciaM } ?: 0.0) / M_POR_KM,
        viajesMadrugada = recorridos.count { HorarioViaje.esMadrugada(it.inicioMs, zona) },
        viajesNocturnos = recorridos.count { HorarioViaje.esNocturno(it.inicioMs, zona) },
        estilo = estilo?.let(::estiloResumen),
    )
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
