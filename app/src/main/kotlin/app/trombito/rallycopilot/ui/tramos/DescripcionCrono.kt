package app.trombito.rallycopilot.ui.tramos

import android.content.res.Resources
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.comun.FormatoEs

private const val MS_DECIMA = 100L
private const val DECIMAS_SEGUNDO = 10L
private const val DECIMAS_MINUTO = 600L

/** Tiempo dicho en voz alta: «2 minutos 30,4 segundos» (TalkBack lee las cifras en español). */
internal fun descripcionTiempo(
    recursos: Resources,
    ms: Long,
): String {
    val d = ms.coerceAtLeast(0L) / MS_DECIMA
    return descripcionDecimas(recursos, d)
}

private fun descripcionDecimas(
    recursos: Resources,
    d: Long,
): String {
    val minutos = (d / DECIMAS_MINUTO).toInt()
    val segundos = FormatoEs.decimal((d % DECIMAS_MINUTO) / DECIMAS_SEGUNDO.toDouble())
    val partesSegundos = recursos.getString(R.string.crono_segundos, segundos)
    return if (minutos > 0) {
        recursos.getQuantityString(R.plurals.crono_minutos, minutos, minutos) + " " + partesSegundos
    } else {
        partesSegundos
    }
}

/** Delta dicho en voz alta: «más 1,2 segundos», «menos 0,3 segundos» o «igual que tu mejor tiempo». */
internal fun descripcionDelta(
    recursos: Resources,
    ms: Long,
): String =
    when (signoDelta(ms)) {
        SignoDelta.IGUAL -> recursos.getString(R.string.crono_delta_igual)
        SignoDelta.MEJOR -> recursos.getString(R.string.crono_delta_menos, descripcionDecimas(recursos, decimas(ms)))
        SignoDelta.PEOR -> recursos.getString(R.string.crono_delta_mas, descripcionDecimas(recursos, decimas(ms)))
    }

/** Delta contra la media dicho en voz alta: «más 1,2 segundos», «menos 0,3 segundos» o «igual que tu media». */
internal fun descripcionDeltaMedia(
    recursos: Resources,
    ms: Long,
): String =
    if (signoDelta(ms) == SignoDelta.IGUAL) {
        recursos.getString(R.string.crono_delta_igual_media)
    } else {
        descripcionDelta(recursos, ms)
    }

/** Los deltas del cronómetro: contra el récord ([recordMs]) y, con dos o más pasadas, contra la media ([mediaMs]). */
internal data class DeltasCrono(
    val recordMs: Long?,
    val mediaMs: Long? = null,
)

/**
 * Lo que TalkBack lee del cronómetro; con [distanciaSubtramo] dice que es un subtramo y de qué longitud y con
 * [DeltasCrono.mediaMs] añade el delta contra la media.
 */
internal fun descripcionCronometro(
    recursos: Resources,
    transcurridoMs: Long,
    deltas: DeltasCrono,
    listo: Boolean,
    distanciaSubtramo: String?,
): String {
    val base = descripcionBase(recursos, transcurridoMs, deltas.recordMs, listo, distanciaSubtramo)
    val deltaMediaMs = deltas.mediaMs
    if (listo || deltaMediaMs == null) return base
    val media = descripcionDeltaMedia(recursos, deltaMediaMs)
    return base + ". " + recursos.getString(R.string.crono_hud_descripcion_media, media)
}

private fun descripcionBase(
    recursos: Resources,
    transcurridoMs: Long,
    deltaMs: Long?,
    listo: Boolean,
    distanciaSubtramo: String?,
): String {
    val tiempo = descripcionTiempo(recursos, transcurridoMs)
    val delta = deltaMs?.let { descripcionDelta(recursos, it) }
    return when {
        listo -> {
            recursos.getString(R.string.crono_listo_descripcion)
        }

        distanciaSubtramo != null && delta == null -> {
            recursos.getString(R.string.subtramo_hud_descripcion_sin_delta, distanciaSubtramo, tiempo)
        }

        distanciaSubtramo != null -> {
            recursos.getString(R.string.subtramo_hud_descripcion, distanciaSubtramo, tiempo, delta)
        }

        delta == null -> {
            recursos.getString(R.string.crono_hud_descripcion_sin_delta, tiempo)
        }

        else -> {
            recursos.getString(R.string.crono_hud_descripcion, tiempo, delta)
        }
    }
}
