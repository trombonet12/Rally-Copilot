package app.trombito.rallycopilot.ui.comun

import androidx.annotation.StringRes
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.ajustes.ColorMarcador
import app.trombito.rallycopilot.domain.ajustes.IconoPosicion

/*
 * Los dibujos del icono de posición ya no son recursos: se pintan en un bitmap con los colores elegidos (ver
 * `ui/mapa/MarcadorPosicion.kt`). Aquí solo viven sus nombres, que lee TalkBack y salen en Ajustes.
 */

/** Nombre del icono de posición («Flecha», «Galones», «Coche de rally»...). */
@StringRes
fun IconoPosicion.nombre(): Int =
    when (this) {
        IconoPosicion.FLECHA -> R.string.icono_posicion_flecha
        IconoPosicion.GALONES -> R.string.icono_posicion_galones
        IconoPosicion.DELTA -> R.string.icono_posicion_delta
        IconoPosicion.GOTA -> R.string.icono_posicion_gota
        IconoPosicion.CASCO -> R.string.icono_posicion_casco
        IconoPosicion.COCHE_RALLY -> R.string.icono_posicion_coche
        IconoPosicion.MONOPLAZA -> R.string.icono_posicion_monoplaza
        IconoPosicion.CLASICO -> R.string.icono_posicion_clasico
        IconoPosicion.HELICOPTERO -> R.string.icono_posicion_helicoptero
        IconoPosicion.KART -> R.string.icono_posicion_kart
        IconoPosicion.TROMBITO -> R.string.icono_posicion_trombito
    }

/** Nombre del color de la paleta del marcador. */
@StringRes
fun ColorMarcador.nombre(): Int =
    when (this) {
        ColorMarcador.LATON -> R.string.icono_posicion_color_laton
        ColorMarcador.ROJO -> R.string.icono_posicion_color_rojo
        ColorMarcador.BLANCO -> R.string.icono_posicion_color_blanco
        ColorMarcador.AZUL -> R.string.icono_posicion_color_azul
        ColorMarcador.VERDE -> R.string.icono_posicion_color_verde
        ColorMarcador.NARANJA -> R.string.icono_posicion_color_naranja
        ColorMarcador.VIOLETA -> R.string.icono_posicion_color_violeta
        ColorMarcador.CARBON -> R.string.icono_posicion_color_carbon
    }
