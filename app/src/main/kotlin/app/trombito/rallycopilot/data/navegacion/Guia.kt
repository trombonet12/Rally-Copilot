package app.trombito.rallycopilot.data.navegacion

import app.trombito.rallycopilot.domain.navegacion.Destino
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.ritmo.factorAcotado
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.Rumbo
import app.trombito.rallycopilot.motor.ruta.AjusteTiempo
import app.trombito.rallycopilot.motor.ruta.DetectorSalidaRuta
import app.trombito.rallycopilot.motor.ruta.EstadoRuta
import app.trombito.rallycopilot.motor.ruta.EstimadorLlegada
import app.trombito.rallycopilot.motor.ruta.FrenoRecalculo
import app.trombito.rallycopilot.motor.ruta.IncidenciaEnRuta
import app.trombito.rallycopilot.motor.ruta.ParadaEnRuta
import app.trombito.rallycopilot.motor.ruta.PenalizacionIncidencias
import app.trombito.rallycopilot.motor.ruta.PenalizacionParadas
import app.trombito.rallycopilot.motor.ruta.PerfilRitmo
import app.trombito.rallycopilot.motor.ruta.RitmoViaje
import app.trombito.rallycopilot.motor.ruta.Ruta
import app.trombito.rallycopilot.motor.ruta.SeguidorRuta
import app.trombito.rallycopilot.motor.velocidad.MS_POR_S
import app.trombito.rallycopilot.motor.voz.AvisosManiobra
import kotlinx.coroutines.Job
import kotlin.math.roundToLong

/**
 * Los puntos de paso de «Tu camino» (o de su aproximación) que quedan por alcanzar, en orden; vacío si la guía no va
 * por él. Los escribe la corrutina de la conducción y los lee la del recálculo: la lista es inmutable y se sustituye
 * entera.
 */
internal class ViasPendientes(
    inicial: List<PuntoGeo>,
) {
    @Volatile
    var puntos: List<PuntoGeo> = inicial

    /** El coche pasó por un punto de paso: él y los anteriores dejan de estar pendientes. */
    fun alcanzada(punto: PuntoGeo) {
        val i = puntos.indexOfFirst { punto.distanciaA(it) <= RADIO_ALCANZADA_M }
        if (i >= 0) puntos = puntos.drop(i + 1)
    }

    /**
     * Los pendientes que quedan por delante de [origen]: con rumbo, los que no están a más de [ANGULO_DELANTE_GRADOS]
     * de él; sin rumbo (parado), desde el más cercano en adelante (los de detrás no se vuelven a pedir). Los que están
     * encima ya se dan por alcanzados.
     */
    fun porDelante(
        origen: PuntoGeo,
        rumbo: Double?,
    ): List<PuntoGeo> {
        val actuales = puntos
        val desde = if (rumbo == null) actuales.indices.minByOrNull { origen.distanciaA(actuales[it]) } ?: 0 else 0
        return actuales.drop(desde).filter { via ->
            val giro = rumbo?.let { Rumbo.diferencia(it, Rumbo.entre(origen, via)) } ?: 0.0
            giro <= ANGULO_DELANTE_GRADOS && origen.distanciaA(via) > RADIO_ALCANZADA_M
        }
    }

    companion object {
        /** A esta distancia (m) de un punto de paso de «Tu camino» se da por alcanzado. */
        const val RADIO_ALCANZADA_M = 80.0

        /** Un punto de paso queda «por delante» si su rumbo difiere como mucho esto (grados) del del coche. */
        const val ANGULO_DELANTE_GRADOS = 100.0
    }
}

/** Dónde estaba el conductor en la fijación anterior: progreso, instante monótono y tiempo estimado que quedaba. */
private class ReferenciaRitmo(
    val progresoM: Double,
    val instanteMs: Long,
    val restanteS: Double,
)

/**
 * El estado de un guiado: destino y paradas que se quieren frente a los de la ruta vigente, el seguimiento de la ruta y
 * el tiempo que queda (ritmo aprendido, esperas de las paradas, incidencias de la DGT y ritmo del viaje).
 */
