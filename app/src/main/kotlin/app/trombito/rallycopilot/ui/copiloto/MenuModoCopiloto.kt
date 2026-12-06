package app.trombito.rallycopilot.ui.copiloto

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.voz.ModoCopiloto
import app.trombito.rallycopilot.ui.comun.BotonRedondoMapa
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TemaSobrePanel
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Radios
import app.trombito.rallycopilot.ui.theme.SobreMapa

const val ETIQUETA_MODO_BOTON = "copiloto-modo-boton"
const val ETIQUETA_MODO_PREFIJO = "copiloto-modo-opcion-"
const val ETIQUETA_MODO_MENU = "copiloto-modo-menu"

/** El icono del botón del casco: le sigue el nombre del modo que muestra (también en silencio). */
const val ETIQUETA_MODO_ICONO_PREFIJO = "copiloto-modo-icono-"

/** Cómo se dibuja el menú: por defecto en una ventana aparte (un [Popup]); las pruebas lo dibujan en línea. */
internal val LocalMenuModoEnLinea = staticCompositionLocalOf { false }

private val LADO_ICONO = 28.dp
private val LADO_MARCA = 20.dp

/**
 * El botón del casco en la columna del mapa: muestra siempre el icono del modo actual (también en silencio, sin texto)
 * y solo sirve para cambiar de modo: al tocarlo se abre [MenuModoCopiloto] anclado a su izquierda. [onAbrir] abre
 * (true) o cierra (false) el menú; elegir un modo lo aplica con [onModo] y lo cierra, y tocar fuera o el atrás de
 * Android también lo cierra. TalkBack lee el nombre del modo y que al pulsarlo se cambia.
 */
@Composable
fun BotonModoCopiloto(
    modo: ModoCopiloto,
    abierto: Boolean,
    onAbrir: (Boolean) -> Unit,
    onModo: (ModoCopiloto) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        BotonRedondoMapa(
            descripcion = stringResource(R.string.copiloto_modo_boton, stringResource(modo.nombre())),
            onClick = { onAbrir(!abierto) },
            modifier = Modifier.testTag(ETIQUETA_MODO_BOTON),
            activo = abierto,
        ) { IconoModo(modo, Modifier.testTag(ETIQUETA_MODO_ICONO_PREFIJO + modo.name.lowercase())) }
        if (abierto) {
            PresentadorMenuModo(onCerrar = { onAbrir(false) }) {
                MenuModoCopiloto(modo) {
                    onModo(it)
                    onAbrir(false)
                }
            }
        }
    }
}

/**
 * Los cuatro modos del copiloto en un menú pequeño: icono y nombre de cada uno, con el actual marcado (color de
 * acento, una marca y «Seleccionado» para TalkBack). Fondo y textos del panel del mapa, que siguen el tema claro u
 * oscuro; cada opción mide 48 dp o más de alto. [onModo] recibe el modo elegido.
 */
@Composable
internal fun MenuModoCopiloto(
    modo: ModoCopiloto,
    modifier: Modifier = Modifier,
    onModo: (ModoCopiloto) -> Unit,
) {
    val descripcion = stringResource(R.string.copiloto_modo_titulo)
    TemaSobrePanel {
        Surface(
            shape = Radios.formaPanel,
            color = SobreMapa.panel,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = modifier.testTag(ETIQUETA_MODO_MENU).semantics { contentDescription = descripcion },
        ) {
            Column(Modifier.padding(Espacio.xs).width(IntrinsicSize.Max).selectableGroup()) {
                ModoCopiloto.entries.forEach { opcion -> OpcionDelMenu(opcion, opcion == modo, onModo) }
            }
        }
    }
}

@Composable
private fun OpcionDelMenu(
    modo: ModoCopiloto,
    elegido: Boolean,
    onModo: (ModoCopiloto) -> Unit,
) {
    val nombre = stringResource(modo.nombre())
    val textoEstado = stringResource(R.string.ajustes_seleccionado)
    val color = if (elegido) SobreMapa.acento else SobreMapa.texto
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Medidas.zonaTactil)
                .clip(Radios.formaPildora)
                .selectable(selected = elegido, role = Role.RadioButton, onClick = { onModo(modo) })
                .padding(horizontal = Espacio.m)
                .testTag(ETIQUETA_MODO_PREFIJO + modo.name.lowercase())
                .semantics {
                    contentDescription = nombre
                    if (elegido) stateDescription = textoEstado
                },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.m),
    ) {
        Icon(
            painter = painterResource(modo.icono()),
            contentDescription = null,
            modifier = Modifier.size(LADO_ICONO),
            tint = color,
        )
        Text(
            text = nombre,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (elegido) FontWeight.Bold else null,
            color = color,
            modifier = Modifier.weight(1f),
        )
        // La marca del elegido: el color solo no basta para quien no distingue el ámbar del blanco.
        if (elegido) {
            Icon(Iconos.Hecho, contentDescription = null, modifier = Modifier.size(LADO_MARCA), tint = color)
        }
    }
}

/**
 * Pinta [contenido] en una ventana aparte anclada a la izquierda del botón (centrado en vertical y sin salirse de la
 * pantalla), enfocable: tocar fuera o el atrás de Android llama a [onCerrar]. Con [LocalMenuModoEnLinea] lo dibuja
 * en el sitio (las pruebas no leen las ventanas de los popups).
 */
@Composable
private fun PresentadorMenuModo(
    onCerrar: () -> Unit,
    contenido: @Composable () -> Unit,
) {
    if (LocalMenuModoEnLinea.current) {
        contenido()
        return
    }
    val separacion = with(LocalDensity.current) { Espacio.s.roundToPx() }
    val posicion = remember(separacion) { PosicionALaIzquierda(separacion) }
    Popup(
        popupPositionProvider = posicion,
        onDismissRequest = onCerrar,
        properties = PopupProperties(focusable = true),
        content = contenido,
    )
}

/** A la izquierda del ancla, a [separacion] píxeles, centrado en vertical con ella y dentro de la ventana. */
internal class PosicionALaIzquierda(
    private val separacion: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = (anchorBounds.left - separacion - popupContentSize.width).coerceAtLeast(separacion)
        val abajoMax = (windowSize.height - popupContentSize.height - separacion).coerceAtLeast(separacion)
        val y = (anchorBounds.center.y - popupContentSize.height / 2).coerceIn(separacion, abajoMax)
        return IntOffset(x, y)
    }
}

@Composable
internal fun IconoModo(
    modo: ModoCopiloto,
    modifier: Modifier = Modifier,
) {
    Icon(painterResource(modo.icono()), contentDescription = null, modifier = modifier.size(LADO_ICONO))
}
