package app.trombito.rallycopilot.ui.perfil

import app.trombito.rallycopilot.domain.perfil.AnalisisPerfil
import app.trombito.rallycopilot.domain.perfil.ConduccionPerfil
import app.trombito.rallycopilot.domain.perfil.TemporadaPiloto
import app.trombito.rallycopilot.motor.analisis.ResumenMes
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.comun.SentidoDelta
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// Las cifras y filas que dibuja el perfil, calculadas de lo que ya entregan la temporada, la conducción y el tablero.
// Todo es puro (sin recursos ni Compose) para poder probarlo sin pantalla.

private const val PORCIENTO = 100
private const val KM_SIN_DECIMALES = 100.0
private const val DIEZ_MIL = 10_000

/** Las seis cifras de la rejilla, en el orden en que se dibujan (tres por fila). */
enum class TipoKpi { KM, VIAJES, HORAS, RITMO, CURVAS, CARRETERAS }

/** Lo que cambió una cifra: [texto] sin signo, hacia dónde va y si es bueno (todo lo que sube lo es). */
data class DeltaKpi(
    val texto: String,
    val sentido: SentidoDelta,
    val favorable: Boolean?,
)

/** Una cifra de la rejilla; [valor] es null si aún no se sabe («–»), y [delta] null si no hay con qué compararla. */
data class KpiPerfil(
    val tipo: TipoKpi,
    val valor: String?,
    val delta: DeltaKpi? = null,
)

/** Entero con punto de millar desde las cinco cifras («12.345»); de cuatro o menos, sin punto («1540»). */
internal fun entero(n: Int): String =
    if (n < DIEZ_MIL) n.toString() else String.format(Locale.ROOT, "%,d", n).replace(',', '.')

internal fun kilometrosSinUnidad(km: Double): String = FormatoEs.decimal(km, if (km >= KM_SIN_DECIMALES) 0 else 1)

/** Una carretera con referencia tiene forma de placa («Ma-10», «A-7», «N-VI»): las calles y los caminos no. */
private val FormaReferencia = Regex("""^[A-Za-z]{1,3}-\s?(\d{1,4}|[IVX]{1,5})[A-Za-z]?$""")

internal fun tieneReferencia(nombre: String): Boolean = FormaReferencia.matches(nombre.trim())

/**
 * Las carreteras estrenadas en el mes que tienen referencia: la única definición de «carreteras nuevas» para las
 * cifras, la hoja de compartir y el póster (las calles con solo nombre no cuentan).
 */
internal fun carreterasNuevasConReferencia(resumen: ResumenMes): List<String> =
    resumen.carreterasNuevas.filter(::tieneReferencia)

private fun delta(
    n: Double,
    texto: String,
): DeltaKpi? =
    when {
        n > 0 -> DeltaKpi(texto, SentidoDelta.SUBE, true)
        n < 0 -> DeltaKpi(texto, SentidoDelta.BAJA, false)
        else -> null
    }

private fun porcentajeFrente(
    actual: Double,
    anterior: Double,
): DeltaKpi? =
    if (anterior <= 0.0) {
        null
    } else {
        val cambio = (actual - anterior) / anterior * PORCIENTO
        // Un cambio que redondea a 0 % no es un cambio: sin chip.
        if (abs(cambio).roundToInt() == 0) null else delta(cambio, "${abs(cambio).roundToInt()} %")
    }

/**
 * Las seis cifras de la rejilla. Con [PeriodoKpi.TODO] son los acumulados y el delta es lo que se sumó este mes; con
 * [PeriodoKpi.MES] son las del mes en curso y el delta es el cambio frente al mes anterior (en porcentaje, salvo los
 * viajes y el ritmo, que van en unidades). Las horas, el ritmo y las curvas de cada mes salen de [analisis]; sin ese
 * dato la cifra sale sin valor («–»). [ritmoKmh] es el ritmo en marcha de todos los viajes.
 */
internal fun kpisPerfil(
    datos: TemporadaPiloto,
    conduccion: ConduccionPerfil?,
    ritmoKmh: Int?,
    periodo: PeriodoKpi,
    analisis: AnalisisPerfil = AnalisisPerfil(),
): List<KpiPerfil> =
    if (periodo == PeriodoKpi.TODO) {
        kpisDeTodo(datos, conduccion, ritmoKmh, analisis)
    } else {
        kpisDelMes(datos, analisis)
    }