internal class Guia(
    solicitud: SolicitudNavegacion.Guiada,
    /** Espaciado y arranque de los recálculos automáticos; vive lo que el guiado (no se reinicia con cada ruta). */
    val freno: FrenoRecalculo,
) {
    /** Destino final que se quiere; con un cambio en marcha difiere del de la ruta hasta que se recalcula. */
    var destino = solicitud.destino

    /** Destino final al que lleva [ruta]. */
    var destinoEnRuta = solicitud.destino
    val perfil = solicitud.perfil
    var ruta: Ruta = solicitud.ruta

    /** Paradas pendientes que se quieren (las que enseña la UI); con una edición en marcha difieren de la ruta. */
    var paradas: List<Destino> = solicitud.paradas.take(ruta.indicesParadas.size)

    /** Paradas pendientes que [ruta] realmente incluye. */
    var paradasEnRuta: List<Destino> = paradas
    var paradasHechas = 0
    var alcanzadasEnRuta = 0

    /** Puntos de paso de «Tu camino» que quedan; los recálculos conservan los que queden por delante. */
    val vias = ViasPendientes(solicitud.pasoPor)

    /** Cómo se estima cada tramo: el perfil de ritmo (el de partida hasta que se carga el aprendido). */
    private var ajuste: AjusteTiempo = EstimadorLlegada().comoAjuste()

    /** Ritmo real del viaje frente al estimado, que corrige en vivo lo que queda ([conRitmo]). */
    private val ritmo = RitmoViaje()
    private var referencia: ReferenciaRitmo? = null
    private val ajusteVigente = AjusteTiempo { maniobra, fraccion -> ajuste.tiempoS(maniobra, fraccion) }
    var seguidor = SeguidorRuta(ruta, ajusteVigente)
    var rutaVoz = rutaVoz(ruta, seguidor)
    var detector = DetectorSalidaRuta()
    var progreso: EstadoRuta? = null
    var recalculando = false
    var reintentoMs = 0L
    var recalculo: Job? = null
    var paradasJob: Job? = null

    /** Semáforos, stops, cedas y rotondas de [ruta] (vacío hasta que llegan) y el factor con que se suman. */
    private var esperas: List<ParadaEnRuta> = emptyList()
    private var factorPersonal = PerfilRitmo().factorAcotado()

    /** Incidencias de la DGT de [ruta] (vacío hasta que llegan): su tiempo se suma al restante hasta pasarlas. */
    private var incidencias: List<IncidenciaEnRuta> = emptyList()

    /** Mayor progreso alcanzado (m): una parada pasada no vuelve a contar por el jitter del GPS. */
    private var pasadoM = 0.0

    /** La próxima parada de la ruta se alcanzó: deja de estar pendiente. */
    fun paradaAlcanzada() {
        val llegada = paradasEnRuta.firstOrNull() ?: return
        paradasEnRuta = paradasEnRuta.drop(1)
        if (paradas.firstOrNull() == llegada) paradas = paradas.drop(1)
        paradasHechas++
    }

    /** [nueva] se calculó con las [pendientes] (las paradas de entonces, todas aún por alcanzar). */
    fun usar(
        nueva: Ruta,
        pendientes: List<Destino>,
        destinoNuevo: Destino,
        posicion: PuntoGeo?,
        ahoraMs: Long,
    ) {
        paradasEnRuta = pendientes.take(nueva.indicesParadas.size)
        destinoEnRuta = destinoNuevo
        alcanzadasEnRuta = 0
        ruta = nueva
        seguidor = SeguidorRuta(nueva, ajusteVigente)
        rutaVoz = rutaVoz(nueva, seguidor)
        detector = DetectorSalidaRuta()
        // El ritmo se conserva; solo se pierde el intervalo que cruza el cambio de ruta (otro eje de progreso).
        referencia = null
        esperas = emptyList()
        incidencias = emptyList()
        pasadoM = 0.0
        progreso = posicion?.let { situar(it, ahoraMs, null) }
    }

    /** Usa el perfil aprendido de ahora en adelante (el ritmo del viaje se conserva). */
    fun fijarPerfil(perfil: PerfilRitmo) {
        ajuste = EstimadorLlegada(perfil).comoAjuste()
        factorPersonal = perfil.factorAcotado()
        referencia = null
    }

    /** Paradas e incidencias de la ruta vigente: su tiempo se suma al restante (el intervalo del cambio no cuenta). */
    fun fijarEsperas(
        paradas: List<ParadaEnRuta>,
        incidencias: List<IncidenciaEnRuta>,
    ) {
        esperas = paradas
        this.incidencias = incidencias
        referencia = null
    }

    /** Espera (s) de las paradas por delante del progreso máximo alcanzado, hasta [hastaM] si se da. */
    private fun esperaS(hastaM: Double = Double.POSITIVE_INFINITY): Double =
        PenalizacionParadas.segundos(esperas, pasadoM, hastaM) * factorPersonal

    /**
     * Sitúa al conductor en [punto] y devuelve (y guarda) el estado con el tiempo corregido por el ritmo del viaje.
     * Con [instanteMs] (reloj monótono de la fijación) alimenta el ritmo con lo avanzado desde la fijación
     * anterior: metros, tiempo real y tiempo estimado sin corrección en vivo (para no contar dos veces el factor
     * personal).
     */
    fun situar(
        punto: PuntoGeo,
        ahoraMs: Long,
        instanteMs: Long?,
    ): EstadoRuta {
        val base = seguidor.actualizar(punto, ahoraMs)
        pasadoM = maxOf(pasadoM, base.progresoM)
        // Lo previsto incluye la espera de las paradas: el ritmo real/previsto ya recoge si se pasaron más rápido.
        val restanteS = base.tiempoRestanteS + esperaS()
        val previa = referencia
        referencia = instanteMs?.let { ReferenciaRitmo(base.progresoM, it, restanteS) }
        if (previa != null && instanteMs != null) {
            ritmo.registrar(
                distanciaM = (base.progresoM - previa.progresoM).coerceAtLeast(0.0),
                tiempoS = (instanteMs - previa.instanteMs) / MS_POR_S,
                previstoS = (previa.restanteS - restanteS).coerceAtLeast(0.0),
            )
        }
        return conRitmo(base, restanteS, ahoraMs).also { progreso = it }
    }

    /**
     * El estado con el restante ([brutoS]: Valhalla ajustado más esperas) corregido por el ritmo del viaje y con las
     * incidencias que quedan por delante, que son tiempo de ese día y no se multiplican por el ritmo: así la ETA es la
     * misma cifra que la vista previa y que `previsto_s`.
     */
    private fun conRitmo(
        base: EstadoRuta,
        brutoS: Double,
        ahoraMs: Long,
    ): EstadoRuta {
        val factor = ritmo.factor
        val incidenciasS = PenalizacionIncidencias.segundosDesde(incidencias, pasadoM)
        if (factor == 1.0 && brutoS == base.tiempoRestanteS && incidenciasS == 0.0) return base
        val restanteS = brutoS * factor + incidenciasS
        val proximaM = seguidor.posicionesParadasM.getOrNull(base.paradasAlcanzadas)
        val esperaProximaS = proximaM?.let { esperaS(hastaM = it) } ?: 0.0
        return base.copy(
            tiempoRestanteS = restanteS,
            llegadaMs = ahoraMs + (restanteS * MS_POR_S).roundToLong(),
            tiempoAProximaParadaS = base.tiempoAProximaParadaS?.let { (it + esperaProximaS) * factor },
        )
    }

    fun estado() = EstadoNavegacion.Guiando(destino, perfil, ruta, progreso, recalculando, paradas, paradasHechas)

    private fun rutaVoz(
        ruta: Ruta,
        seguidor: SeguidorRuta,
    ) = RutaVoz(AvisosManiobra(ruta.maniobras, seguidor.posicionesManiobrasM), seguidor.posicionesManiobrasM)
}
