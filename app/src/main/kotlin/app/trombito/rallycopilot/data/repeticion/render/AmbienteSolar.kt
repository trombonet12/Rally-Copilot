package app.trombito.rallycopilot.data.repeticion.render

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.Sol
import java.time.Duration
import java.time.Instant
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Sol de un instante para el cielo y la luz: [direccion] unitaria hacia el sol en metros locales (x este, y norte, z
 * arriba), [calidez] (0 mediodía, 1 sol rasante) y [brillo] (1 de día, 0,25 en la noche).
 */
class SolViaje(
    val direccion: FloatArray,
    val calidez: Float,
    val brillo: Float,
) {
    companion object {
        /** Mediodía con el sol alto al sureste: lo que se usa si no se conoce la hora del viaje. */
        val MEDIODIA = SolViaje(floatArrayOf(0.45f, -0.55f, 0.70f), 0f, 1f)
    }
}

/**
 * Posición aproximada del sol a partir de [Sol.eventos] (salida y puesta): la elevación sigue un seno entre ambas con
 * el máximo de `90 − lat + declinación`, y el acimut va de este a oeste por el sur. Error de unos grados: de sobra
 * para dar color al cielo; no sirve para nada astronómico.
 */
object AmbienteSolar {
    private const val DIAS_ANIO = 365.0
    private const val DIA_EQUINOCCIO = 81.0
    private const val OBLICUIDAD = 23.44
    private const val ELEVACION_CALIDA = 25.0
    private const val ELEVACION_BRILLO = 15.0
    private const val BRILLO_MIN = 0.25
    private const val ELEVACION_NOCHE = 4.0

    fun de(
        punto: PuntoGeo,
        instante: Instant,
    ): SolViaje {
        val zona = Sol.zonaDe(punto)
        val fecha = instante.atZone(zona).toLocalDate()
        val eventos = Sol.eventos(punto, fecha)
        val salida = eventos.salida
        val puesta = eventos.puesta
        val noche = salida == null || puesta == null || instante < salida || instante > puesta
        val declinacion = OBLICUIDAD * sin(2 * PI * (fecha.dayOfYear - DIA_EQUINOCCIO) / DIAS_ANIO)
        val f =
            if (noche) {
                0.0
            } else {
                Duration.between(salida, instante).toMillis().toDouble() / Duration.between(salida, puesta).toMillis()
            }
        val elevacion = if (noche) ELEVACION_NOCHE else (90.0 - punto.lat + declinacion) * sin(PI * f)
        val acimut = Math.toRadians(if (noche) 90.0 else 90.0 + 180.0 * f)
        val el = Math.toRadians(elevacion)
        return SolViaje(
            floatArrayOf((cos(el) * sin(acimut)).toFloat(), (cos(el) * cos(acimut)).toFloat(), sin(el).toFloat()),
            calidez = if (noche) 1f else (1.0 - elevacion / ELEVACION_CALIDA).coerceIn(0.0, 1.0).toFloat(),
            brillo =
                if (noche) {
                    BRILLO_MIN.toFloat()
                } else {
                    (BRILLO_MIN + elevacion / ELEVACION_BRILLO)
                        .coerceIn(
                            BRILLO_MIN,
                            1.0,
                        ).toFloat()
                },
        )
    }
}
