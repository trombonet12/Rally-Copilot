package app.trombito.rallycopilot.ui.perfil

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.perfil.UltimoViaje
import app.trombito.rallycopilot.motor.analisis.RitmoViaje
import app.trombito.rallycopilot.ui.comun.ChipDelta
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.OpcionSegmento
import app.trombito.rallycopilot.ui.comun.SelectorSegmentadoWrc
import app.trombito.rallycopilot.ui.comun.SentidoDelta
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.mistramos.formatearDistanciaTramo
import app.trombito.rallycopilot.ui.mistramos.formatearFechaCorta
import app.trombito.rallycopilot.ui.theme.CifraPequena
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Radios
import kotlin.math.abs

const val ETIQUETA_PERFIL_PERIODO = "perfil-periodo"
const val ETIQUETA_PERFIL_KPI = "perfil-kpi-"
const val ETIQUETA_PERFIL_ULTIMO_VIAJE = "perfil-ultimo-viaje"

private val ANCHO_CONMUTADOR = 220.dp
private val ALTO_DELTA = 24.dp
private val LADO_ICONO_ULTIMO = 22.dp
private const val KPI_POR_FILA = 3

private fun etiquetaKpi(
    tipo: TipoKpi,
    periodo: PeriodoKpi,
): Int =
    when (tipo) {
        TipoKpi.KM -> {
            R.string.perfil_kpi_km
        }

        TipoKpi.VIAJES -> {
            R.string.perfil_kpi_viajes
        }

        TipoKpi.HORAS -> {
            R.string.perfil_kpi_horas
        }

        TipoKpi.RITMO -> {
            R.string.perfil_kpi_ritmo
        }

        TipoKpi.CURVAS -> {
            R.string.perfil_kpi_curvas
        }

        TipoKpi.CARRETERAS -> {
            if (periodo == PeriodoKpi.MES) R.string.perfil_kpi_estrenadas else R.string.perfil_kpi_carreteras
        }
    }

/**
 * El conmutador «Todo / Este mes» y las seis cifras en dos filas de tres, cada una con su delta: en «Todo» lo que se
 * sumó este mes; en «Este mes», el cambio frente al mes anterior.
 */
