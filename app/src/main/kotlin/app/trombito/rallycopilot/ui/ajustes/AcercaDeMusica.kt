package app.trombito.rallycopilot.ui.ajustes

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio

const val ETIQUETA_ACERCA_MUSICA = "acerca-musica"
const val ETIQUETA_ACERCA_PISTA_PREFIJO = "acerca-pista-"

/** Una pista de música empaquetada: título, autor y ficha de Freesound (todo CC0). */
internal class PistaAtribuida(
    @StringRes val titulo: Int,
    @StringRes val autor: Int,
    @StringRes val enlace: Int,
)

/** Las tres pistas CC0 de la repetición, en el orden en que se ofrecen. */
internal val PISTAS_ATRIBUIDAS: List<PistaAtribuida> =
    listOf(
        PistaAtribuida(
            R.string.acerca_musica_war_around_us_titulo,
            R.string.acerca_musica_war_around_us_autor,
            R.string.acerca_musica_war_around_us_enlace,
        ),
        PistaAtribuida(
            R.string.acerca_musica_flux_rocker_titulo,
            R.string.acerca_musica_flux_rocker_autor,
            R.string.acerca_musica_flux_rocker_enlace,
        ),
        PistaAtribuida(
            R.string.acerca_musica_heroic_charge_titulo,
            R.string.acerca_musica_heroic_charge_autor,
            R.string.acerca_musica_heroic_charge_enlace,
        ),
    )

/**
 * Sección «Música de la repetición» de Acerca de: por pista, título y autor, la licencia CC0 y su enlace (al tocarla
 * se abre la ficha).
 */
@Composable
internal fun SeccionMusicaAcercaDe(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().testTag(ETIQUETA_ACERCA_MUSICA),
        verticalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        Text(
            text = stringResource(R.string.acerca_musica_titulo),
            style = Cuerpo,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = Espacio.m).semantics { heading() },
        )
        PISTAS_ATRIBUIDAS.forEachIndexed { indice, pista -> FilaPista(indice, pista) }
    }
}

@Composable
private fun FilaPista(
    indice: Int,
    pista: PistaAtribuida,
) {
    val titulo = stringResource(pista.titulo)
    val autor = stringResource(pista.autor)
    val enlace = stringResource(pista.enlace)
    val abrir = stringResource(R.string.acerca_musica_abrir, titulo)
    val uri = LocalUriHandler.current
    TarjetaWrc(
        modifier = Modifier.testTag(ETIQUETA_ACERCA_PISTA_PREFIJO + indice).semantics { contentDescription = abrir },
        relleno = Espacio.m,
        onClick = { runCatching { uri.openUri(enlace) } },
    ) {
        Text(
            text = titulo,
            style = Cuerpo,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(text = autor, style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = stringResource(R.string.acerca_musica_licencia),
            style = Ayuda,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = enlace, style = Ayuda, color = MaterialTheme.colorScheme.primary)
    }
}
