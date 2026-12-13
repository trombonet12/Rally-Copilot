package app.trombito.rallycopilot.ui.perfil

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.analisis.ResumenMes
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.comun.HojaInferiorWrc
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.CifraPequena
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Radios
import app.trombito.rallycopilot.ui.theme.Titulo
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

const val ETIQUETA_PERFIL_COMPARTIR = "perfil-compartir"
const val ETIQUETA_PERFIL_HOJA_COMPARTIR = "perfil-hoja-compartir"
const val ETIQUETA_PERFIL_HOJA_BOTON = "perfil-hoja-compartir-boton"
const val ETIQUETA_PERFIL_HOJA_FALLO = "perfil-hoja-compartir-fallo"
const val ETIQUETA_PERFIL_HOJA_VACIA = "perfil-hoja-compartir-vacia"
const val ETIQUETA_PERFIL_HOJA_VISTA = "perfil-hoja-compartir-vista"
const val ETIQUETA_PERFIL_HOJA_MES_ANTERIOR = "perfil-hoja-compartir-mes-anterior"
const val ETIQUETA_PERFIL_HOJA_MES_SIGUIENTE = "perfil-hoja-compartir-mes-siguiente"
const val ETIQUETA_PERFIL_HOJA_MES = "perfil-hoja-compartir-mes"

private val ALTO_VISTA_PREVIA = 300.dp

private val ES: Locale = Locale.forLanguageTag("es-ES")

/** «noviembre 2026»: el mes en minúsculas y el año. */
internal fun nombreMes(resumen: ResumenMes): String =
    "${resumen.mes.month.getDisplayName(TextStyle.FULL, ES)} ${resumen.mes.year}"

