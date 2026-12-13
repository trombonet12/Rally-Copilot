package app.trombito.rallycopilot.ui.mapasoffline

import app.trombito.rallycopilot.domain.region.EstadoRegion
import app.trombito.rallycopilot.motor.region.CapasRegion
import app.trombito.rallycopilot.motor.region.NivelSatelite

/** Lo que la descarga de una comunidad añade a mapas y vías (que van siempre): el relieve y el nivel de satélite. */
internal data class SeleccionCapas(
    val relieve: Boolean = false,
    val satelite: NivelSatelite = NivelSatelite.NINGUNO,
) {
    /** Sin capas extra: es la descarga de siempre (mapas y vías). */
    val vacia: Boolean get() = !relieve && satelite == NivelSatelite.NINGUNO

    fun aCapas() = CapasRegion(relieve, satelite)
}

/** Desde cuántos bytes de capas extra se pide confirmar antes de bajar (con WiFi mejor). */
internal const val UMBRAL_CONFIRMAR_BYTES = 100L * 1024L * 1024L

private fun NivelSatelite.zoom() = zoomMaximo ?: 0

/**
 * Los niveles de satélite que se pueden elegir: [NivelSatelite.NINGUNO] (sin satélite, o «sin cambios» si ya hay) y los
 * que mejoran lo instalado. Con el detallado instalado no queda nada que añadir.
 */
internal fun EstadoRegion.nivelesOfrecidos(): List<NivelSatelite> =
    NivelSatelite.entries.filter { it == NivelSatelite.NINGUNO || it.zoom() > sateliteInstalado.zoom() }

/** Si [seleccion] pide un nivel de satélite que aún no está instalado. */
internal fun EstadoRegion.pideSatelite(seleccion: SeleccionCapas): Boolean =
    seleccion.satelite.zoom() > sateliteInstalado.zoom()

/** Si [seleccion] pide el relieve y aún no está instalado (y la comunidad publica relieve). */
internal fun EstadoRegion.pideRelieve(seleccion: SeleccionCapas): Boolean =
    seleccion.relieve && !relieveInstalado && bytesRelieve > 0

/** Bytes de las capas extra de [seleccion] que faltan por bajar (relieve y satélite; sin mapas y vías). */
internal fun EstadoRegion.bytesExtra(seleccion: SeleccionCapas): Long =
    (if (pideRelieve(seleccion)) bytesRelieve else 0L) +
        (if (pideSatelite(seleccion)) bytesParaSatelite(seleccion.satelite) else 0L)

/** Bytes que se bajarían ahora con [seleccion]: mapas y vías si faltan o hay actualización, más las capas extra. */
internal fun EstadoRegion.bytesADescargar(seleccion: SeleccionCapas): Long =
    (if (!instalada || actualizable) bytes else 0L) + bytesExtra(seleccion)

/** Si hay algo que bajar con [seleccion]: la comunidad, una actualización o una capa extra. */
internal fun EstadoRegion.hayQueDescargar(seleccion: SeleccionCapas): Boolean =
    !instalada || actualizable || pideRelieve(seleccion) || pideSatelite(seleccion)

/** Si el nivel de satélite de [seleccion] cabe en [espacioDisponible] (el límite de Mapas offline y lo libre). */
internal fun EstadoRegion.cabeSatelite(
    seleccion: SeleccionCapas,
    espacioDisponible: Long,
): Boolean = !pideSatelite(seleccion) || bytesParaSatelite(seleccion.satelite) <= espacioDisponible

/** Si la descarga con [seleccion] pide confirmar: las capas extra son grandes. */
internal fun EstadoRegion.pideConfirmar(seleccion: SeleccionCapas): Boolean =
    bytesExtra(seleccion) >= UMBRAL_CONFIRMAR_BYTES

/** Pide la descarga de [id]: la de siempre (mapas y vías) si [seleccion] no trae capas extra; si no, con las capas. */
internal fun AccionesMapasOffline.pedirCapas(
    id: String,
    seleccion: SeleccionCapas,
) {
    if (seleccion.vacia) onDescargarRegion(id) else onDescargarCapas(id, seleccion.aCapas())
}
