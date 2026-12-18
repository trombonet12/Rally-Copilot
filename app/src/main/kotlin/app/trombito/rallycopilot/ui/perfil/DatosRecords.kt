package app.trombito.rallycopilot.ui.perfil

import app.trombito.rallycopilot.domain.perfil.CarreteraCarne
import app.trombito.rallycopilot.motor.analisis.RecordBatido
import app.trombito.rallycopilot.motor.perfil.ResumenVias
import app.trombito.rallycopilot.motor.perfil.TipoVia
import app.trombito.rallycopilot.ui.comun.FormatoEs
import java.util.Locale
import kotlin.math.roundToInt

// Las filas de récords y de carreteras del perfil y el reparto por tipo de vía: puro, sin recursos ni Compose.

private const val PORCIENTO = 100
private const val UN_MINUTO_MS = 60_000L

/** Un récord para la fila del perfil: el último récord batido de un tramo. */
internal data class FilaRecord(
    val tramoId: String,
    val nombre: String,
    val fechaMs: Long,
    val tiempoMs: Long,
    val mejoraMs: Long,
)

/**
 * Las [max] filas de récords: el más reciente de cada tramo distinto, sin quitar ninguna mejora por grande que sea.
 */
internal fun filasRecords(
    records: List<RecordBatido>,
    max: Int,
): List<FilaRecord> =
    records
        .sortedByDescending { it.fechaMs }
        .distinctBy { it.tramoId }
        .take(max)
        .map { FilaRecord(it.tramoId, it.nombreTramo, it.fechaMs, it.tiempoMs, it.mejoraMs) }

/** Cuántos tramos distintos tienen algún récord: lo que cuenta el encabezado del bloque, igual que sus filas. */
internal fun tramosConRecord(records: List<RecordBatido>): Int = records.distinctBy { it.tramoId }.size

/** «9,8 s» por debajo del minuto y «1:12» desde él: lo que mejora un récord. */
internal fun formatoMejora(ms: Long): String {
    val m = ms.coerceAtLeast(0L)
    return if (m < UN_MINUTO_MS) {
        FormatoEs.decimal(m / 1_000.0, 1) + " s"
    } else {
        val segundos = m / 1_000
        String.format(Locale.ROOT, "%d:%02d", segundos / 60, segundos % 60)
    }
}

/** El nombre de un tramo descompuesto: placa, rango de kilómetros y si va hacia kilómetros mayores. */
internal data class TramoLegible(
    val ref: String?,
    val rango: String?,
    val ascendente: Boolean?,
    val nombre: String,
)

private val InicioReferencia = Regex("""^([A-Za-z]{1,3}-\d{1,4}[A-Za-z]?)""")
private val RangoKm = Regex("""km\s*~?(\d+(?:,\d+)?)\s*→\s*~?(\d+(?:,\d+)?)""")

private fun numeroEs(texto: String): Double = texto.replace(',', '.').toDouble()

private fun sinCeroFinal(texto: String): String = if (texto.endsWith(",0")) texto.dropLast(2) else texto

/** Separa «Ma-15 · km ~20,1→~32,4 · hacia Manacor» en placa y «km 20,1–32,4»; sin ellos, el nombre tal cual. */
internal fun tramoLegible(nombre: String): TramoLegible {
    val ref = InicioReferencia.find(nombre.trim())?.groupValues?.get(1)
    val km = RangoKm.find(nombre)?.groupValues
    val rango = km?.let { "km ${sinCeroFinal(it[1])}–${sinCeroFinal(it[2])}" }
    val ascendente = km?.let { numeroEs(it[1]) <= numeroEs(it[2]) }
    return TramoLegible(ref, rango, ascendente, nombre)
}

/** Una carretera del bloque «Tus carreteras»: [viajes] es en cuántos viajes se pasó (null si no se sabe). */
internal data class FilaCarretera(
    val nombre: String,
    val km: Double,
    val viajes: Int?,
)

/** Las [max] carreteras con referencia más conducidas y cuántas hay en total; las calles no cuentan. */
internal fun carreterasConReferencia(
    vias: ResumenVias?,
    carne: List<CarreteraCarne>,
    max: Int,
): Pair<List<FilaCarretera>, Int> {
    val todas = vias?.carreteras.orEmpty().filter { it.conReferencia }
    val viajes = carne.associate { it.nombre.trim().uppercase() to it.viajes }
    val filas = todas.take(max).map { FilaCarretera(it.nombre, it.km, viajes[it.nombre.trim().uppercase()]) }
    return filas to todas.size
}

/** Porcentaje entero de cada tipo con kilómetros, el mayor primero (los que redondean a 0 % no salen). */
internal fun repartoPorTipo(vias: ResumenVias): List<Pair<TipoVia, Int>> =
    TipoVia.entries
        .map { it to (vias.fraccion(it) * PORCIENTO).roundToInt() }
        .filter { it.second > 0 }
        .sortedByDescending { it.second }
