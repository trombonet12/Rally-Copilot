package app.trombito.rallycopilot.data.repeticion

import androidx.annotation.RawRes
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.repeticion.PistaMusica

/**
 * El MP3 (CC BY 4.0) empaquetado en `res/raw` de cada pista: `musica_<id>.mp3` (ver [PistaMusica.id]). Es lo que el
 * render mezcla como pista de audio del vídeo. Título, autor y licencia: Ajustes > Acerca de.
 */
@RawRes
fun PistaMusica.recursoRaw(): Int =
    when (this) {
        PistaMusica.EXHILARATE -> R.raw.musica_exhilarate
        PistaMusica.READY_AIM_FIRE -> R.raw.musica_ready_aim_fire
        PistaMusica.BLOWN_AWAY -> R.raw.musica_blown_away
        PistaMusica.EIGHTIES_ACTION -> R.raw.musica_eighties_action
        PistaMusica.NEOLITH -> R.raw.musica_neolith
        PistaMusica.ARPANAUTS -> R.raw.musica_arpanauts
    }

/** El archivo de golpes de la pista (`musica_<id>_golpes.txt`, ver `scripts/detectar-golpes.py`). */
@RawRes
fun PistaMusica.recursoGolpes(): Int =
    when (this) {
        PistaMusica.EXHILARATE -> R.raw.musica_exhilarate_golpes
        PistaMusica.READY_AIM_FIRE -> R.raw.musica_ready_aim_fire_golpes
        PistaMusica.BLOWN_AWAY -> R.raw.musica_blown_away_golpes
        PistaMusica.EIGHTIES_ACTION -> R.raw.musica_eighties_action_golpes
        PistaMusica.NEOLITH -> R.raw.musica_neolith_golpes
        PistaMusica.ARPANAUTS -> R.raw.musica_arpanauts_golpes
    }
