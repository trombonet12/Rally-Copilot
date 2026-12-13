package app.trombito.rallycopilot.ui.alertas

import app.trombito.rallycopilot.motor.alertas.Incidencia
import app.trombito.rallycopilot.motor.alertas.IncidenciaCercana
import app.trombito.rallycopilot.motor.alertas.TipoIncidencia
import java.time.Instant

/**
 * Un marcador por incidencia con puntos (en el primero, o el inicio del tramo). A [ahora] se decide cuáles son obras
 * programadas ([esProgramada]).
 */
internal fun marcadoresDe(
    cercanas: List<IncidenciaCercana>,
    ahora: Instant = Instant.now(),
): List<MarcadorIncidencia> =
    cercanas.mapNotNull { c ->
        val punto = c.incidencia.puntos.firstOrNull() ?: return@mapNotNull null
        c.incidencia.aMarcador(punto.lat, punto.lon, c.enRuta, ahora)
    }

/** Una obra programada es la que aún no ha empezado a [ahora]: su rombo lleva borde discontinuo. */
internal fun Incidencia.esProgramada(ahora: Instant): Boolean =
    tipo == TipoIncidencia.OBRAS && inicio?.isAfter(ahora) == true

private fun Incidencia.aMarcador(
    lat: Double,
    lon: Double,
    enRuta: Boolean,
    ahora: Instant,
) = MarcadorIncidencia(
    id = id,
    tipo = tipo,
    lat = lat,
    lon = lon,
    descripcion = descripcion,
    carretera = carretera,
    enRuta = enRuta,
    detalle = detalleDe(this),
    fuente = fuente,
    subtipo = subtipo,
    matiz = matiz,
    gravedad = gravedad,
    programada = esProgramada(ahora),
)

private fun detalleDe(i: Incidencia) =
    DetalleIncidencia(
        pkDesde = i.pkDesde,
        pkHasta = i.pkHasta,
        sentido = i.sentido,
        municipio = i.municipio,
        carriles = i.carrilesAfectados,
        limiteKmh = i.limiteTemporalKmh,
        fin = i.fin,
        comentario = i.comentario,
    )
