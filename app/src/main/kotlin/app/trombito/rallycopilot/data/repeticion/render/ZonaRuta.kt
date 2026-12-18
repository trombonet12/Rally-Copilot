package app.trombito.rallycopilot.data.repeticion.render

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.vias.Via
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Las vías que importan para pintar una ruta: las que pasan cerca de ella. Así el vídeo de la repetición no tiene que
 * tener en memoria las vías de toda la región (en Mallorca, unas decenas de MB que no caben en el montón de un móvil
 * con el terreno y el codificador en marcha): se leen en streaming y solo se guardan las que [toca].
 *
 * La ruta y las vías se pasan a celdas de [CELDA_GRADOS] (unos 500 m) y una vía vale si alguna de sus celdas es de la
 * ruta o vecina de una (con [CELDA_GRADOS] mayor que el margen de la búsqueda de la vía más cercana).
 */
internal class ZonaRuta(
    ruta: List<PuntoGeo>,
) {
    private val celdas = HashSet<Long>()

    init {
        recorrer(ruta) { lat, lon ->
            val f = fila(lat)
            val c = columna(lon)
            for (df in -1..1) for (dc in -1..1) celdas.add(clave(f + df, c + dc))
        }
    }

    /** La vía pasa por alguna celda de la zona (se muestrea a lo largo de sus tramos largos). */
    fun toca(via: Via): Boolean {
        var toca = false
        recorrer(via.puntos) { lat, lon -> if (!toca && clave(fila(lat), columna(lon)) in celdas) toca = true }
        return toca
    }

    private inline fun recorrer(
        puntos: List<PuntoGeo>,
        alPunto: (lat: Double, lon: Double) -> Unit,
    ) {
        puntos.forEachIndexed { i, a ->
            alPunto(a.lat, a.lon)
            val b = puntos.getOrNull(i + 1) ?: return@forEachIndexed
            val pasos = ceil(a.distanciaA(b) / PASO_MUESTREO_M).toInt()
            for (k in 1 until pasos) {
                val t = k.toDouble() / pasos
                alPunto(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
            }
        }
    }

    private fun fila(lat: Double) = floor(lat / CELDA_GRADOS).toLong()

    private fun columna(lon: Double) = floor(lon / CELDA_GRADOS).toLong()

    private fun clave(
        fila: Long,
        columna: Long,
    ) = (fila shl BITS) xor (columna and MASCARA)

    private companion object {
        const val CELDA_GRADOS = 0.005
        const val PASO_MUESTREO_M = 150.0
        const val BITS = 32
        const val MASCARA = 0xFFFFFFFFL
    }
}
