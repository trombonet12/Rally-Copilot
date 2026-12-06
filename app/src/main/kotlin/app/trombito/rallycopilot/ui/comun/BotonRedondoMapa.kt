package app.trombito.rallycopilot.ui.comun

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Radios
import app.trombito.rallycopilot.ui.theme.SobreMapa

private const val OPACIDAD_DESHABILITADO = 0.38f

/**
 * Lado de los [BotonRedondoMapa] que no son principales: 48 dp por defecto; la columna de botones del mapa lo sube a
 * 56 dp (`Medidas.botonMapa`) para todos.
 */
val LocalLadoBotonMapa = staticCompositionLocalOf<Dp> { Medidas.zonaTactil }

/** Pinta [contenido] con los botones redondos de ese [lado]. */
@Composable
fun ConLadoBotonMapa(
    lado: Dp,
    contenido: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalLadoBotonMapa provides lado, content = contenido)
}

/**
 * Los botones redondos de esta zona van dentro de un panel (el desplegable del mapa): sin sombra, con un fondo propio
 * que se distingue del panel y la [etiqueta] como texto plano debajo, en lugar de flotando sobre el mapa.
 */
val LocalBotonEnPanel = staticCompositionLocalOf { false }

/** Pinta [contenido] con los botones redondos como botones de acción de un panel. */
@Composable
fun ConBotonesEnPanel(contenido: @Composable () -> Unit) {
    CompositionLocalProvider(LocalBotonEnPanel provides true, content = contenido)
}

private const val OPACIDAD_FONDO_EN_PANEL = 0.12f

/**
 * El cuerpo de un botón redondo: el círculo de [LocalLadoBotonMapa] con su fondo, el [colorBorde] si lo hay, los
 * [gestos] del círculo y, debajo, la [etiqueta]. Flotando sobre el mapa lleva sombra y la etiqueta en píldora; dentro
 * de un panel ([ConBotonesEnPanel]) el fondo se distingue del panel y la etiqueta es texto plano. [modifier] va en el
 * conjunto (semántica, etiqueta de prueba).
 */
@Composable
fun CuerpoBotonMapa(
    modifier: Modifier = Modifier,
    gestos: Modifier = Modifier,
    colorBorde: Color? = null,
    etiqueta: String? = null,
    contenido: @Composable () -> Unit,
) {
    val enPanel = LocalBotonEnPanel.current
    val borde =
        if (colorBorde != null) {
            Modifier.border(BorderStroke(Medidas.bordeActivo, colorBorde), Radios.formaCirculo)
        } else {
            Modifier
        }
    val sombra = if (enPanel) Modifier else Modifier.shadow(Medidas.sombraMapa, Radios.formaCirculo, clip = false)
    val fondo = if (enPanel) SobreMapa.texto.copy(alpha = OPACIDAD_FONDO_EN_PANEL) else SobreMapa.panel
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(LocalLadoBotonMapa.current)
                    .then(sombra)
                    .clip(Radios.formaCirculo)
                    .background(fondo)
                    .then(borde)
                    .then(gestos),
        ) {
            CompositionLocalProvider(LocalContentColor provides (colorBorde ?: SobreMapa.texto)) { contenido() }
        }
        if (etiqueta != null) EtiquetaDelBoton(etiqueta, enPanel)
    }
}

@Composable
private fun EtiquetaDelBoton(
    etiqueta: String,
    enPanel: Boolean,
) {
    val base = Modifier.padding(top = Espacio.xs)
    Text(
        text = etiqueta,
        style = EtiquetaIcono,
        color = SobreMapa.texto,
        textAlign = TextAlign.Center,
        maxLines = if (enPanel) 2 else 1,
        modifier =
            if (enPanel) {
                base.clearAndSetSemantics {}
            } else {
                base
                    .background(SobreMapa.panel, Radios.formaPildora)
                    .padding(horizontal = Espacio.s, vertical = Espacio.xs / 2)
                    .clearAndSetSemantics {}
            },
    )
}

/**
 * Botón redondo que flota sobre el mapa: carbón translúcido con sombra, 48 dp (56 dp si [principal] o dentro de
 * [ConLadoBotonMapa] con `Medidas.botonMapa`). [activo] lo
 * resalta en ámbar (borde de 1,5 dp e icono ámbar). [etiqueta] (12 sp) solo cuando el icono no es obvio. Aunque la
 * app esté en tema claro el botón es oscuro: el icono se pinta con la paleta del carbón. [descripcion] es lo que
 * lee TalkBack; el [contenido] pinta el icono (24 dp en listas, 28 dp en cabeceras: ver `Medidas`).
 */
@Suppress("LongParameterList") // API de componente: cada opción visual es un parámetro con valor por defecto
@Composable
fun BotonRedondoMapa(
    descripcion: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    principal: Boolean = false,
    activo: Boolean = false,
    habilitado: Boolean = true,
    etiqueta: String? = null,
    descripcionEstado: String? = null,
    contenido: @Composable () -> Unit,
) {
    val cuerpo: @Composable () -> Unit = {
        CuerpoBotonMapa(
            modifier =
                modifier
                    .alpha(if (habilitado) 1f else OPACIDAD_DESHABILITADO)
                    .semantics(mergeDescendants = true) {
                        contentDescription = descripcion
                        role = Role.Button
                        selected = activo
                        descripcionEstado?.let { stateDescription = it }
                        // La acción también en el nodo que se fusiona: TalkBack y las pruebas la encuentran aquí.
                        if (habilitado) {
                            onClick {
                                onClick()
                                true
                            }
                        } else {
                            disabled()
                        }
                    },
            gestos = Modifier.clickable(enabled = habilitado, role = Role.Button, onClick = onClick),
            colorBorde = if (activo) SobreMapa.acento else null,
            etiqueta = etiqueta,
            contenido = contenido,
        )
    }
    if (principal) ConLadoBotonMapa(Medidas.accionPrincipal, cuerpo) else cuerpo()
}
