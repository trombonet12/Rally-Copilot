package app.trombito.rallycopilot.ui.tramos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.theme.CifraMedia
import app.trombito.rallycopilot.ui.theme.RojoAcento

const val ETIQUETA_CRONO_MINI = "crono-mini"

/** El botón de salida (icono de semáforo) de la salida manual, junto al «LISTO». */
const val ETIQUETA_CRONO_SALIDA = "crono-salida"

/** Tamaño del cronómetro pequeño: el de siempre, el de 20 sp del guiado o el grande ámbar de la hoja libre. */
enum class EscalaCronoMini { NORMAL, COMPACTO, GRANDE }

private val ALTO_BOTON_SALIDA = 56.dp

/**
 * Cronómetro pequeño de la conducción, para tramos nuevos o sin tramo: icono y «mm:ss» (sin décimas, para no competir
 * con las notas). Va en el panel inferior, junto a la velocidad; usa los colores del tema del panel. Sin región viva:
 * TalkBack lo lee solo si se enfoca. Mientras la conducción está lista (sin salida aún, [CronoEnCurso.enMarcha] false)
 * muestra «LISTO» con un pulso suave de alfa en vez de 00:00. Si además la salida es manual
 * ([CronoEnCurso.esperaSalidaManual]) y hay [onSalida], a su lado va el botón de icono rojo con el
 * semáforo de salida (56 dp de alto).
 */
@Composable
fun CronometroMini(
    crono: CronoEnCurso,
    modifier: Modifier = Modifier,
    reloj: () -> Long = System::currentTimeMillis,
    onSalida: (() -> Unit)? = null,
    escala: EscalaCronoMini = EscalaCronoMini.NORMAL,
) {
    val transcurrido = rememberTranscurridoMs(crono, reloj, PERIODO_MINI_MS)
    val recursos = LocalContext.current.resources
    val listo = !crono.enMarcha
    val descripcion: () -> String = {
        if (listo) {
            recursos.getString(R.string.crono_listo_descripcion)
        } else {
            recursos.getString(R.string.crono_mini_descripcion, descripcionTiempo(recursos, transcurrido()))
        }
    }
    val alfa = if (listo) rememberAlfaListo() else 1f
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val conBoton = listo && crono.esperaSalidaManual && onSalida != null
        // Con el botón, las cifras ceden (su «LISTO» se encoge) y el botón conserva siempre su ancho.
        Cifras(
            listo,
            transcurrido,
            descripcion,
            alfa,
            escala,
            if (conBoton) Modifier.weight(1f, fill = false) else Modifier,
        )
        if (conBoton) BotonSalida(onSalida)
    }
}

/** Icono y «mm:ss» (o «LISTO»), con una sola descripción para TalkBack. */
@Composable
@Suppress("LongParameterList") // estado ya resuelto por el llamador
private fun Cifras(
    listo: Boolean,
    transcurrido: () -> Long,
    descripcion: () -> String,
    alfa: Float,
    escala: EscalaCronoMini,
    modifier: Modifier = Modifier,
) {
    val grande = escala == EscalaCronoMini.GRANDE
    // El compacto (guiando) comparte fila con el pie de la ruta: menos margen y las cifras ceden si no caben.
    val compacto = escala == EscalaCronoMini.COMPACTO
    Row(
        modifier =
            modifier
                .padding(horizontal = if (compacto) 4.dp else 8.dp, vertical = 2.dp)
                .testTag(ETIQUETA_CRONO_MINI)
                .clearAndSetSemantics { contentDescription = descripcion() },
        horizontalArrangement = Arrangement.spacedBy(if (compacto) 4.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Iconos.Cronometro,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(if (grande) 28.dp else 20.dp),
        )
        Text(
            text =
                if (listo) {
                    stringResource(
                        R.string.crono_listo,
                    )
                } else {
                    formatearTiempo(transcurrido(), conDecimas = false)
                },
            style =
                when (escala) {
                    EscalaCronoMini.GRANDE -> {
                        CifraMedia.copy(fontFeatureSettings = "tnum")
                    }

                    EscalaCronoMini.COMPACTO -> {
                        TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")
                    }

                    EscalaCronoMini.NORMAL -> {
                        TextStyle(
                            fontSize = MaterialTheme.typography.titleMedium.fontSize,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        )
                    }
                },
            color = if (grande) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            autoSize =
                when {
                    listo && grande -> TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 40.sp, stepSize = 1.sp)
                    compacto -> TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 20.sp, stepSize = 1.sp)
                    else -> null
                },
            modifier = Modifier.alpha(alfa).testTag(ETIQUETA_CRONO_TIEMPO),
        )
    }
}

/** Botón de salida: la bandera verde de rally en una cápsula roja WRC de 56 dp; abre la cuenta atrás de la salida. */
@Composable
private fun BotonSalida(onSalida: () -> Unit) {
    val descripcion = stringResource(R.string.crono_salida_descripcion)
    Button(
        onClick = onSalida,
        shape = RoundedCornerShape(percent = 50),
        colors = ButtonDefaults.buttonColors(containerColor = RojoAcento, contentColor = Color.White),
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier =
            Modifier
                .heightIn(min = ALTO_BOTON_SALIDA)
                .widthIn(min = ALTO_BOTON_SALIDA)
                .testTag(ETIQUETA_CRONO_SALIDA)
                .semantics { contentDescription = descripcion },
    ) {
        Icon(
            imageVector = Iconos.BanderaSalida,
            contentDescription = null,
            modifier = Modifier.size(32.dp),
        )
    }
}
