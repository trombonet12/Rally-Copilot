package app.trombito.rallycopilot.ui.mapa

import androidx.compose.runtime.Immutable
import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlin.math.cos
import kotlin.math.sin

/** Metros por grado de latitud (y de longitud en el ecuador): basta para decir si algo queda delante o detrás. */
private const val METROS_POR_GRADO = 111_320.0
private const val MS_POR_S = 1_000.0
private const val KMH_POR_MS = 3.6

/** Por debajo de esta velocidad (m/s) no se calcula cuánto tardaría en cubrir la distancia: saldría un disparate. */
private const val VELOCIDAD_MINIMA_MS = 1.0

/**
 * Dónde está el jugador respecto a los marcadores móviles, para el rótulo y la tarjeta. Todo es opcional: sin dato, el
 * rótulo calla esa parte (sin distancia, solo la velocidad).
 *
 * [progresoM] son los metros que lleva el jugador en la referencia de cada fantasma (en el tramo para el récord y la
 * media, en la celda de la rejilla para el amigo): con él, la distancia es la diferencia de `posicionM`. Sin él se usa
 * la distancia real entre [punto] y el fantasma, con el signo que da el [rumboGrados] del jugador. [deltaMs] es la
 * diferencia de tiempo del cronómetro con cada fantasma (positivo = el fantasma va por delante).
 * [deltaPorAutor] es lo mismo para cada amigo de la rejilla, por clave de autor.
 */
@Immutable
data class ReferenciaJugador(
    val punto: PuntoGeo? = null,
    val rumboGrados: Double? = null,
    val progresoM: Map<TipoFantasma, Double> = emptyMap(),
    val deltaMs: Map<TipoFantasma, Long?> = emptyMap(),
    val deltaPorAutor: Map<String, Long?> = emptyMap(),
) {
    /** Diferencia con el [fantasma]: la exacta de su autor si la hay (aunque sea null), si no la de su tipo. */
    fun deltaDe(fantasma: FantasmaEnCurso): Long? {
        val autor = fantasma.amigo?.autor
        return if (autor != null && autor in deltaPorAutor) deltaPorAutor[autor] else deltaMs[fantasma.tipo]
    }

    /** Esta referencia con los datos de [otra] por encima (los de [otra] mandan donde existan). */
    fun mas(otra: ReferenciaJugador?): ReferenciaJugador =
        if (otra == null) {
            this
        } else {
            ReferenciaJugador(
                punto = otra.punto ?: punto,
                rumboGrados = otra.rumboGrados ?: rumboGrados,
                progresoM = progresoM + otra.progresoM,
                deltaMs = deltaMs + otra.deltaMs,
                deltaPorAutor = deltaPorAutor + otra.deltaPorAutor,
            )
        }
}

/**
 * Metros que lleva el [fantasma] de ventaja sobre el jugador (negativo = va por detrás): la diferencia de `posicionM`
 * si se conoce el progreso del jugador en su referencia, o la distancia real con signo por rumbo. Null sin dato.
 */
internal fun metrosHastaFantasma(
    fantasma: FantasmaEnCurso,
    jugador: ReferenciaJugador?,
): Double? {
    val progreso = jugador?.progresoM?.get(fantasma.tipo)
    return if (progreso != null) {
        fantasma.posicion.distanciaM - progreso
    } else {
        metrosConSigno(jugador?.punto, jugador?.rumboGrados, fantasma.posicion.punto)
    }
}

/**
 * Distancia real de [yo] a [otro] con signo: positiva si [otro] queda por delante según el [rumboGrados] de quien mira
 * (más de 90° a un lado, es detrás). Null sin posición o sin rumbo: sin él no se puede decir delante o detrás.
 */
internal fun metrosConSigno(
    yo: PuntoGeo?,
    rumboGrados: Double?,
    otro: PuntoGeo,
): Double? {
    if (yo == null || rumboGrados == null) return null
    val metros = yo.distanciaA(otro)
    val rumbo = Math.toRadians(rumboGrados)
    val este = (otro.lon - yo.lon) * cos(Math.toRadians(yo.lat)) * METROS_POR_GRADO
    val norte = (otro.lat - yo.lat) * METROS_POR_GRADO
    val haciaDelante = este * sin(rumbo) + norte * cos(rumbo)
    return if (haciaDelante >= 0) metros else -metros
}

/**
 * Diferencia en segundos con un fantasma (positivo = va por delante): el cronómetro ([deltaMs]) si lo da; si no, lo que
 * tardaría el fantasma en cubrir la distancia que os separa a su velocidad ([kmh]). Null sin ninguna de las dos.
 */
internal fun segundosConFantasma(
    deltaMs: Long?,
    distanciaM: Double?,
    kmh: Double?,
): Double? {
    val velocidadMs = kmh?.div(KMH_POR_MS)?.takeIf { it > VELOCIDAD_MINIMA_MS }
    return deltaMs?.let { it / MS_POR_S } ?: velocidadMs?.let { distanciaM?.div(it) }
}
