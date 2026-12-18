package app.trombito.rallycopilot.motor.teselas

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.sinh

/** Inversa fraccionaria de [MercatorTeselas] (de coordenada de tesela a grados), solo para construir casos de test. */
internal object MercatorPruebas {
    fun lon(
        x: Double,
        z: Int,
    ): Double = x / (1L shl z) * 360.0 - 180.0

    fun lat(
        y: Double,
        z: Int,
    ): Double = Math.toDegrees(atan(sinh(PI * (1.0 - 2.0 * y / (1L shl z)))))
}
