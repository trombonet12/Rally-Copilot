package app.trombito.rallycopilot.motor.comunidad.vivo

import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.Rumbo
import app.trombito.rallycopilot.motor.ruta.Polyline6
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Ruta del líder lista para situar coches estimados a [progresoM] metros de la salida (plano local). */
internal class RutaVivo private constructor(
    private val puntos: List<PuntoGeo>,
) {
    private val plano = ProyeccionPlana.deTraza(puntos)
    private val xs = DoubleArray(puntos.size) { plano.x(puntos[it]) }
    private val ys = DoubleArray(puntos.size) { plano.y(puntos[it]) }
    private val acumulada = DoubleArray(puntos.size)

    init {
        for (i in 1 until puntos.size) acumulada[i] = acumulada[i - 1] + hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
    }

    val longitudM: Double get() = acumulada.last()

    /** Punto de la ruta y rumbo (0..359) del segmento en [progresoM] (se acota a 0..longitud). */
    fun puntoYRumboEn(progresoM: Double): Pair<PuntoGeo, Int> {
        val p = progresoM.coerceIn(0.0, longitudM)
        var i = 0
        while (i < acumulada.size - 2 && acumulada[i + 1] < p) i++
        val largo = acumulada[i + 1] - acumulada[i]
        val t = if (largo > 0.0) ((p - acumulada[i]) / largo).coerceIn(0.0, 1.0) else 0.0
        val punto = plano.aPunto(xs[i] + t * (xs[i + 1] - xs[i]), ys[i] + t * (ys[i + 1] - ys[i]))
        val rumbo = Rumbo.deVector(xs[i + 1] - xs[i], ys[i + 1] - ys[i]).roundToInt() % PosicionCompartida.VUELTA
        return punto to rumbo
    }

    companion object {
        /** null si no hay ruta, no se puede decodificar o no tiene longitud. */
        fun desde(polyline: String?): RutaVivo? =
            polyline
                ?.takeIf { it.isNotEmpty() }
                ?.let { decodificarONulo(it) }
                ?.takeIf { it.size >= 2 }
                ?.let { RutaVivo(it) }
                ?.takeIf { it.longitudM > 0.0 }

        private fun decodificarONulo(polyline: String): List<PuntoGeo>? =
            try {
                Polyline6.decodificar(polyline)
            } catch (_: IllegalArgumentException) {
                null
            }
    }
}
