package app.trombito.rallycopilot.ui.resumen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.fuerzas.PicoG
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.bordeRosaG
import app.trombito.rallycopilot.ui.comun.formatearG
import app.trombito.rallycopilot.ui.comun.maniobrasDePico
import app.trombito.rallycopilot.ui.comun.textoTipoPico
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.CifraPequena
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Radios
import app.trombito.rallycopilot.ui.theme.RojoAcento
import kotlin.math.roundToInt

const val ETIQUETA_RESUMEN_PICOS = "resumen-picos"
const val ETIQUETA_RESUMEN_PICO_PREFIJO = "resumen-pico-"
const val ETIQUETA_RESUMEN_PICOS_LINEA = "resumen-picos-linea"
private val LADO_INSIGNIA = 28.dp
private val LADO_INSIGNIA_LINEA = 24.dp
private val ALTO_PISTA_LINEA = 4.dp
private val ALTO_LINEA_TIEMPO = 28.dp
private const val S_POR_MIN = 60.0
private const val ALFA_FILA_ENFOCADA = 0.7f

/**
 * Los picos de G de mayor a menor: número, iconos del tipo, g, barra sobre la escala de la rosa y minuto del viaje.
 * Tocar una fila la enfoca en el mapa ([onEnfocar] recibe su índice) y una línea de tiempo dice en qué parte del viaje
 * fueron. [duracionS] es lo que dura el viaje y [enfocado] el índice del pico que se está mirando en el mapa.
 */
@Composable
internal fun TarjetaPicos(
    picos: List<PicoG>,
    duracionS: Double,
    enfocado: Int?,
    onEnfocar: (Int) -> Unit,
) {
    if (picos.isEmpty()) return
    val borde = bordeRosaG(picos)
    TarjetaWrc(Modifier.fillMaxWidth().testTag(ETIQUETA_RESUMEN_PICOS)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espacio.s)) {
            TituloSeccion(stringResource(R.string.resumen_picos_titulo))
            Text(
                text = stringResource(R.string.resumen_picos_subtitulo),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        picos.forEachIndexed { i, pico -> FilaPico(i, pico, borde, i == enfocado) { onEnfocar(i) } }
        LineaDeTiempo(picos, duracionS)
    }
}

@Composable
private fun FilaPico(
    indice: Int,
    pico: PicoG,
    borde: Double,
    enfocado: Boolean,
    alTocar: () -> Unit,
) {
    val tipo = stringResource(textoTipoPico(pico.tipo))
    val minuto = (pico.segundo / S_POR_MIN).toInt()
    val descripcion = stringResource(R.string.resumen_pico_descripcion, indice + 1, tipo, formatearG(pico.g), minuto)
    val estadoEnfocado = stringResource(R.string.resumen_pico_enfocado)
    val fondo =
        if (enfocado) MaterialTheme.colorScheme.primaryContainer.copy(alpha = ALFA_FILA_ENFOCADA) else Color.Transparent
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Medidas.zonaTactil)
                .clip(Radios.formaTarjeta)
                .background(fondo)
                .testTag(ETIQUETA_RESUMEN_PICO_PREFIJO + indice)
                .clickable(role = Role.Button, onClick = alTocar)
                .semantics {
                    contentDescription = descripcion
                    if (enfocado) stateDescription = estadoEnfocado
                }.padding(horizontal = Espacio.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        InsigniaPico(indice + 1, LADO_INSIGNIA, primero = indice == 0)
        Row(Modifier.widthIn(min = ICONO_MANIOBRA * 2 + Espacio.xs)) {
            maniobrasDePico(pico.tipo).forEach { IconoManiobra(it, MaterialTheme.colorScheme.onSurface) }
        }
        Text(
            text = stringResource(R.string.estilo_valor_g, formatearG(pico.g)),
            style = CifraPequena.copy(fontSize = 18.sp),
            color = MaterialTheme.colorScheme.onSurface,
        )
        BarraProporcion(
            fraccion = (pico.g / borde).toFloat(),
            color = if (indice == 0) RojoAcento else MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.resumen_pico_minuto, minuto),
            style = Ayuda,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Icon(
            Iconos.MiUbicacion,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(ICONO_MANIOBRA + Espacio.xs),
        )
    }
}

/** El número de un pico en un círculo: rojo el mayor, latón el resto (el mismo en la rosa, la lista y el mapa). */
@Composable
private fun InsigniaPico(
    numero: Int,
    lado: Dp,
    primero: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .size(lado)
                .clip(CircleShape)
                .background(if (primero) RojoAcento else MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = numero.toString(),
            style = EtiquetaIcono.copy(fontWeight = FontWeight.Bold),
            color = if (primero) Color.White else MaterialTheme.colorScheme.onPrimary,
        )
    }
}

/** Una pista con una marca numerada por pico, de la salida a la llegada: se ve si fueron al salir o al llegar. */
@Composable
private fun LineaDeTiempo(
    picos: List<PicoG>,
    duracionS: Double,
) {
    val descripcion = stringResource(R.string.resumen_picos_linea_descripcion)
    val duracion = maxOf(duracionS, picos.maxOf { it.segundo }, 1.0)
    val pista = MaterialTheme.colorScheme.surfaceVariant
    Column(
        Modifier
            .fillMaxWidth()
            .testTag(ETIQUETA_RESUMEN_PICOS_LINEA)
            .clearAndSetSemantics { contentDescription = descripcion },
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(ALTO_LINEA_TIEMPO)) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .height(ALTO_PISTA_LINEA)
                    .clip(CircleShape)
                    .background(pista),
            )
            // De atrás adelante: el pico 1 queda encima si dos marcas se tocan.
            picos.indices.reversed().forEach { i ->
                val fraccion = (picos[i].segundo / duracion).coerceIn(0.0, 1.0).toFloat()
                InsigniaPico(
                    numero = i + 1,
                    lado = LADO_INSIGNIA_LINEA,
                    primero = i == 0,
                    modifier =
                        Modifier
                            .align(Alignment.CenterStart)
                            .offset(x = (maxWidth - LADO_INSIGNIA_LINEA) * fraccion),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = stringResource(R.string.resumen_picos_inicio),
                style = EtiquetaIcono,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.resumen_picos_fin, (duracion / S_POR_MIN).roundToInt().coerceAtLeast(1)),
                style = EtiquetaIcono,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
