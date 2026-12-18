package app.trombito.rallycopilot.ui.copiloto

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.voz.VozCopiloto
import app.trombito.rallycopilot.motor.voz.CanalVoz
import app.trombito.rallycopilot.motor.voz.ModoCopiloto

/** Icono vectorial del canal (mismo trazo que los `ic_nota_*`): alerta, nota de roadbook y flecha de giro. */
@DrawableRes
fun CanalVoz.icono(): Int =
    when (this) {
        CanalVoz.ALERTAS -> R.drawable.ic_modo_alertas
        CanalVoz.NOTAS -> R.drawable.ic_modo_notas
        CanalVoz.RUTA -> R.drawable.ic_modo_ruta
    }

@StringRes
fun CanalVoz.nombre(): Int =
    when (this) {
        CanalVoz.ALERTAS -> R.string.copiloto_modo_alertas
        CanalVoz.NOTAS -> R.string.copiloto_modo_notas
        CanalVoz.RUTA -> R.string.copiloto_modo_ruta
    }

@StringRes
fun CanalVoz.detalle(): Int =
    when (this) {
        CanalVoz.ALERTAS -> R.string.copiloto_modo_alertas_detalle
        CanalVoz.NOTAS -> R.string.copiloto_modo_notas_detalle
        CanalVoz.RUTA -> R.string.copiloto_modo_ruta_detalle
    }

/** Qué canal manda en el icono del botón cuando hay dos activos: las notas (el corazón del copiloto), luego alertas. */
private val ORDEN_ICONO = listOf(CanalVoz.NOTAS, CanalVoz.ALERTAS, CanalVoz.RUTA)

/**
 * Icono del botón del casco: el altavoz tachado en silencio, el casco con los tres canales y, con uno o dos, el del
 * canal activo (con dos, el de [ORDEN_ICONO] que esté activo).
 */
@DrawableRes
fun ModoCopiloto.icono(): Int =
    when {
        silencio -> R.drawable.ic_modo_silencio
        completo -> R.drawable.ic_modo_completo
        else -> ORDEN_ICONO.first { activo(it) }.icono()
    }

/** Clave corta del modo para etiquetas de prueba: `silencio`, `completo` o los canales activos (`alertas-ruta`). */
fun ModoCopiloto.clave(): String =
    when {
        silencio -> "silencio"
        completo -> "completo"
        else -> CanalVoz.entries.filter { activo(it) }.joinToString("-") { it.name.lowercase() }
    }

/** Nombre del modo: «Silencio», «Completo», el del canal o, con dos, «Alertas y ruta». */
@Composable
fun ModoCopiloto.etiqueta(): String =
    when {
        silencio -> {
            stringResource(R.string.copiloto_modo_silencio)
        }

        completo -> {
            stringResource(R.string.copiloto_modo_completo)
        }

        else -> {
            val nombres = CanalVoz.entries.filter { activo(it) }.map { stringResource(it.nombre()) }
            if (nombres.size == 1) {
                nombres.first()
            } else {
                stringResource(R.string.copiloto_modo_unido, nombres.first(), nombres.last().lowercase())
            }
        }
    }

/** Una línea de lo que dice el copiloto con este modo. */
@Composable
fun ModoCopiloto.descripcion(): String =
    when {
        silencio -> stringResource(R.string.copiloto_modo_silencio_detalle)
        completo -> stringResource(R.string.copiloto_modo_completo_detalle)
        else -> stringResource(R.string.copiloto_modo_parcial_detalle, etiqueta().lowercase())
    }

/** Nombre de la voz como en el catálogo de Ajustes: «Dave» y «Sharvard». */
@StringRes
fun VozCopiloto.nombre(): Int =
    when (this) {
        VozCopiloto.DAVEFX -> R.string.ajustes_voz_davefx
        VozCopiloto.SHARVARD -> R.string.ajustes_voz_sharvard
    }