private fun kpisDeTodo(
    datos: TemporadaPiloto,
    conduccion: ConduccionPerfil?,
    ritmoKmh: Int?,
    analisis: AnalisisPerfil,
): List<KpiPerfil> {
    val temporada = datos.temporada
    val mes = temporada.resumenMes
    val nuevas = carreterasNuevasConReferencia(mes).size
    val esteMes = analisis.delMes(mes.mes)
    val horas = conduccion?.resumen?.horas?.takeIf { it > 0.0 }
    val horasMes = esteMes?.horas?.takeIf { it > 0.0 }
    val curvasMes = esteMes?.curvas?.takeIf { it > 0 }
    return listOf(
        KpiPerfil(TipoKpi.KM, kilometrosSinUnidad(temporada.kmTotales), delta(mes.km, kilometrosSinUnidad(mes.km))),
        KpiPerfil(TipoKpi.VIAJES, temporada.viajes.toString(), delta(mes.viajes.toDouble(), mes.viajes.toString())),
        KpiPerfil(
            TipoKpi.HORAS,
            horas?.let { FormatoEs.decimal(it, 1) },
            horasMes?.let { delta(it, FormatoEs.decimal(it, 1)) },
        ),
        KpiPerfil(TipoKpi.RITMO, ritmoKmh?.toString()),
        KpiPerfil(
            TipoKpi.CURVAS,
            (conduccion?.resumen?.curvas ?: datos.curvas)?.let(::entero),
            curvasMes?.let { delta(it.toDouble(), entero(it)) },
        ),
        KpiPerfil(
            TipoKpi.CARRETERAS,
            (conduccion?.resumen?.vias?.carreterasConReferencia ?: datos.carne.count { tieneReferencia(it.nombre) })
                .toString(),
            delta(nuevas.toDouble(), nuevas.toString()),
        ),
    )
}

private fun kpisDelMes(
    datos: TemporadaPiloto,
    analisis: AnalisisPerfil,
): List<KpiPerfil> {
    val temporada = datos.temporada
    val mes = temporada.resumenMes
    val anterior = temporada.kmPorMes.firstOrNull { it.mes == mes.mes.minusMonths(1) }
    val esteMes = analisis.delMes(mes.mes)
    val antes = analisis.delMes(mes.mes.minusMonths(1))
    val diferenciaViajes = mes.viajes - (anterior?.viajes ?: 0)
    val horasMes = esteMes?.horas?.takeIf { it > 0.0 }
    val curvasMes = esteMes?.curvas?.takeIf { it > 0 }
    val ritmoMes = esteMes?.ritmoKmh
    val ritmoAntes = antes?.ritmoKmh
    val diferenciaRitmo = if (ritmoMes != null && ritmoAntes != null) ritmoMes - ritmoAntes else null
    return listOf(
        KpiPerfil(TipoKpi.KM, kilometrosSinUnidad(mes.km), anterior?.let { porcentajeFrente(mes.km, it.km) }),
        KpiPerfil(
            TipoKpi.VIAJES,
            mes.viajes.toString(),
            anterior?.let { delta(diferenciaViajes.toDouble(), abs(diferenciaViajes).toString()) },
        ),
        KpiPerfil(
            TipoKpi.HORAS,
            horasMes?.let { FormatoEs.decimal(it, 1) },
            horasMes?.let { actual -> antes?.let { porcentajeFrente(actual, it.horas) } },
        ),
        KpiPerfil(
            TipoKpi.RITMO,
            ritmoMes?.toString(),
            diferenciaRitmo?.let { delta(it.toDouble(), abs(it).toString()) },
        ),
        KpiPerfil(
            TipoKpi.CURVAS,
            curvasMes?.let(::entero),
            curvasMes?.let { actual -> antes?.let { porcentajeFrente(actual.toDouble(), it.curvas.toDouble()) } },
        ),
        KpiPerfil(TipoKpi.CARRETERAS, carreterasNuevasConReferencia(mes).size.toString()),
    )
}

/** «faltan N pts»: los puntos que quedan hasta el siguiente nivel; null en el último nivel. */
internal fun puntosQueFaltan(
    puntos: Int,
    umbralSiguiente: Int?,
): Int? = umbralSiguiente?.let { (it - puntos).coerceAtLeast(0) }
