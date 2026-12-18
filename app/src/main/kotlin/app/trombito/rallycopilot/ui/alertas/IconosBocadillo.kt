package app.trombito.rallycopilot.ui.alertas

import androidx.annotation.DrawableRes
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.alertas.MatizIncidencia

/** Icono del bocadillo del mapa: el del radar, el del tramo, el de la incidencia, el de la bandera o el de la nota. */
@DrawableRes
internal fun iconoBocadillo(contenido: ContenidoBocadillo): Int =
    when (contenido) {
        is ContenidoBocadillo.Radar -> iconoRadar(contenido.clase)
        is ContenidoBocadillo.Tramo -> iconoRadar(ClaseRadar.TRAMO)
        is ContenidoBocadillo.Paso -> iconoRadar(ClaseRadar.FIJO)
        is ContenidoBocadillo.Incidencia -> iconoIncidencia(contenido.tipo, contenido.subtipo)
        is ContenidoBocadillo.RadarTocado -> iconoRadar(contenido.clase)
        is ContenidoBocadillo.TramoRadarTocado -> iconoRadar(ClaseRadar.TRAMO)
        is ContenidoBocadillo.NotaDelMapa -> contenido.icono
        is ContenidoBocadillo.Bandera -> R.drawable.ic_alerta_bandera
    }

/** El matiz que acompaña al icono del título: solo en el bocadillo de la incidencia tocada (con todo el detalle). */
internal fun matizDelBocadillo(contenido: ContenidoBocadillo): MatizIncidencia? =
    (contenido as? ContenidoBocadillo.Incidencia)?.takeIf { it.completo }?.matiz
