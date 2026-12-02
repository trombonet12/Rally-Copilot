package app.trombito.rallycopilot.motor.comunidad.vivo

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.Polyline6

/** Reloj de test: avanza solo cuando el test lo dice. */
internal class RelojFalso(
    var ahoraMs: Long = T0,
) {
    operator fun invoke(): Long = ahoraMs

    fun avanzar(ms: Long) {
        ahoraMs += ms
    }

    companion object {
        const val T0 = 1_700_000_000_000L
    }
}

internal const val SESION = "0123456789abcdef"

/** Metros por grado de latitud con el radio que usa `:motor`. */
internal val METROS_POR_GRADO = Math.toRadians(1.0) * PuntoGeo.RADIO_TIERRA_M

/** Ruta recta hacia el norte de ~11,1 km: el progreso p (m) está en la latitud 39,6 + p / METROS_POR_GRADO. */
internal val RUTA_NORTE: String =
    Polyline6.codificar(listOf(PuntoGeo(39.6, 2.9), PuntoGeo(39.7, 2.9)))

internal val LONGITUD_RUTA_NORTE_M = 0.1 * METROS_POR_GRADO

internal fun latEnRuta(progresoM: Double): Double = 39.6 + progresoM / METROS_POR_GRADO

@Suppress("LongParameterList") // fixture con los campos de la posición
internal fun pos(
    autor: String,
    tMs: Long,
    kmh: Int = 72,
    rumbo: Int = 0,
    progresoM: Int? = null,
    celda: CeldaParcial? = null,
    lat: Double = 39.6,
    lon: Double = 2.9,
): PosicionCompartida =
    PosicionCompartida(
        autor = autor,
        tMs = tMs,
        lat = lat,
        lon = lon,
        rumboGrados = rumbo,
        kmh = kmh,
        progresoM = progresoM,
        celdaActual = celda,
    )
