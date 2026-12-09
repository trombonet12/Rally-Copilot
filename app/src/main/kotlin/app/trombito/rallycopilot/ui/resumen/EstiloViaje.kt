package app.trombito.rallycopilot.ui.resumen

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.fuerzas.EstiloConduccion
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TarjetaDatoFrase

const val ETIQUETA_RESUMEN_ESTILO = "resumen-estilo"

/** Una línea con la suavidad del viaje y sus maniobras bruscas (frenadas, aceleraciones y curvas). */
@Composable
internal fun TarjetaEstiloViaje(estilo: EstiloConduccion) {
    TarjetaDatoFrase(
        frase =
            stringResource(
                R.string.estilo_resumen_linea,
                estilo.suavidad,
                estilo.frenadasBruscas,
                estilo.aceleracionesBruscas,
                estilo.curvasBruscas,
            ),
        etiqueta = stringResource(R.string.estilo_titulo),
        icono = Iconos.Velocimetro,
        modifier = Modifier.fillMaxWidth().testTag(ETIQUETA_RESUMEN_ESTILO),
    )
}
