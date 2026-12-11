package app.trombito.rallycopilot.data.ruta

import app.trombito.rallycopilot.domain.ritmo.factorAcotado
import app.trombito.rallycopilot.domain.ritmo.tiempoEstimadoS
import app.trombito.rallycopilot.domain.ruta.ProveedorIncidenciasRuta
import app.trombito.rallycopilot.domain.ruta.ProveedorParadasRuta
import app.trombito.rallycopilot.domain.ruta.SinIncidenciasRuta
import app.trombito.rallycopilot.domain.ruta.SinParadasRuta
import app.trombito.rallycopilot.domain.ruta.ValoracionRuta
import app.trombito.rallycopilot.motor.ruta.IncidenciaEnRuta
import app.trombito.rallycopilot.motor.ruta.PenalizacionIncidencias
import app.trombito.rallycopilot.motor.ruta.PenalizacionParadas
import app.trombito.rallycopilot.motor.ruta.PenalizacionRuta
import app.trombito.rallycopilot.motor.ruta.PerfilRitmo
import app.trombito.rallycopilot.motor.ruta.Ruta
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.util.Locale
import javax.inject.Inject

/**
 * Lo que Joan tardaría en una ruta y de dónde sale, el criterio único para elegir entre candidatas y para la ETA:
 * [ritmoS] es el tiempo con su ritmo histórico por vía y el factor personal ([factor], que corrige que Valhalla se
 * quede corto; sin ritmo de una vía, Valhalla por el factor); [paradasS] la espera esperada en semáforos, stops, cedas
 * y rotondas ya multiplicada por el factor (es lo que el factor se aprende sobre Valhalla más paradas); [incidenciasS]
 * el tiempo extra por las incidencias de la DGT; y [cortada] si hay una carretera cortada en la ruta.
 */
data class TiempoRuta(
    val ritmoS: Double,
    val factor: Double,
    val paradasS: Double,
    val incidenciasS: Double,
    val cortada: Boolean = false,
) {
    /** El tiempo personal total: la cifra con que compiten las candidatas y la que se enseña. */
    val totalS: Double get() = ritmoS + paradasS + incidenciasS

    /** Para el registro de diagnóstico: cuánto aporta cada parte (sin coordenadas). */
    fun enRegistro(): String =
        "personal_s=${ritmoS.toLong()} factor=${String.format(Locale.ROOT, "%.2f", factor)} " +
            "paradas_s=${paradasS.toLong()} incidencias_s=${incidenciasS.toLong()}" +
            if (cortada) " cortada=1" else ""
}

/**
 * Valora una ruta con el ritmo de Joan ([TiempoRuta]): `Ruta.tiempoEstimadoS` (ritmo histórico por vía y factor
 * personal), más las esperas de las paradas ([ProveedorParadasRuta], acotadas a [ESPERA_PARADAS_MS]: sin ellas a tiempo
 * cuenta 0) y las incidencias vigentes ([ProveedorIncidenciasRuta]). [ahora] da el instante con que se decide qué
 * incidencias están activas. Cruzar las incidencias con la polilínea es cálculo: va en [trabajo], no en el hilo de
 * quien llama (la vista previa pide el tiempo desde la interfaz).
 */
class ValoradorRuta internal constructor(
    private val paradas: ProveedorParadasRuta,
    private val incidencias: ProveedorIncidenciasRuta,
    private val trabajo: CoroutineDispatcher = Dispatchers.Default,
    private val ahora: () -> Instant,
) : ValoracionRuta {
    @Inject
    constructor(
        paradas: ProveedorParadasRuta,
        incidencias: ProveedorIncidenciasRuta,
    ) : this(paradas, incidencias, Dispatchers.Default, Instant::now)

    override suspend fun tiempoPersonalS(
        ruta: Ruta,
        perfil: PerfilRitmo,
    ): Double = valorar(ruta, perfil).totalS

    /** Las incidencias vigentes que tiene [ruta], con su posición en ella (vacío si no hay ninguna vigente). */
    suspend fun incidenciasEnRuta(ruta: Ruta): List<IncidenciaEnRuta> {
        val vigentes = incidencias.vigentes()
        if (vigentes.isEmpty()) return emptyList()
        return withContext(trabajo) { PenalizacionIncidencias.enRuta(ruta.puntos, vigentes, ahora()) }
    }

    /** Lo que las incidencias vigentes cuestan a [ruta]. */
    suspend fun incidencias(ruta: Ruta): PenalizacionRuta {
        val vigentes = incidencias.vigentes()
        if (vigentes.isEmpty()) return PenalizacionRuta.NINGUNA
        return withContext(trabajo) { PenalizacionIncidencias.evaluar(ruta.puntos, vigentes, ahora()) }
    }

    /** El tiempo personal de [ruta] con el [perfil] de ritmo. */
    suspend fun valorar(
        ruta: Ruta,
        perfil: PerfilRitmo,
    ): TiempoRuta {
        val factor = perfil.factorAcotado()
        val esperaS =
            withTimeoutOrNull(ESPERA_PARADAS_MS) { PenalizacionParadas.segundos(paradas.paradas(ruta), 0.0) } ?: 0.0
        val penalizacion = incidencias(ruta)
        return TiempoRuta(
            ritmoS = ruta.tiempoEstimadoS(perfil),
            factor = factor,
            paradasS = esperaS * factor,
            incidenciasS = penalizacion.segundos,
            cortada = penalizacion.corteTotal,
        )
    }

    companion object {
        /** Lo que se espera a que el proveedor dé las paradas de una candidata antes de contarla sin ellas. */
        const val ESPERA_PARADAS_MS = 1_500L

        /** Sin paradas ni incidencias: solo ritmo (valor por defecto de las pruebas y de quien no lo recibe). */
        val SOLO_RITMO = ValoradorRuta(SinParadasRuta, SinIncidenciasRuta, Dispatchers.Unconfined, Instant::now)
    }
}
