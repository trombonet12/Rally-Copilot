package app.trombito.rallycopilot.motor.comunidad.vivo

import app.trombito.rallycopilot.motor.geo.Rumbo
import kotlin.math.abs

/**
 * Decide cuándo publicar la posición propia: cada [PERIODO_MS] (3 s), o antes si el rumbo cambia más de
 * [CAMBIO_RUMBO_GRADOS] (25°) o la velocidad más de [CAMBIO_KMH] (15 km/h) respecto al último envío; nunca más de
 * uno cada [MINIMO_MS] (1,5 s). Una instancia por sesión, usada desde un solo hilo.
 */
class RitmoEnvio {
    private var ultimoMs: Long? = null
    private var ultimoRumbo = 0.0
    private var ultimoKmh = 0.0

    /**
     * Llamar con cada muestra de GPS. Devuelve true si toca publicar (y entonces la muestra pasa a ser la referencia
     * del siguiente envío). Si el reloj retrocede se publica y se vuelve a empezar.
     */
    fun debePublicar(
        ahoraMs: Long,
        rumboGrados: Double,
        kmh: Double,
    ): Boolean {
        val ultimo = ultimoMs
        val publicar =
            if (ultimo == null) {
                true
            } else {
                val pasado = ahoraMs - ultimo
                when {
                    pasado < 0 -> {
                        true
                    }

                    pasado < MINIMO_MS -> {
                        false
                    }

                    pasado >= PERIODO_MS -> {
                        true
                    }

                    else -> {
                        Rumbo.diferencia(rumboGrados, ultimoRumbo) > CAMBIO_RUMBO_GRADOS ||
                            abs(kmh - ultimoKmh) > CAMBIO_KMH
                    }
                }
            }
        if (publicar) {
            ultimoMs = ahoraMs
            ultimoRumbo = rumboGrados
            ultimoKmh = kmh
        }
        return publicar
    }

    /** Olvida el último envío: el siguiente se publica siempre. */
    fun reiniciar() {
        ultimoMs = null
    }

    companion object {
        const val PERIODO_MS = 3_000L
        const val MINIMO_MS = 1_500L
        const val CAMBIO_RUMBO_GRADOS = 25.0
        const val CAMBIO_KMH = 15.0
    }
}