/** El icono de compartir de la barra superior: un objetivo de 48 dp que abre la hoja con el resumen del mes. */
@Composable
internal fun BotonCompartirBarra(onClick: () -> Unit) {
    val descripcion = stringResource(R.string.perfil_compartir_accion)
    IconButton(
        onClick = onClick,
        modifier =
            Modifier
                .size(Medidas.zonaTactil)
                .testTag(ETIQUETA_PERFIL_COMPARTIR)
                .semantics { contentDescription = descripcion },
    ) {
        Icon(
            imageVector = Iconos.Compartir,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Lo que hace la hoja de compartir: [onCompartir] el resumen mostrado, [alCerrar] y [onMes] al elegir otro mes del
 * selector.
 */
internal data class AccionesHoja(
    val onCompartir: (ResumenMes) -> Unit,
    val alCerrar: () -> Unit,
    val onMes: (YearMonth) -> Unit = {},
)

/**
 * Hoja inferior de compartir: el mes con sus cifras y el botón «Compartir», que dibuja el póster (sin mapa ni lugares)
 * y abre el menú de Android vía [AccionesHoja.onCompartir]. Sin salidas en el mes no hay nada que compartir y lo dice.
 * [AccionesHoja.alCerrar] la cierra, también al tocar fuera; [fallo] avisa de que no se pudo preparar la imagen. Con
 * más de un mes en [meses] (del más antiguo al más reciente) hay un selector ‹ › para elegir otro mes. [vistaPrevia]
 * dibuja el póster del resumen para la vista previa (null: se enseñan las cifras).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HojaCompartirMes(
    resumen: ResumenMes,
    fallo: Boolean,
    acciones: AccionesHoja,
    meses: List<YearMonth> = emptyList(),
    vistaPrevia: suspend (ResumenMes) -> Bitmap? = { null },
) {
    val (onCompartir, alCerrar, onMes) = acciones
    val mes = nombreMes(resumen)
    ModalBottomSheet(
        onDismissRequest = alCerrar,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.testTag(ETIQUETA_PERFIL_HOJA_COMPARTIR),
        sheetMaxWidth = Dp.Unspecified,
        shape = Radios.formaHoja,
        containerColor = Color.Transparent,
        dragHandle = null,
    ) {
        HojaInferiorWrc {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Espacio.m)) {
                Text(
                    text = stringResource(R.string.perfil_mes_titulo, mes),
                    style = Titulo,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { heading() },
                )
                if (meses.size > 1) SelectorMes(meses, resumen.mes, mes, onMes)
                if (resumen.viajes == 0) {
                    Text(
                        text = stringResource(R.string.perfil_compartir_sin_salidas),
                        style = Ayuda,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag(ETIQUETA_PERFIL_HOJA_VACIA),
                    )
                } else {
                    VistaPreviaOCifras(resumen, mes, vistaPrevia)
                    BotonCompartirMes(mes) { onCompartir(resumen) }
                    Text(
                        text = stringResource(R.string.perfil_compartir_privacidad),
                        style = Ayuda,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (fallo) {
                        Text(
                            text = stringResource(R.string.perfil_compartir_fallo),
                            style = Ayuda,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag(ETIQUETA_PERFIL_HOJA_FALLO),
                        )
                    }
                }
            }
        }
    }
}

/** El selector de mes: ‹ anterior, el mes elegido y › siguiente; cada flecha se apaga en su extremo. */
@Composable
private fun SelectorMes(
    meses: List<YearMonth>,
    elegido: YearMonth,
    nombre: String,
    onMes: (YearMonth) -> Unit,
) {
    val indice = meses.indexOf(elegido)
    val anterior = meses.getOrNull(indice - 1)?.takeIf { indice > 0 }
    val siguiente = if (indice >= 0) meses.getOrNull(indice + 1) else null
    val descripcion = stringResource(R.string.perfil_mes_elegido, nombre)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = { anterior?.let(onMes) },
            enabled = anterior != null,
            modifier = Modifier.heightIn(min = Medidas.zonaTactil).testTag(ETIQUETA_PERFIL_HOJA_MES_ANTERIOR),
        ) {
            Icon(
                Iconos.Siguiente,
                contentDescription = stringResource(R.string.perfil_mes_anterior),
                modifier = Modifier.rotate(180f),
            )
        }
        Text(
            text = nombre,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier =
                Modifier
                    .weight(1f)
                    .testTag(ETIQUETA_PERFIL_HOJA_MES)
                    .semantics { contentDescription = descripcion },
        )
        IconButton(
            onClick = { siguiente?.let(onMes) },
            enabled = siguiente != null,
            modifier = Modifier.heightIn(min = Medidas.zonaTactil).testTag(ETIQUETA_PERFIL_HOJA_MES_SIGUIENTE),
        ) {
            Icon(Iconos.Siguiente, contentDescription = stringResource(R.string.perfil_mes_siguiente))
        }
    }
}

/**
 * El póster tal como saldrá, que dibuja [vistaPrevia] (el ViewModel, fuera del hilo principal); mientras llega, o si
 * no hay, las cifras del mes.
 */
@Composable
private fun VistaPreviaOCifras(
    resumen: ResumenMes,
    mes: String,
    vistaPrevia: suspend (ResumenMes) -> Bitmap?,
) {
    val vista by produceState<ImageBitmap?>(null, resumen) { value = vistaPrevia(resumen)?.asImageBitmap() }
    val poster = vista
    if (poster == null) {
        CifrasDelMes(resumen)
    } else {
        Image(
            bitmap = poster,
            contentDescription = stringResource(R.string.perfil_poster_vista_previa, mes),
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().heightIn(max = ALTO_VISTA_PREVIA).testTag(ETIQUETA_PERFIL_HOJA_VISTA),
        )
    }
}

@Composable
private fun CifrasDelMes(resumen: ResumenMes) {
    val cifras =
        listOf(
            FormatoEs.decimal(resumen.km, 1) to stringResource(R.string.perfil_kpi_km),
            resumen.viajes.toString() to stringResource(R.string.perfil_kpi_viajes),
            carreterasNuevasConReferencia(resumen).size.toString() to
                stringResource(R.string.perfil_kpi_estrenadas),
            resumen.records.size.toString() to stringResource(R.string.perfil_poster_records),
        )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Espacio.s)) {
        cifras.forEach { (valor, etiqueta) ->
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = valor,
                    style = CifraPequena.copy(fontSize = 24.sp, lineHeight = 26.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = etiqueta.uppercase(),
                    style = EtiquetaIcono.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun BotonCompartirMes(
    mes: String,
    onClick: () -> Unit,
) {
    val descripcion = stringResource(R.string.perfil_mes_compartir_accion, mes)
    Button(
        onClick = onClick,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Medidas.zonaTactil)
                .testTag(ETIQUETA_PERFIL_HOJA_BOTON)
                .semantics { contentDescription = descripcion },
    ) {
        Icon(Iconos.Compartir, contentDescription = null)
        Text(
            text = stringResource(R.string.perfil_mes_compartir),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = Espacio.s),
        )
    }
}
