package app.trombito.rallycopilot.motor.ruta

import app.trombito.rallycopilot.motor.alertas.FiltroIncidencias
import app.trombito.rallycopilot.motor.alertas.GravedadIncidencia
import app.trombito.rallycopilot.motor.alertas.Incidencia
import app.trombito.rallycopilot.motor.alertas.TipoIncidencia
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import java.time.Instant

/** Cuánto pesa una incidencia en el tiempo de una ruta: [segundos] extra, o [CORTE_TOTAL] (no se puede pasar). */
enum class ImpactoIncidencia(
    val segundos: Double,
) {
    /** Una incidencia leve (obras sin cortar carril, tráfico algo denso, objeto en la calzada): cerca de un minuto. */
    LEVE(60.0),

    /** Retención, accidente u obras con carril cortado: unos cinco minutos. */
    GRAVE(300.0),

    /** Carretera cortada: la ruta se descarta salvo que no haya otra. No suma tiempo, invalida la candidata. */
    CORTE_TOTAL(0.0),
}

/** Una incidencia de la ruta: dónde empieza ([posicionM], metros desde el inicio de la ruta) y cuánto pesa. */
data class IncidenciaEnRuta(
    val posicionM: Double,
    val impacto: ImpactoIncidencia,
)

/** Lo que las incidencias vigentes cuestan a una ruta: [segundos] extra, si hay un [corteTotal] y cuántas pesan. */
data class PenalizacionRuta(
    val segundos: Double,
    val corteTotal: Boolean,
    val incidencias: Int,
) {
    companion object {
        val NINGUNA = PenalizacionRuta(0.0, false, 0)
    }
}

/**
 * Tiempo extra por las incidencias de tráfico de la DGT (y SCT/Trafikoa) que tiene una ruta. Función pura; las cifras
 * son valores de partida, a calibrar con los viajes reales, como en [PenalizacionParadas].
 *
 * Una incidencia es de la ruta con el mismo criterio que los avisos del copiloto ([FiltroIncidencias]): alguno de sus
 * puntos a 50 m o menos de la polilínea. Cuenta solo si está activa: no caducada y, si tiene fecha de inicio, ya
 * empezada. Cada incidencia suma una vez, por larga que sea.
 *
 * Tabla ([impacto]):
 * - [TipoIncidencia.CORTE] -> corte total.
 * - [TipoIncidencia.RETENCION] -> grave (5 min), leve (1 min) si el feed la da con gravedad baja.
 * - [TipoIncidencia.ACCIDENTE] -> grave, leve con gravedad baja.
 * - [TipoIncidencia.OBRAS] -> grave si cortan carril o calzada, o con gravedad alta; leve si no.
 * - [TipoIncidencia.METEO] -> grave con gravedad alta; leve si no.
 * - [TipoIncidencia.OTRA] -> leve.
 *
 * El total se acota a [MAX_S]: con tantas incidencias la ruta ya está perdida y lo demás es ruido. Mientras se conduce,
 * [segundosDesde] da lo que queda por delante: al pasar una incidencia, su tiempo desaparece del restante.
 */
object PenalizacionIncidencias {
    /** Tope del tiempo extra de una ruta (30 min). */
    const val MAX_S = 1800.0

    /** «Alterna» solo como circulación o tráfico alterno: «itinerario alternativo» (un desvío señalizado) no cuenta. */
    private val CARRIL_CORTADO =
        Regex("carril cortado|carriles cerrados|calzada cortada|(circulaci[oó]n|tr[aá]fico) altern[ao]\\b")

    /** Peso de una incidencia por tipo, gravedad y lo que dice su descripción sobre los carriles. */
    fun impacto(incidencia: Incidencia): ImpactoIncidencia {
        val baja = incidencia.gravedad == GravedadIncidencia.BAJA
        val alta = incidencia.gravedad == GravedadIncidencia.ALTA
        return when (incidencia.tipo) {
            TipoIncidencia.CORTE -> ImpactoIncidencia.CORTE_TOTAL
            TipoIncidencia.RETENCION, TipoIncidencia.ACCIDENTE -> grave(!baja)
            TipoIncidencia.OBRAS -> grave(alta || cortaCarril(incidencia))
            TipoIncidencia.METEO -> grave(alta)
            TipoIncidencia.OTRA -> ImpactoIncidencia.LEVE
        }
    }

    private fun grave(esGrave: Boolean): ImpactoIncidencia =
        if (esGrave) ImpactoIncidencia.GRAVE else ImpactoIncidencia.LEVE

    private fun cortaCarril(incidencia: Incidencia): Boolean {
        val texto = (incidencia.descripcion + " " + incidencia.carrilesAfectados.orEmpty()).lowercase()
        return CARRIL_CORTADO.containsMatchIn(texto)
    }

    /** `true` si [incidencia] está en vigor en [ahora]: ni caducada ni aún por empezar. */
    fun activa(
        incidencia: Incidencia,
        ahora: Instant,
    ): Boolean = !incidencia.caducadaEn(ahora) && (incidencia.inicio == null || !ahora.isBefore(incidencia.inicio))

    /** Las incidencias activas de [ruta] (con su posición en ella), de la primera a la última. */
    fun enRuta(
        ruta: List<PuntoGeo>,
        incidencias: List<Incidencia>,
        ahora: Instant,
    ): List<IncidenciaEnRuta> {
        val activas = incidencias.filter { activa(it, ahora) }
        if (ruta.size < 2 || activas.isEmpty()) return emptyList()
        // Con la posición 0 la distancia que da el filtro es la posición de la incidencia en la ruta.
        return FiltroIncidencias(activas, ruta, ahora)
            .relevantes(ruta.first(), 0.0)
            .filter { it.enRuta }
            .map { IncidenciaEnRuta(it.distanciaM, impacto(it.incidencia)) }
            .sortedBy { it.posicionM }
    }

    /** Segundos extra de las [incidencias] que quedan por delante de [posicionM], acotados a [MAX_S]. */
    fun segundosDesde(
        incidencias: List<IncidenciaEnRuta>,
        posicionM: Double,
    ): Double = incidencias.filter { it.posicionM >= posicionM }.sumOf { it.impacto.segundos }.coerceAtMost(MAX_S)

    /** Penalización de la ruta [ruta] por las [incidencias] vigentes en [ahora]. */
    fun evaluar(
        ruta: List<PuntoGeo>,
        incidencias: List<Incidencia>,
        ahora: Instant,
    ): PenalizacionRuta {
        val deLaRuta = enRuta(ruta, incidencias, ahora)
        if (deLaRuta.isEmpty()) return PenalizacionRuta.NINGUNA
        val corte = deLaRuta.any { it.impacto == ImpactoIncidencia.CORTE_TOTAL }
        return PenalizacionRuta(segundosDesde(deLaRuta, 0.0), corte, deLaRuta.size)
    }
}
