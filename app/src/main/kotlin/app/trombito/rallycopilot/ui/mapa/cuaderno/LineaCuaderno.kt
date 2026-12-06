package app.trombito.rallycopilot.ui.mapa.cuaderno

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.maniobras.IconoManiobra
import app.trombito.rallycopilot.ui.maniobras.VarianteManiobra
import app.trombito.rallycopilot.ui.maniobras.formatearDistanciaManiobra
import app.trombito.rallycopilot.ui.navegacion.guiado.datosBanner
import app.trombito.rallycopilot.ui.theme.CifraPequena
import app.trombito.rallycopilot.ui.theme.LimitarEscalaHud
import app.trombito.rallycopilot.ui.theme.Radios
import app.trombito.rallycopilot.ui.theme.SobreMapa
import app.trombito.rallycopilot.ui.tramos.DeltasCrono
import app.trombito.rallycopilot.ui.tramos.PERIODO_HUD_MS
import app.trombito.rallycopilot.ui.tramos.colorDeltaTema
import app.trombito.rallycopilot.ui.tramos.descripcionCronometro
import app.trombito.rallycopilot.ui.tramos.formatearDelta
import app.trombito.rallycopilot.ui.tramos.formatearTiempo
import app.trombito.rallycopilot.ui.tramos.rememberBaseDelSegmento
import app.trombito.rallycopilot.ui.tramos.rememberTranscurridoMs

const val ETIQUETA_ROADBOOK_MANIOBRA = "roadbook-maniobra"
const val ETIQUETA_ROADBOOK_CRONO = "roadbook-crono"
const val ETIQUETA_ROADBOOK_CRONO_TIEMPO = "roadbook-crono-tiempo"
const val ETIQUETA_ROADBOOK_CRONO_DELTA = "roadbook-crono-delta"
const val ETIQUETA_ROADBOOK_SALIR = "roadbook-salir"

private val ALTO_FICHA = 48.dp
private val ICONO_MANIOBRA = 36.dp
private val LADO_SALIR = 40.dp
private val OBJETIVO_TACTIL = 48.dp
private val RELLENO_FICHA = 10.dp

/**
 * Velocidad y límite que el modo de solo notas deja siempre a la vista. [velocidadKmh] nulo = sin dato;
 * [limiteDesconocido] es una vía sin límite en los datos; [sinSenal] es sin fijación de GPS.
 */
class ConduccionRoadbook(
    val velocidadKmh: Int? = null,
    val limiteKmh: Int? = null,
    val limiteDesconocido: Boolean = false,
    val sinSenal: Boolean = false,
)

/**
 * La próxima maniobra de la ruta guiada, en una ficha fina: su icono y lo que falta. Con el mismo texto que lee
 * TalkBack en el banner del mapa. No pinta nada si no hay maniobra.
 */
@Composable
internal fun ManiobraRoadbook(
    estado: EstadoNavegacion.Guiando,
    modifier: Modifier = Modifier,
) {
    val datos = datosBanner(estado) ?: return
    val frase = datos.frase ?: stringResource(R.string.guiado_destino)
    val distancia = formatearDistanciaManiobra(datos.distanciaM)
    val hablada = datos.via?.let { "$frase, $it" } ?: frase
    val descripcion = stringResource(R.string.guiado_banner_descripcion, hablada, distancia)
    Row(
        modifier
            .testTag(ETIQUETA_ROADBOOK_MANIOBRA)
            .heightIn(min = ALTO_FICHA)
            .background(SobreMapa.panelOpaco, Radios.formaPildora)
            .padding(horizontal = RELLENO_FICHA, vertical = 4.dp)
            .clearAndSetSemantics { contentDescription = descripcion },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconoManiobra(
            tipo = datos.tipo,
            variante = VarianteManiobra.CHEVRON_HUD,
            tamano = ICONO_MANIOBRA,
            salidaRotonda = datos.salidaRotonda,
            decorativo = true,
            mostrarNumero = false,
        )
        Text(
            text = distancia,
            color = SobreMapa.texto,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp, fontWeight = FontWeight.Black),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * El tiempo del tramo y, debajo, el delta contra la mejor pasada (verde si va más rápido, rojo si más lento), en una
 * ficha pequeña. Sin cronómetro en marcha (o con la meta ya cruzada) no pinta nada.
 */
@Composable
internal fun CronoRoadbook(
    crono: CronoEnCurso?,
    modifier: Modifier = Modifier,
    reloj: () -> Long = System::currentTimeMillis,
) {
    if (crono == null || crono.resultado != null || !crono.enMarcha) return
    val segmento = crono.segmento
    val base = if (segmento != null) rememberBaseDelSegmento(crono, segmento) else crono
    val transcurrido = rememberTranscurridoMs(base, reloj, PERIODO_HUD_MS)
    val recursos = LocalContext.current.resources
    val delta = segmento?.deltaMs
    val deltas = DeltasCrono(delta, segmento?.deltaMediaMs)
    LimitarEscalaHud {
        Column(
            modifier
                .testTag(ETIQUETA_ROADBOOK_CRONO)
                .heightIn(min = ALTO_FICHA)
                .background(SobreMapa.panelOpaco, Radios.formaPildora)
                .padding(horizontal = RELLENO_FICHA, vertical = 4.dp)
                .clearAndSetSemantics {
                    contentDescription = descripcionCronometro(recursos, transcurrido(), deltas, false, null)
                },
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.Center,
        ) {
            TiempoRoadbook(transcurrido)
            if (delta != null) {
                Text(
                    text = formatearDelta(delta),
                    color = colorDeltaTema(delta),
                    style = CifraPequena.copy(fontSize = 18.sp, lineHeight = 20.sp),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.testTag(ETIQUETA_ROADBOOK_CRONO_DELTA),
                )
            }
        }
    }
}

/** La cifra del tiempo: lee el reloj aquí, para que solo ella se recomponga con cada décima. */
@Composable
private fun TiempoRoadbook(transcurrido: () -> Long) {
    Text(
        text = formatearTiempo(transcurrido()),
        color = SobreMapa.texto,
        style = CifraPequena,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.testTag(ETIQUETA_ROADBOOK_CRONO_TIEMPO),
    )
}

/** El botón discreto que vuelve al mapa: un icono de 40 dp en un objetivo táctil de 48 dp. */
@Composable
internal fun BotonVolverAlMapa(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val descripcion = stringResource(R.string.cuaderno_volver_al_mapa)
    Box(
        modifier
            .size(OBJETIVO_TACTIL)
            .testTag(ETIQUETA_ROADBOOK_SALIR)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = descripcion },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(LADO_SALIR).background(SobreMapa.panelOpaco, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Iconos.Mapa, contentDescription = null, tint = SobreMapa.textoSecundario)
        }
    }
}
