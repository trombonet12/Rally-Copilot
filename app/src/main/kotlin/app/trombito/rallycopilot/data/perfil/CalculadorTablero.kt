package app.trombito.rallycopilot.data.perfil

import app.trombito.rallycopilot.data.recorridos.Recorrido
import app.trombito.rallycopilot.data.recorridos.RepositorioRecorridos
import app.trombito.rallycopilot.domain.carreteras.CalculoCarreteras
import app.trombito.rallycopilot.domain.carreteras.MisCarreteras
import app.trombito.rallycopilot.domain.fuerzas.RepositorioEstilo
import app.trombito.rallycopilot.domain.perfil.AnalisisHistorial
import app.trombito.rallycopilot.domain.perfil.AnalisisPerfil
import app.trombito.rallycopilot.domain.perfil.CalculoTablero
import app.trombito.rallycopilot.domain.perfil.DuracionViaje
import app.trombito.rallycopilot.domain.perfil.TableroPiloto
import app.trombito.rallycopilot.domain.perfil.UltimoViaje
import app.trombito.rallycopilot.motor.analisis.ConclusionesPiloto
import app.trombito.rallycopilot.motor.analisis.PuntoTiempo
import app.trombito.rallycopilot.motor.analisis.VelocidadPorGrado
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

private const val M_POR_KM = 1_000.0

/**
 * Tablero del piloto: junta el resumen de carreteras y la marcha por vía de [CalculoCarreteras] (que ya tiene su caché
 * por recorrido) con la velocidad de paso por grado de curva, que mide aquí y guarda en caché por id de recorrido (los
 * puntos de un recorrido terminado no cambian, y no depende de las vías). Terminar un viaje más solo calcula lo nuevo.
 * Todo va en [dispatcher] (CPU).
 *
 * Entrega el ritmo en marcha y el del último viaje frente al habitual (números, no frases) y el [AnalisisPerfil]:
 * salidas por franja y día, curvas y velocidad de paso por grado, horas, ritmo y curvas de cada mes y, si hay
 * [estilo], cuántos viajes tienen estilo (datos de fuerzas G). Sale de lo que este cálculo ya tiene (caché por
 * recorrido), así que no añade lecturas de puntos.
 *
 * Los kilómetros y el nº de viajes salen de los recorridos terminados: los tramos guardados (de viaje o de vía) no se
 * suman, así que no se cuenta ningún kilómetro dos veces. La [zona] se pide en cada cálculo (franjas y meses).
 */
class CalculadorTablero(
    private val carreteras: CalculoCarreteras,
    private val recorridos: RepositorioRecorridos,
    private val dispatcher: CoroutineDispatcher,
    private val zona: () -> ZoneId = ZoneId::systemDefault,
    private val estilo: RepositorioEstilo? = null,
) : CalculoTablero {
    private val cacheGrado = ConcurrentHashMap<Long, VelocidadPorGrado>()

    /** Lo que llega de las fuentes en cada cambio: carreteras, viajes y cuántos viajes tienen estilo (fuerzas G). */
    private class Entradas(
        val misCarreteras: MisCarreteras,
        val lista: List<Recorrido>,
        val viajesConG: Int?,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observar(): Flow<TableroPiloto> =
        combine(
            carreteras.observar(),
            recorridos.listar(),
            estilo?.viajesConEstilo() ?: flowOf(null),
        ) { misCarreteras, lista, viajesConG ->
            Entradas(misCarreteras, lista, viajesConG)
        }.mapLatest { calcular(it.misCarreteras, it.lista, it.viajesConG) }
            .flowOn(dispatcher)

    private suspend fun calcular(
        misCarreteras: MisCarreteras,
        lista: List<Recorrido>,
        viajesConG: Int?,
    ): TableroPiloto {
        cacheGrado.keys.retainAll(lista.map { it.id }.toSet())
        if (lista.isEmpty()) return TableroPiloto()
        val primeroMs = lista.minOf { it.inicioMs }
        val zonaActual = zona()
        val velocidadPorGrado = VelocidadPorGrado.combinar(lista.map { velocidadPorGradoDe(it.id) })
        val ultimo = lista.first()
        return TableroPiloto(
            viajes = lista.size,
            kmTotales = lista.sumOf { it.distanciaM } / M_POR_KM,
            primerViajeMs = primeroMs,
            ultimoViaje = UltimoViaje(ultimo.id, ultimo.inicioMs, ultimo.distanciaM, ultimo.destinoNombre),
            ritmoKmh = ConclusionesPiloto.ritmoKmh(misCarreteras.velocidades),
            ritmoUltimoViaje =
                ConclusionesPiloto.ritmoUltimoViaje(misCarreteras.velocidades, misCarreteras.ultimoViaje),
            analisis = analisisDe(misCarreteras, lista, velocidadPorGrado, viajesConG, zonaActual),
        )
    }

    private fun analisisDe(
        misCarreteras: MisCarreteras,
        lista: List<Recorrido>,
        velocidadPorGrado: VelocidadPorGrado,
        viajesConG: Int?,
        zona: ZoneId,
    ): AnalisisPerfil =
        AnalisisPerfil(
            salidas = AnalisisHistorial.salidas(lista.map { it.inicioMs }, zona),
            curvas = misCarreteras.resumen.curvas.takeIf { it.total > 0 },
            velocidad = velocidadPorGrado.takeIf { it.curvas > 0 },
            viajesConG = viajesConG,
            meses =
                AnalisisHistorial.meses(
                    lista.map { DuracionViaje(it.inicioMs, it.finMs - it.inicioMs) },
                    misCarreteras.viajes,
                    zona,
                ),
        )

    private suspend fun velocidadPorGradoDe(id: Long): VelocidadPorGrado {
        currentCoroutineContext().ensureActive()
        cacheGrado[id]?.let { return it }
        val puntos = recorridos.puntos(id).map { PuntoTiempo(PuntoGeo(it.lat, it.lon), it.tiempoMs, it.velocidadMs) }
        return VelocidadPorGrado.analizar(puntos).also { cacheGrado[id] = it }
    }
}
