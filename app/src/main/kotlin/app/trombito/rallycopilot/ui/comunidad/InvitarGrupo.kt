package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Espacio
import com.google.zxing.WriterException

const val ETIQUETA_INVITAR_DIALOGO = "comunidad-invitar-dialogo"
const val ETIQUETA_INVITAR_QR = "comunidad-invitar-qr"
const val ETIQUETA_INVITAR_COMPARTIR = "comunidad-invitar-compartir"
const val ETIQUETA_INVITAR_CERRAR = "comunidad-invitar-cerrar"

private val LADO_QR = 240.dp
private val RELLENO_QR = 12.dp
private val RADIO_QR = 12.dp

/** El QR de [texto], o null si no cupiera en un código (no pasa con una invitación, que mide unos 300 caracteres). */
internal fun matrizQrONula(texto: String): MatrizQr? =
    try {
        GeneradorQr.matriz(texto)
    } catch (_: WriterException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

/**
 * Invitar a un grupo: el QR grande del [enlace] (siempre negro sobre blanco, también en tema oscuro, para que la cámara
 * del otro móvil lo lea) y el botón de compartir el enlace por el menú de Android. El enlace lleva la clave del grupo:
 * se avisa de que solo hay que darlo a la gente del grupo, y no se escribe en ningún registro.
 */
@Composable
@Suppress("LongParameterList") // el grupo, el enlace, las dos acciones y los dos textos opcionales
fun DialogoInvitar(
    nombre: String,
    enlace: String,
    onCompartir: () -> Unit,
    onCerrar: () -> Unit,
    modifier: Modifier = Modifier,
    /** Una línea de más bajo el texto (p. ej. a quién darle la invitación nueva). */
    nota: String? = null,
    /** Rótulo del botón de cerrar si no es «Cerrar». */
    textoCerrar: String? = null,
) {
    val qr = remember(enlace) { matrizQrONula(enlace)?.comoBitmap()?.asImageBitmap() }
    val descripcionQr = stringResource(R.string.comunidad_invitar_qr, nombre)
    AlertDialog(
        onDismissRequest = onCerrar,
        modifier = modifier.testTag(ETIQUETA_INVITAR_DIALOGO),
        title = { Text(stringResource(R.string.comunidad_invitar_titulo, nombre)) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Espacio.m),
            ) {
                Text(
                    text = stringResource(R.string.comunidad_invitar_texto),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (nota != null) {
                    Text(
                        text = nota,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                }
                CodigoQr(qr, descripcionQr)
                Text(
                    text = stringResource(R.string.comunidad_invitar_aviso),
                    style = Ayuda,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onCompartir, modifier = Modifier.testTag(ETIQUETA_INVITAR_COMPARTIR)) {
                Icon(Iconos.Compartir, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(
                    text = stringResource(R.string.comunidad_invitar_compartir),
                    modifier = Modifier.padding(start = Espacio.s),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onCerrar, modifier = Modifier.testTag(ETIQUETA_INVITAR_CERRAR)) {
                Text(textoCerrar ?: stringResource(R.string.comunidad_cerrar))
            }
        },
    )
}

/** El QR (negro sobre blanco) o, si no se pudo generar, un icono con la misma descripción. */
@Composable
private fun CodigoQr(
    qr: ImageBitmap?,
    descripcion: String,
) {
    Box(
        modifier =
            Modifier
                .background(Color.White, RoundedCornerShape(RADIO_QR))
                .padding(RELLENO_QR)
                .testTag(ETIQUETA_INVITAR_QR),
    ) {
        if (qr != null) {
            Image(
                bitmap = qr,
                contentDescription = descripcion,
                filterQuality = FilterQuality.None,
                modifier = Modifier.size(LADO_QR),
            )
        } else {
            Icon(
                imageVector = Iconos.Qr,
                contentDescription = descripcion,
                tint = Color.Black,
                modifier = Modifier.size(LADO_QR).semantics { contentDescription = descripcion },
            )
        }
    }
}
