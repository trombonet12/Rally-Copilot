package app.trombito.rallycopilot.ui.comun

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import app.trombito.rallycopilot.ui.theme.DarkColors
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.LocalColoresRally
import app.trombito.rallycopilot.ui.theme.LocalTemaOscuro
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Radios
import app.trombito.rallycopilot.ui.theme.RallyOscuro
import app.trombito.rallycopilot.ui.theme.RojoAcento
import app.trombito.rallycopilot.ui.theme.SobreMapa
import app.trombito.rallycopilot.ui.theme.TextoSobreCarbon

/**
 * Contenido sobre un panel del mapa: sigue el tema (claro u oscuro). Solo fija el color por defecto del contenido al
 * texto del panel. Lo usan [TarjetaWrc] (variante mapa), [BotonRedondoMapa] y [PildoraVelocidad].
 */
@Composable
internal fun TemaSobrePanel(contenido: @Composable () -> Unit) {
    CompositionLocalProvider(LocalContentColor provides SobreMapa.texto, content = contenido)
}

/**
 * Fuerza la paleta oscura (carbón, texto claro, ámbar) aunque la app esté en tema claro. Solo para lo que se queda
 * fijo por legibilidad: el banner de maniobra (sus iconos son ámbar sobre carbón) y las ilustraciones del tutorial.
 */
@Composable
internal fun TemaCarbonFijo(contenido: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalColoresRally provides RallyOscuro,
        LocalTemaOscuro provides true,
        LocalContentColor provides TextoSobreCarbon,
    ) {
        MaterialTheme(
            colorScheme = DarkColors,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes,
            content = contenido,
        )
    }
}

/**
 * Fondo de la tarjeta: el panel del tema (translúcido en el mapa, [panelOpaco] si [opaca]: el banner no deja ver el
 * mapa) o la [superficie] si no va sobre el mapa.
 */
internal fun fondoDeTarjeta(
    enMapa: Boolean,
    opaca: Boolean,
    superficie: Color,
    panel: Color,
    panelOpaco: Color,
): Color =
    when {
        enMapa && opaca -> panelOpaco
        enMapa -> panel
        else -> superficie
    }

/**
 * Tarjeta del sistema WRC: radio 12, interior 16. [VarianteTarjeta.MAPA] = panel del tema sobre el mapa (carbón
 * translúcido en oscuro, superficie clara en claro); [VarianteTarjeta.OPACA] = `surfaceContainerHigh`. [activa] añade
 * el borde ámbar de 1,5 dp (solo para lo activo);
 * [acentoRojo] pinta una barra roja de 4 dp a la izquierda (acento, nunca relleno); [biselada] corta una esquina en
 * diagonal. [forma] sustituye la forma (p. ej. radio 16 del banner de maniobra) y [relleno] el interior de 16 dp
 * (las tarjetas bajas del carrete de notas). [opaca] pone el panel sin transparencia en la variante mapa. Con
 * [onClick] es pulsable (rol botón).
 */
@Suppress("LongParameterList") // API de componente: cada opción visual es un parámetro con valor por defecto
@Composable
fun TarjetaWrc(
    modifier: Modifier = Modifier,
    variante: VarianteTarjeta = VarianteTarjeta.OPACA,
    activa: Boolean = false,
    acentoRojo: Boolean = false,
    biselada: Boolean = false,
    forma: Shape? = null,
    relleno: Dp = Espacio.l,
    opaca: Boolean = false,
    onClick: (() -> Unit)? = null,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    val formaTarjeta: Shape = forma ?: if (biselada) FormaBiselada() else Radios.formaTarjeta
    val enMapa = variante == VarianteTarjeta.MAPA
    val fondo =
        fondoDeTarjeta(
            enMapa = enMapa,
            opaca = opaca,
            superficie = MaterialTheme.colorScheme.surfaceContainerHigh,
            panel = SobreMapa.panel,
            panelOpaco = SobreMapa.panelOpaco,
        )
    val colorBorde = MaterialTheme.colorScheme.primary
    val borde = if (activa) BorderStroke(Medidas.bordeActivo, colorBorde) else null
    val interior: @Composable () -> Unit = {
        val dibujoBarra =
            if (acentoRojo) {
                Modifier.drawBehind {
                    drawRect(RojoAcento, Offset.Zero, Size(Medidas.barraAcento.toPx(), size.height))
                }
            } else {
                Modifier
            }
        val margenIzquierdo = if (acentoRojo) relleno + Medidas.barraAcento else relleno
        Box(Modifier.fillMaxWidth().then(dibujoBarra)) {
            Column(
                Modifier.fillMaxWidth().padding(
                    start = margenIzquierdo,
                    top = relleno,
                    end = relleno,
                    bottom = relleno,
                ),
                content = contenido,
            )
        }
    }
    val envuelto: @Composable () -> Unit = {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) { interior() }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = formaTarjeta,
            color = fondo,
            border = borde,
        ) { envuelto() }
    } else {
        Surface(modifier = modifier, shape = formaTarjeta, color = fondo, border = borde) { envuelto() }
    }
}
