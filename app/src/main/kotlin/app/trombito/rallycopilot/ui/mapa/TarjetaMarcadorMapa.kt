package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.theme.Radios
import app.trombito.rallycopilot.ui.theme.SobreMapa
import kotlinx.coroutines.delay

const val ETIQUETA_MARCADOR_FICHA = "marcador-ficha"
const val ETIQUETA_MARCADOR_FICHA_TITULO = "marcador-ficha-titulo"
const val ETIQUETA_MARCADOR_FICHA_FILA = "marcador-ficha-fila"
const val ETIQUETA_MARCADOR_FICHA_CERRAR = "marcador-ficha-cerrar"

private val ANCHO_MAXIMO = 360.dp
private val LADO_INSIGNIA = 36.dp
private val LADO_CERRAR = 48.dp

/** Lo que se queda la tarjeta de un fantasma o un coche tocado antes de cerrarse sola. */
const val DURACION_FICHA_MARCADOR_MS = 4_000L

/**
 * Cierra sola la tarjeta [ficha] pasados [duracionMs] desde que se abre ([onCerrar]). El tiempo cuenta por marcador (su
 * [FichaMarcador.clave]): la tarjeta se rehace cada segundo con datos nuevos y eso no reinicia la cuenta; abrir la de
 * otro marcador sí. Sin tarjeta no hace nada. No dibuja nada.
 */
@Composable
fun CierreAutomaticoFicha(
    ficha: FichaMarcador?,
    onCerrar: () -> Unit,
    duracionMs: Long = DURACION_FICHA_MARCADOR_MS,
) {
    val cerrar by rememberUpdatedState(onCerrar)
    val abierta = ficha != null
    LaunchedEffect(ficha?.clave, abierta) {
        if (abierta) {
            delay(duracionMs)
            cerrar()
        }
    }
}

/**
 * Tarjeta pequeña de un fantasma o de un coche del grupo tocado en el mapa (ver [fichaDeFeature]): arriba su insignia
 * con la inicial en el color de su flecha y su nombre; debajo, una fila por dato conocido (distancia en metros,
 * diferencia en segundos y velocidad). Sigue el tema claro u oscuro como las demás tarjetas sobre el mapa. Es la única
 * forma de ver el nombre, la velocidad y la distancia de un fantasma o coche (no hay rótulo fijo en el mapa). Se cierra
 * con la X, tocando otra cosa del mapa o sola a los [DURACION_FICHA_MARCADOR_MS] (ver [CierreAutomaticoFicha]).
 */
@Composable
fun TarjetaMarcadorMapa(
    ficha: FichaMarcador,
    onCerrar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val recursos = LocalContext.current.resources
    val descripcion =
        remember(ficha, recursos) {
            val datos =
                ficha.filas.joinToString(". ") {
                    recursos.getString(R.string.fantasma_ficha_fila_descripcion, it.etiqueta, it.valor)
                }
            recursos.getString(R.string.fantasma_ficha_descripcion, ficha.titulo, datos)
        }
    Row(
        modifier =
            modifier
                .widthIn(max = ANCHO_MAXIMO)
                .fillMaxWidth()
                .testTag(ETIQUETA_MARCADOR_FICHA)
                .background(SobreMapa.panel, Radios.formaTarjeta)
                .border(2.dp, SobreMapa.acento, Radios.formaTarjeta)
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Insignia(ficha)
        Column(
            modifier = Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = descripcion },
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = ficha.titulo,
                color = SobreMapa.texto,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag(ETIQUETA_MARCADOR_FICHA_TITULO),
            )
            ficha.filas.forEach { fila -> FilaDeFicha(fila) }
        }
        IconButton(
            onClick = onCerrar,
            modifier = Modifier.size(LADO_CERRAR).testTag(ETIQUETA_MARCADOR_FICHA_CERRAR),
        ) {
            Icon(
                imageVector = Iconos.Cerrar,
                contentDescription = stringResource(R.string.fantasma_ficha_cerrar),
                tint = SobreMapa.texto,
            )
        }
    }
}

/** Círculo con el color de la flecha y su inicial, igual que en el mapa (letra clara u oscura según el contraste). */
@Composable
private fun Insignia(ficha: FichaMarcador) {
    val letra = Color(android.graphics.Color.parseColor(colorTextoInicial(ficha.color)))
    Box(
        modifier =
            Modifier
                .size(LADO_INSIGNIA)
                .background(Color(ficha.color), Radios.formaCirculo)
                .border(2.dp, SobreMapa.texto, Radios.formaCirculo)
                .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = ficha.inicial,
            color = letra,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun FilaDeFicha(fila: FilaFicha) {
    Row(
        modifier = Modifier.fillMaxWidth().testTag(ETIQUETA_MARCADOR_FICHA_FILA),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = fila.etiqueta,
            color = SobreMapa.textoSecundario,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = fila.valor,
            color = SobreMapa.texto,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}
