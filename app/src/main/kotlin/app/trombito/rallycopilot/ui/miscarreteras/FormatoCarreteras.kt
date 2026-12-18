package app.trombito.rallycopilot.ui.miscarreteras

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val ES: Locale = Locale.forLanguageTag("es-ES")
private val FECHA: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", ES)
private val FECHA_CORTA: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", ES)
private const val UNA_DECIMA = 10.0
private const val CIFRA_SIN_DECIMALES = 100.0
private const val MILES = 1_000
private const val DIEZ_MILES = 10_000

/** Curvas por kilómetro con coma decimal y sin «,0» sobrante: «7», «6,5». */
internal fun formatoCurvasPorKm(valor: Double): String {
    val decimas = (valor * UNA_DECIMA).roundToInt()
    return if (decimas % UNA_DECIMA.toInt() == 0) {
        (decimas / UNA_DECIMA.toInt()).toString()
    } else {
        String.format(ES, "%.1f", decimas / UNA_DECIMA)
    }
}

/** Una cifra de la ficha en pocos caracteres: sin decimales desde 100 («438») y con ellos por debajo («74,3»). */
internal fun formatoCifra(valor: Double): String =
    if (valor >= CIFRA_SIN_DECIMALES) valor.roundToInt().toString() else formatoCurvasPorKm(valor)

/** Un recuento corto para una columna estrecha: «850», «1,5k», «12k». */
internal fun formatoRecuento(cuenta: Int): String =
    when {
        cuenta < MILES -> cuenta.toString()
        cuenta < DIEZ_MILES -> formatoCurvasPorKm(cuenta / MILES.toDouble()) + "k"
        else -> (cuenta / MILES.toDouble()).roundToInt().toString() + "k"
    }

/** Un punto kilométrico con una décima y coma decimal: «20,1». */
internal fun formatoKm(km: Double): String = String.format(ES, "%.1f", km)

/** Los kilómetros enteros de una marca de la regla: «62». */
internal fun formatoMarcaKm(km: Double): String = km.roundToInt().toString()

/** Fecha corta con año: «12 nov 2026», en la zona horaria [zona]. */
internal fun formatoFecha(
    epochMs: Long,
    zona: ZoneId = ZoneId.systemDefault(),
): String = FECHA.format(Instant.ofEpochMilli(epochMs).atZone(zona))

/** Fecha corta sin año: «10 dic», en la zona horaria [zona]. */
internal fun formatoFechaCorta(
    epochMs: Long,
    zona: ZoneId = ZoneId.systemDefault(),
): String = FECHA_CORTA.format(Instant.ofEpochMilli(epochMs).atZone(zona))

/** La diferencia entre dos kilómetros, siempre positiva. */
internal fun largoKm(
    desde: Double,
    hasta: Double,
): Double = abs(hasta - desde)
