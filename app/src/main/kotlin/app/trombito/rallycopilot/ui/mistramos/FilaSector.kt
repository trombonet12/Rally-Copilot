package app.trombito.rallycopilot.ui.mistramos

import app.trombito.rallycopilot.domain.tramos.PasadaDeSector
import app.trombito.rallycopilot.domain.tramos.ResumenTramo
import app.trombito.rallycopilot.domain.tramos.TipoTramo

/** Diferencia (m) bajo la cual dos pasadas de sector se dan por el mismo trozo (como al armar el fantasma ideal). */
private const val TOLERANCIA_SECTOR_M = 5.0

/**
 * Récord de un sector de un tramo de vía que ha crecido: el trozo de [desdeM] a [hastaM] (metros desde la salida del
 * tramo), el mejor tiempo ([mejorMs]) y cuántas veces se ha pasado por él ([pasadas]). [desdeKm] y [hastaKm] son esos
 * puntos en kilómetros de la CARRETERA cuando se saben (null: se enseñan los kilómetros desde la salida).
 */
data class FilaSector(
    val indice: Int,
    val desdeM: Double,
    val hastaM: Double,
    val mejorMs: Long,
    val pasadas: Int,
    val desdeKm: Double? = null,
    val hastaKm: Double? = null,
)

/**
 * Agrupa las pasadas de sector por trozo (mismos extremos con ±5 m) y se queda con el mejor tiempo de cada uno, por
 * orden de salida. Los trozos de otro tramo no se mezclan: [sectores] ya son de uno solo.
 */
fun sectoresDe(sectores: List<PasadaDeSector>): List<FilaSector> {
    class Grupo(
        val desdeM: Double,
        val hastaM: Double,
        var mejorMs: Long,
        var pasadas: Int,
    )

    val grupos = ArrayList<Grupo>()
    for (s in sectores.filter { it.hastaM > it.desdeM }.sortedBy { it.desdeM }) {
        val g =
            grupos.firstOrNull {
                Math.abs(it.desdeM - s.desdeM) <= TOLERANCIA_SECTOR_M &&
                    Math.abs(it.hastaM - s.hastaM) <= TOLERANCIA_SECTOR_M
            }
        if (g == null) {
            grupos += Grupo(s.desdeM, s.hastaM, s.pasada.totalMs, 1)
        } else {
            g.mejorMs = minOf(g.mejorMs, s.pasada.totalMs)
            g.pasadas++
        }
    }
    return grupos.mapIndexed { i, g -> FilaSector(i, g.desdeM, g.hastaM, g.mejorMs, g.pasadas) }
}

/** El sector con sus puntos en el kilómetro de la carretera (como [enKmDeCarretera] de un subtramo). */
fun FilaSector.enKmDeCarretera(tramo: ResumenTramo?): FilaSector {
    val pkDesde = tramo?.via?.pkDesde
    val pkHasta = tramo?.via?.pkHasta
    val longitudM = tramo?.longitudM ?: 0.0
    val deVia = tramo?.tipo == TipoTramo.VIA && longitudM > 0.0
    if (!deVia || pkDesde == null || pkHasta == null) return this

    fun km(metros: Double) = pkDesde + (pkHasta - pkDesde) * (metros / longitudM).coerceIn(0.0, 1.0)
    return copy(desdeKm = km(desdeM), hastaKm = km(hastaM))
}
