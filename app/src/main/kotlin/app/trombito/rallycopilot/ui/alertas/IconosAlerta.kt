package app.trombito.rallycopilot.ui.alertas

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.theme.LocalColoresRally

/** Icono de un radar según su clase. */
@DrawableRes
internal fun iconoRadar(clase: ClaseRadar): Int =
    when (clase) {
        ClaseRadar.FIJO -> R.drawable.ic_alerta_radar
        ClaseRadar.MOVIL -> R.drawable.ic_alerta_radar_movil
        ClaseRadar.TRAMO -> R.drawable.ic_alerta_tramo
    }

@StringRes
internal fun tituloRadar(clase: ClaseRadar): Int =
    when (clase) {
        ClaseRadar.FIJO -> R.string.alerta_radar_fijo
        ClaseRadar.MOVIL -> R.string.alerta_radar_movil
        ClaseRadar.TRAMO -> R.string.alerta_radar_tramo
    }

/** Icono del radar que marca el propio conductor («radar aquí»). */
@DrawableRes
internal fun iconoRadarPropio(): Int = R.drawable.ic_radar_propio

/** Nombre del icono del marcador del radar en el estilo del mapa, uno por clase. */
internal fun imagenRadar(clase: ClaseRadar): String = "radar-${clase.name.lowercase()}"

@DrawableRes
internal fun iconoDeAviso(aviso: AvisoAlerta): Int =
    when (aviso) {
        is AvisoAlerta.Radar -> iconoRadar(aviso.clase)
        is AvisoAlerta.Incidencia -> iconoIncidencia(aviso.tipo, aviso.subtipo)
    }

/** `FIJO`, `MOVIL`, `TRAMO` o el tipo de la incidencia: sufijo del tag del icono. */
internal fun claveDeAviso(aviso: AvisoAlerta): String =
    when (aviso) {
        is AvisoAlerta.Radar -> aviso.clase.name
        is AvisoAlerta.Incidencia -> aviso.tipo.name
    }

/** Ámbar para los radares y los avisos corrientes; rojo para los cortes y los accidentes. */
@Composable
@ReadOnlyComposable
internal fun colorAviso(aviso: AvisoAlerta): Color {
    val colores = LocalColoresRally.current
    return if (aviso is AvisoAlerta.Incidencia && aviso.tipo in GRAVES) colores.deltaPeor else colores.aviso
}
