package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.ui.comun.BotonRedondoMapa
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.VarianteTarjeta
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.TextoSobreCarbon

const val ETIQUETA_AVISO_REGION = "mapa-aviso-region"
const val ETIQUETA_AVISO_REGION_DESCARGAR = "mapa-aviso-region-descargar"
const val ETIQUETA_AVISO_REGION_CERRAR = "mapa-aviso-region-cerrar"

private val ANCHO_MAXIMO_AVISO = 340.dp

/**
 * Banner discreto de que la ruta del mapa pasa por comunidades sin mapas descargados: lo conecta con su ViewModel
 * ([AvisoRegionesViewModel]) y lo oculta [visible] false (en marcha no se enseña). La ruta es la de la vista previa o
 * la del guiado; null o vacía no pinta nada.
 */
@Composable
internal fun AvisoRegionRuta(
    ruta: List<PuntoGeo>?,
    visible: Boolean,
    modifier: Modifier = Modifier,
    viewModel: AvisoRegionesViewModel = hiltViewModel(),
) {
    LaunchedEffect(viewModel, ruta) { viewModel.onRuta(ruta.orEmpty()) }
    val aviso by viewModel.aviso.collectAsStateWithLifecycle()
    if (!visible) return
    aviso?.let { AvisoRegion(it, viewModel::onDescargar, modifier) }
}

/**
 * La tarjeta del aviso: «La ruta pasa por X, sin mapas descargados» con «Descargar» y una ✕ para cerrarla (vuelve a
 * salir si la ruta pasa a otras comunidades). Con todas en descarga, el progreso medio en lugar del botón.
 */
@Composable
internal fun AvisoRegion(
    aviso: AvisoRegiones,
    onDescargar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var cerrada by rememberSaveable(aviso.clave) { mutableStateOf(false) }
    if (cerrada) return
    TarjetaWrc(
        modifier = modifier.widthIn(max = ANCHO_MAXIMO_AVISO).testTag(ETIQUETA_AVISO_REGION),
        variante = VarianteTarjeta.MAPA,
        relleno = Espacio.s,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Espacio.xs)) {
                if (aviso.descargando) {
                    val progreso = stringResource(R.string.aviso_region_descargando, aviso.nombres, aviso.porcentaje)
                    Text(
                        text = progreso,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextoSobreCarbon,
                        modifier = Modifier.padding(horizontal = Espacio.s),
                    )
                    LinearProgressIndicator(
                        progress = { aviso.porcentaje / PORCIENTO },
                        modifier =
                            Modifier
                                .padding(horizontal = Espacio.s, vertical = Espacio.xs)
                                .semantics { stateDescription = progreso },
                    )
                } else {
                    Text(
                        text = stringResource(R.string.aviso_region_texto, aviso.nombres),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextoSobreCarbon,
                        modifier = Modifier.padding(horizontal = Espacio.s),
                    )
                    TextButton(
                        onClick = onDescargar,
                        modifier = Modifier.heightIn(min = Medidas.zonaTactil).testTag(ETIQUETA_AVISO_REGION_DESCARGAR),
                    ) {
                        Icon(Iconos.Descarga, contentDescription = null)
                        Text(
                            text = stringResource(R.string.aviso_region_descargar),
                            modifier = Modifier.padding(start = Espacio.s),
                        )
                    }
                }
            }
            BotonRedondoMapa(
                descripcion = stringResource(R.string.aviso_region_cerrar),
                onClick = { cerrada = true },
                modifier = Modifier.testTag(ETIQUETA_AVISO_REGION_CERRAR),
            ) { Icon(Iconos.Cerrar, contentDescription = null) }
        }
    }
}

private const val PORCIENTO = 100f
