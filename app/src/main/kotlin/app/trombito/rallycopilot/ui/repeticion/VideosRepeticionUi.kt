package app.trombito.rallycopilot.ui.repeticion

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.repeticion.VideoRepeticion
import app.trombito.rallycopilot.motor.repeticion.FormatoRender
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.mistramos.formatearFechaHora
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas

const val ETIQUETA_REPETICION_VIDEOS = "repeticion-videos"
const val ETIQUETA_REPETICION_VIDEOS_VACIO = "repeticion-videos-vacio"
const val ETIQUETA_REPETICION_VIDEO_PREFIJO = "repeticion-video-"
const val ETIQUETA_REPETICION_REPRODUCIR_PREFIJO = "repeticion-reproducir-"
const val ETIQUETA_REPETICION_GALERIA_PREFIJO = "repeticion-galeria-"
const val ETIQUETA_REPETICION_COMPARTIR_PREFIJO = "repeticion-compartir-"
const val ETIQUETA_REPETICION_BORRAR_PREFIJO = "repeticion-borrar-"

internal fun FormatoRender.textoId(): Int =
    if (this == FormatoRender.VERTICAL_9_16) {
        R.string.repeticion_formato_vertical
    } else {
        R.string.repeticion_formato_horizontal
    }

/** Título de la lista y, debajo, una tarjeta por vídeo con sus acciones (la galería solo si el Android la permite); sin
 * vídeos, una línea. */
@Composable
internal fun ListaVideos(
    videos: List<VideoRepeticion>,
    acciones: AccionesRepeticion,
    modifier: Modifier = Modifier,
    galeriaDisponible: Boolean = true,
) {
    Column(
        modifier = modifier.fillMaxWidth().testTag(ETIQUETA_REPETICION_VIDEOS),
        verticalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        Text(
            text = stringResource(R.string.repeticion_videos_titulo),
            style = Cuerpo,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        if (videos.isEmpty()) {
            Text(
                text = stringResource(R.string.repeticion_videos_vacio),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(ETIQUETA_REPETICION_VIDEOS_VACIO),
            )
        }
        videos.forEach { FilaVideo(it, acciones, galeriaDisponible) }
    }
}

@Composable
private fun FilaVideo(
    video: VideoRepeticion,
    acciones: AccionesRepeticion,
    galeriaDisponible: Boolean,
) {
    val formato = stringResource(video.formato.textoId())
    val etiqueta = video.nombreArchivo
    val tamano = FormatoEs.tamano(video.tamanoBytes)
    TarjetaWrc(
        modifier = Modifier.fillMaxWidth().testTag(ETIQUETA_REPETICION_VIDEO_PREFIJO + etiqueta),
        relleno = Espacio.m,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espacio.m),
        ) {
            Icon(
                imageVector = iconoDe(video.formato),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.repeticion_video_datos, formato, tamano),
                    style = Cuerpo,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = formatearFechaHora(video.creadoMs),
                    style = Ayuda,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Espacio.xs),
            horizontalArrangement = Arrangement.End,
        ) {
            AccionVideo(
                IconosRepeticion.Reproducir,
                stringResource(R.string.repeticion_video_reproducir, formato),
                ETIQUETA_REPETICION_REPRODUCIR_PREFIJO + etiqueta,
            ) { acciones.onReproducir(video) }
            if (galeriaDisponible) {
                AccionVideo(
                    IconosRepeticion.Galeria,
                    stringResource(R.string.repeticion_video_guardar, formato),
                    ETIQUETA_REPETICION_GALERIA_PREFIJO + etiqueta,
                ) { acciones.onGuardarEnGaleria(video) }
            }
            AccionVideo(
                IconosRepeticion.Compartir,
                stringResource(R.string.repeticion_video_compartir, formato),
                ETIQUETA_REPETICION_COMPARTIR_PREFIJO + etiqueta,
            ) { acciones.onCompartir(video) }
            AccionVideo(
                Iconos.Borrar,
                stringResource(R.string.repeticion_video_borrar, formato),
                ETIQUETA_REPETICION_BORRAR_PREFIJO + etiqueta,
            ) { acciones.onBorrar(video) }
        }
    }
}

private fun iconoDe(formato: FormatoRender): ImageVector =
    if (formato == FormatoRender.VERTICAL_9_16) IconosRepeticion.Vertical else IconosRepeticion.Horizontal

@Composable
private fun AccionVideo(
    icono: ImageVector,
    descripcion: String,
    etiqueta: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(Medidas.zonaTactil).testTag(etiqueta)) {
        Icon(icono, contentDescription = descripcion, tint = MaterialTheme.colorScheme.primary)
    }
}
