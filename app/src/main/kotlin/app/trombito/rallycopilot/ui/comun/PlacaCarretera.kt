package app.trombito.rallycopilot.ui.comun

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.carreteras.TipoPlaca
import app.trombito.rallycopilot.domain.carreteras.tipoPlaca

/** Etiqueta de prueba de cada placa. */
const val ETIQUETA_PLACA = "placa-carretera"

// Colores de la señal real, no del tema (la clase y los ARGB viven en `domain/carreteras/TipoPlaca.kt`, que también
// usan los rótulos del vídeo de la repetición).
internal val NaranjaPlaca = Color(TipoPlaca.NARANJA.fondoArgb)
internal val AmarilloPlaca = Color(TipoPlaca.AMARILLA.fondoArgb)
internal val AzulPlaca = Color(TipoPlaca.AZUL.fondoArgb)
internal val RojoPlaca = Color(TipoPlaca.ROJA.fondoArgb)
internal val GrisPlaca = Color(TipoPlaca.NEUTRA.fondoArgb)

/** Colores de una placa: relleno, borde y texto. */
internal data class ColoresPlaca(
    val fondo: Color,
    val borde: Color,
    val texto: Color,
)

internal fun TipoPlaca.colores(): ColoresPlaca = ColoresPlaca(Color(fondoArgb), Color(bordeArgb), Color(textoArgb))

/** Tamaños de la placa: [PEQUENA] para el banner de maniobras, [NORMAL] para el panel de velocidad. */
enum class TamanoPlaca(
    val fuente: TextUnit,
    val relleno: Dp,
    val borde: Dp,
    val minimo: Dp,
) {
    PEQUENA(16.sp, 6.dp, 2.dp, 32.dp),
    NORMAL(24.sp, 10.dp, 3.dp, 48.dp),
    GRANDE(32.sp, 14.dp, 4.dp, 64.dp),
}

/** Placa de carretera con el color de su tipo, esquinas pequeñas y texto en negrita. */
@Composable
fun PlacaCarretera(
    ref: String,
    modifier: Modifier = Modifier,
    tamano: TamanoPlaca = TamanoPlaca.NORMAL,
) {
    val texto = ref.trim()
    val colores = tipoPlaca(texto).colores()
    val forma = RoundedCornerShape(6.dp)
    val descripcion = stringResource(R.string.placa_carretera_descripcion, texto)
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .testTag(ETIQUETA_PLACA)
                .clearAndSetSemantics { contentDescription = descripcion }
                .defaultMinSize(minWidth = tamano.minimo, minHeight = tamano.minimo * 0.7f)
                .background(colores.fondo, forma)
                .border(tamano.borde, colores.borde, forma)
                .padding(horizontal = tamano.relleno, vertical = tamano.relleno / 3),
    ) {
        Text(
            text = texto,
            color = colores.texto,
            fontSize = tamano.fuente,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            softWrap = false,
        )
    }
}
