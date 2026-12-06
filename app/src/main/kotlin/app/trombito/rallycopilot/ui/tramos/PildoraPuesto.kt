package app.trombito.rallycopilot.ui.tramos

import android.content.res.Resources
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.comunidad.PuestoProvisional
import app.trombito.rallycopilot.ui.maniobras.ParalelogramoShape

/** Píldora del puesto provisional del grupo junto a los deltas del HUD: «P2 · +1,4». */
const val ETIQUETA_CRONO_PUESTO = "crono-puesto"

/**
 * Puesto provisional del grupo en la celda en curso; null donde no se da o sin datos (la píldora no aparece). Es el
 * estado, no el valor: lo lee solo el HUD y la raíz de la pantalla no se recompone con él.
 */
val LocalPuestoProvisional = staticCompositionLocalOf<State<PuestoProvisional?>?> { null }

/**
 * El puesto provisional como píldora pequeña con el estilo de los deltas: el borde y «P2» llevan el color del líder
 * del grupo en este punto y la diferencia con él va en verde (voy delante) o rojo (voy detrás). Su descripción para
 * TalkBack la añade el HUD a la del cronómetro ([descripcionPuesto]).
 */
@Composable
internal fun PildoraPuesto(
    puesto: PuestoProvisional,
    tamano: TextUnit,
    sesgo: Dp,
) {
    val colorLider = Color(puesto.lider.color)
    val forma = ParalelogramoShape(sesgo)
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .border(1.dp, colorLider.copy(OPACIDAD_BORDE), forma)
                .padding(horizontal = 8.dp, vertical = 1.dp)
                .testTag(ETIQUETA_CRONO_PUESTO),
    ) {
        Text(
            text = stringResource(R.string.puesto_hud_puesto, puesto.puesto),
            style = estiloCifras(tamano),
            color = colorLider,
            maxLines = 1,
            softWrap = false,
        )
        Text(
            text = formatearDelta(puesto.diferenciaLiderMs),
            style = estiloCifras(tamano),
            color = colorDeltaTema(puesto.diferenciaLiderMs),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Lo que TalkBack lee de la píldora: «Puesto provisional 2 de 3 en Amigos, más 1,4 segundos respecto al líder Ana». */
internal fun descripcionPuesto(
    recursos: Resources,
    puesto: PuestoProvisional,
): String =
    if (signoDelta(puesto.diferenciaLiderMs) == SignoDelta.IGUAL) {
        recursos.getString(
            R.string.puesto_hud_descripcion_igual,
            puesto.puesto,
            puesto.participantes,
            puesto.grupo,
            puesto.lider.seudonimo,
        )
    } else {
        recursos.getString(
            R.string.puesto_hud_descripcion,
            puesto.puesto,
            puesto.participantes,
            puesto.grupo,
            descripcionDelta(recursos, puesto.diferenciaLiderMs),
            puesto.lider.seudonimo,
        )
    }
