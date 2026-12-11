package app.trombito.rallycopilot.data.repeticion

import androidx.annotation.RawRes
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.repeticion.PistaMusica

/**
 * El MP3 CC0 empaquetado en `res/raw` de cada pista: `musica_<id>.mp3` (ver [PistaMusica.id]). Es lo que el render
 * mezcla como pista de audio del vídeo. Título, autor y licencia: Ajustes > Acerca de.
 */
@RawRes
fun PistaMusica.recursoRaw(): Int =
    when (this) {
        PistaMusica.WAR_AROUND_US -> R.raw.musica_war_around_us
        PistaMusica.FLUX_ROCKER -> R.raw.musica_flux_rocker
        PistaMusica.HEROIC_CHARGE -> R.raw.musica_heroic_charge
    }