@Composable
internal fun BloqueKpis(
    kpis: List<KpiPerfil>,
    periodo: PeriodoKpi,
    onPeriodo: (PeriodoKpi) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            SelectorSegmentadoWrc(
                opciones =
                    listOf(
                        OpcionSegmento(PeriodoKpi.TODO, stringResource(R.string.perfil_periodo_todo)),
                        OpcionSegmento(PeriodoKpi.MES, stringResource(R.string.perfil_periodo_mes)),
                    ),
                seleccionada = periodo,
                onSeleccion = onPeriodo,
                modifier = Modifier.width(ANCHO_CONMUTADOR).testTag(ETIQUETA_PERFIL_PERIODO),
            )
        }
        kpis.chunked(KPI_POR_FILA).forEach { fila ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Espacio.s)) {
                fila.forEach { CeldaKpi(it, periodo, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CeldaKpi(
    kpi: KpiPerfil,
    periodo: PeriodoKpi,
    modifier: Modifier,
) {
    val etiqueta = stringResource(etiquetaKpi(kpi.tipo, periodo))
    val descripcion = descripcionKpi(kpi, periodo, etiqueta)
    Surface(
        modifier =
            modifier
                .testTag(ETIQUETA_PERFIL_KPI + kpi.tipo.name.lowercase())
                .clearAndSetSemantics { contentDescription = descripcion },
        shape = Radios.formaTarjeta,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(horizontal = Espacio.m, vertical = Espacio.m)) {
            Text(
                text = kpi.valor ?: stringResource(R.string.perfil_kpi_sin_dato),
                style = CifraPequena.copy(fontSize = 25.sp, lineHeight = 28.sp),
                color =
                    if (kpi.valor == null) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                maxLines = 1,
            )
            Text(
                text = etiqueta.uppercase(),
                style = EtiquetaIcono.copy(fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.3.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            DeltaDeCelda(kpi.delta, periodo)
        }
    }
}

/** Lo que lee TalkBack de una cifra: valor y etiqueta y, si hay, hacia dónde va y frente a qué. */
@Composable
private fun descripcionKpi(
    kpi: KpiPerfil,
    periodo: PeriodoKpi,
    etiqueta: String,
): String {
    if (kpi.valor == null) return stringResource(R.string.perfil_kpi_descripcion_sin_dato, etiqueta)
    val descripcionDelta =
        kpi.delta?.let {
            val verbo =
                if (it.sentido == SentidoDelta.SUBE) {
                    R.string.perfil_kpi_descripcion_sube
                } else {
                    R.string.perfil_kpi_descripcion_baja
                }
            val cuando =
                if (periodo == PeriodoKpi.TODO) R.string.perfil_kpi_cuando_mes else R.string.perfil_kpi_cuando_anterior
            stringResource(verbo, it.texto, stringResource(cuando))
        }
    return listOfNotNull(stringResource(R.string.perfil_kpi_descripcion, kpi.valor, etiqueta), descripcionDelta)
        .joinToString(", ")
}

/** El chip del cambio y, en «Todo», «mes» a su lado; si no cabe en la celda, el sufijo pasa a la línea de abajo. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeltaDeCelda(
    delta: DeltaKpi?,
    periodo: PeriodoKpi,
) {
    Row(
        Modifier.heightIn(min = ALTO_DELTA).padding(top = Espacio.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (delta != null) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Espacio.xs),
                verticalArrangement = Arrangement.spacedBy(Espacio.xs),
            ) {
                ChipDelta(delta.texto, delta.sentido, delta.favorable)
                if (periodo == PeriodoKpi.TODO) {
                    Text(
                        text = stringResource(R.string.perfil_kpi_este_mes),
                        style = EtiquetaIcono.copy(fontWeight = FontWeight.Normal),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Fila del último viaje: fecha, kilómetros y ritmo en marcha, con la diferencia frente a tu ritmo habitual en un chip.
 * Tocarla abre su resumen.
 */
@Composable
internal fun FilaUltimoViaje(
    ultimo: UltimoViaje,
    ritmo: RitmoViaje?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accion = stringResource(R.string.perfil_ultimo_accion)
    val distancia = formatearDistanciaTramo(ultimo.distanciaM)
    val diferencia = ritmo?.takeUnless { it.comoSiempre }?.diferenciaKmh
    TarjetaWrc(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = Medidas.zonaTactil)
                .testTag(ETIQUETA_PERFIL_ULTIMO_VIAJE)
                .semantics(mergeDescendants = true) { onClick(label = accion, action = null) },
        relleno = Espacio.m,
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espacio.m)) {
            Icon(
                Iconos.Bandera,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(LADO_ICONO_ULTIMO),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.perfil_ultimo_titulo_fecha, formatearFechaCorta(ultimo.inicioMs)),
                    style = Cuerpo.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text =
                        if (ritmo != null) {
                            stringResource(R.string.perfil_ultimo_km_ritmo, distancia, ritmo.kmh)
                        } else {
                            distancia
                        },
                    style = EtiquetaIcono.copy(fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (diferencia != null) ChipRitmoUltimo(diferencia)
            Icon(
                Iconos.FlechaDerecha,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** La diferencia (km/h) del ritmo del último viaje con el habitual: más rápido sube en verde, más lento baja. */
@Composable
private fun ChipRitmoUltimo(diferencia: Int) {
    val sube = diferencia > 0
    ChipDelta(
        texto = stringResource(R.string.perfil_ultimo_delta, abs(diferencia)),
        sentido = if (sube) SentidoDelta.SUBE else SentidoDelta.BAJA,
        favorable = sube,
        descripcion =
            stringResource(
                if (sube) R.string.perfil_ultimo_delta_encima else R.string.perfil_ultimo_delta_debajo,
                abs(diferencia),
            ),
    )
}
