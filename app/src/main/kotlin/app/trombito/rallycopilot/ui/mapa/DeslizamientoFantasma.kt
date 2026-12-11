package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.PosicionFantasma

/**
 * Separación mínima entre dos envíos a la fuente durante un deslizamiento: ~15 fps (66 ms). Cada envío serializa y
 * re-tesela la fuente con sus capas de texto (inicial y rótulo), así que no se sube de aquí.
 */
internal const val INTERVALO_MIN_FOTOGRAMA_MS = 66L

/**
 * Deja pasar un fotograma como mucho cada [intervaloMs] (por el reloj de la animación, no por el de pared). El primero
 * y el [ultimo] pasan siempre, para empezar y terminar exactos.
 */
internal class LimitadorFotogramas(
    private val intervaloMs: Long,
) {
    private var anteriorMs: Long? = null

    fun admite(
        ahoraMs: Long,
        ultimo: Boolean = false,
    ): Boolean {
        val anterior = anteriorMs
        val pasa = ultimo || anterior == null || ahoraMs - anterior >= intervaloMs
        if (pasa) anteriorMs = ahoraMs
        return pasa
    }
}

/** Lo que dura el deslizamiento entre dos posiciones: el intervalo del cronómetro (1 Hz), para que sea continuo. */
internal const val DURACION_ANIMACION_MS = 1_000L

/** Más allá de esta distancia entre dos posiciones (un salto, no un avance) el fantasma se coloca sin animar. */
internal const val SALTO_MAXIMO_ANIMADO_M = 200.0

/** Si [hasta] se alcanza deslizando desde [desde]: un avance normal, no un salto de más de [SALTO_MAXIMO_ANIMADO_M]. */
internal fun debeAnimarFantasma(
    desde: PosicionFantasma,
    hasta: PosicionFantasma,
): Boolean = desde.punto.distanciaA(hasta.punto) <= SALTO_MAXIMO_ANIMADO_M

/**
 * Si se puede deslizar de [desde] a [hasta]: hay los mismos fantasmas (mismo tipo y orden) y ninguno da un salto. Sin
 * fantasmas de partida o con otros tipos, se colocan de golpe.
 */
internal fun puedeAnimarFantasmas(
    desde: List<FantasmaEnCurso>,
    hasta: List<FantasmaEnCurso>,
): Boolean =
    desde.isNotEmpty() &&
        desde.size == hasta.size &&
        desde.zip(hasta).all { (a, b) ->
            a.tipo == b.tipo && a.amigo?.autor == b.amigo?.autor && debeAnimarFantasma(a.posicion, b.posicion)
        }

/** Cada fantasma de [desde] interpolado hacia el de [hasta] del mismo tipo y orden (ver [interpolarFantasma]). */
internal fun interpolarFantasmas(
    desde: List<FantasmaEnCurso>,
    hasta: List<FantasmaEnCurso>,
    fraccion: Double,
): List<FantasmaEnCurso> =
    desde.zip(hasta).map { (a, b) -> b.copy(posicion = interpolarFantasma(a.posicion, b.posicion, fraccion)) }

/**
 * Posición a la [fraccion] (0 = [desde], 1 = [hasta]; se acota a 0..1) del deslizamiento: coordenadas y distancia en
 * línea recta (el tramo es de metros) y rumbo por el camino corto del círculo (350° → 10° pasa por 0°, no por 180°).
 */
internal fun interpolarFantasma(
    desde: PosicionFantasma,
    hasta: PosicionFantasma,
    fraccion: Double,
): PosicionFantasma {
    val f = fraccion.coerceIn(0.0, 1.0)
    val giro = ((hasta.rumboGrados - desde.rumboGrados + 540.0) % 360.0) - 180.0
    return PosicionFantasma(
        punto =
            PuntoGeo(
                desde.punto.lat + (hasta.punto.lat - desde.punto.lat) * f,
                desde.punto.lon + (hasta.punto.lon - desde.punto.lon) * f,
            ),
        rumboGrados = ((desde.rumboGrados + giro * f) % 360.0 + 360.0) % 360.0,
        distanciaM = desde.distanciaM + (hasta.distanciaM - desde.distanciaM) * f,
    )
}
