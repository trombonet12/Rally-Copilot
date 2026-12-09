package app.trombito.rallycopilot.ui.copiloto

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.graphics.Color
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
import app.trombito.rallycopilot.motor.voz.CanalVoz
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
 * El botón del casco en la columna del mapa: muestra siempre el icono del estado actual (también en silencio, sin
 * texto: el altavoz tachado en silencio, el casco con los tres canales y el del canal si solo hay uno o dos) y solo
 * sirve para elegir qué dice el copiloto: al tocarlo se abre [MenuModoCopiloto] anclado a su izquierda. [onAbrir]
 * abre (true) o cierra (false) el menú. Alertas, Notas y Ruta son interruptores y no lo cierran; Silencio y Completo
 * aplican su atajo y lo cierran. Tocar fuera o el atrás de Android también lo cierra. TalkBack lee qué canales hay
 * activos y que al pulsarlo se elige qué dice el copiloto.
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
            descripcion = stringResource(R.string.copiloto_modo_boton, modo.etiqueta()),
            onClick = { onAbrir(!abierto) },
            modifier = Modifier.testTag(ETIQUETA_MODO_BOTON),
            activo = abierto,
        ) { IconoModo(modo, Modifier.testTag(ETIQUETA_MODO_ICONO_PREFIJO + modo.clave())) }
        if (abierto) {
            PresentadorMenuModo(onCerrar = { onAbrir(false) }) {
                MenuModoCopiloto(modo, onCerrar = { onAbrir(false) }, onModo = onModo)
            }
        }
    }
}

/** Las cinco filas del menú, en orden: dos atajos (Silencio, Completo) y tres interruptores de canal. */
private enum class OpcionMenu(
    val clave: String,
    @StringRes val nombre: Int,
    @DrawableRes val icono: Int,
    val canal: CanalVoz?,
) {
    SILENCIO("silencio", R.string.copiloto_modo_silencio, R.drawable.ic_modo_silencio, null),
    ALERTAS("alertas", R.string.copiloto_modo_alertas, R.drawable.ic_modo_alertas, CanalVoz.ALERTAS),
    NOTAS("notas", R.string.copiloto_modo_notas, R.drawable.ic_modo_notas, CanalVoz.NOTAS),
    RUTA("ruta", R.string.copiloto_modo_ruta, R.drawable.ic_modo_ruta, CanalVoz.RUTA),
    COMPLETO("completo", R.string.copiloto_modo_completo, R.drawable.ic_modo_completo, null),
    ;

    /** `true` si la fila está «puesta»: el canal activo o el atajo que coincide con el modo. */
    fun puesta(modo: ModoCopiloto): Boolean =
        when {
            canal != null -> modo.activo(canal)
            this == SILENCIO -> modo.silencio
            else -> modo.completo
        }
}

/**
 * El menú de qué dice el copiloto: Silencio, Alertas, Notas, Ruta y Completo, con icono y nombre. Alertas, Notas y
 * Ruta son interruptores (una marca los enseña activos y TalkBack lee «Activado» o «Desactivado»): [onModo] recibe el
 * modo con ese canal alternado y no se cierra. Silencio y Completo son atajos: [onModo] recibe el modo y se llama a
 * [onCerrar]. Fondo y textos del panel del mapa, que siguen el tema claro u oscuro; cada fila mide 48 dp o más.
 */
@Composable
internal fun MenuModoCopiloto(
    modo: ModoCopiloto,
    modifier: Modifier = Modifier,
    onCerrar: () -> Unit = {},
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
            Column(Modifier.padding(Espacio.xs).width(IntrinsicSize.Max)) {
                OpcionMenu.entries.forEach { opcion -> OpcionDelMenu(opcion, modo, onModo, onCerrar) }
            }
        }
    }
}

@Composable
private fun OpcionDelMenu(
    opcion: OpcionMenu,
    modo: ModoCopiloto,
    onModo: (ModoCopiloto) -> Unit,
    onCerrar: () -> Unit,
) {
    val nombre = stringResource(opcion.nombre)
    val puesta = opcion.puesta(modo)
    val canal = opcion.canal
    val textoEstado =
        stringResource(
            when {
                canal == null -> R.string.ajustes_seleccionado
                puesta -> R.string.mapa_estado_activado
                else -> R.string.mapa_estado_desactivado
            },
        )
    val color = if (puesta) SobreMapa.acento else SobreMapa.texto
    val alTocar: () -> Unit = {
        if (canal != null) {
            onModo(modo.alternar(canal))
        } else {
            onModo(if (opcion == OpcionMenu.SILENCIO) ModoCopiloto.SILENCIO else ModoCopiloto.COMPLETO)
            onCerrar()
        }
    }
    val tocable =
        if (canal != null) {
            Modifier.toggleable(value = puesta, role = Role.Switch, onValueChange = { alTocar() })
        } else {
            Modifier.clickable(role = Role.Button, onClick = alTocar)
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Medidas.zonaTactil)
                .clip(Radios.formaPildora)
                .then(tocable)
                .padding(horizontal = Espacio.m)
                .testTag(ETIQUETA_MODO_PREFIJO + opcion.clave)
                .semantics {
                    contentDescription = nombre
                    if (canal != null || puesta) stateDescription = textoEstado
                },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.m),
    ) {
        ContenidoOpcion(opcion, nombre, puesta, color)
    }
}

@Composable
private fun RowScope.ContenidoOpcion(
    opcion: OpcionMenu,
    nombre: String,
    puesta: Boolean,
    color: Color,
) {
    Icon(
        painter = painterResource(opcion.icono),
        contentDescription = null,
        modifier = Modifier.size(LADO_ICONO),
        tint = color,
    )
    Text(
        text = nombre,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = if (puesta) FontWeight.Bold else null,
        color = color,
        modifier = Modifier.weight(1f),
    )
    // La marca de lo puesto: el color solo no basta para quien no distingue el ámbar del blanco. El hueco se
    // reserva siempre para que el menú no cambie de ancho al tocar un interruptor.
    if (puesta) {
        Icon(Iconos.Hecho, contentDescription = null, modifier = Modifier.size(LADO_MARCA), tint = color)
    } else {
        Spacer(Modifier.size(LADO_MARCA))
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
