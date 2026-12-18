package app.trombito.rallycopilot.ui.alertas

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.alertas.GravedadIncidencia
import app.trombito.rallycopilot.motor.alertas.MatizIncidencia
import app.trombito.rallycopilot.motor.alertas.SubtipoIncidencia
import app.trombito.rallycopilot.motor.alertas.TipoIncidencia

/** Incidencias que van siempre en rojo (rombo rojo en el mapa, borde rojo en el banner). */
internal val GRAVES = setOf(TipoIncidencia.CORTE, TipoIncidencia.ACCIDENTE)

/**
 * Icono de una incidencia: el de su [subtipo] si lo tiene y es de su [tipo], y si no el de su tipo. El mismo en el
 * banner, el bocadillo y los marcadores del mapa.
 */
@DrawableRes
internal fun iconoIncidencia(
    tipo: TipoIncidencia,
    subtipo: SubtipoIncidencia? = null,
): Int =
    subtipo?.takeIf { it.tipo == tipo }?.let(::iconoSubtipo)
        ?: when (tipo) {
            TipoIncidencia.OBRAS -> R.drawable.ic_alerta_obras
            TipoIncidencia.ACCIDENTE -> R.drawable.ic_alerta_accidente
            TipoIncidencia.RETENCION -> R.drawable.ic_alerta_retencion
            TipoIncidencia.CORTE -> R.drawable.ic_alerta_corte
            TipoIncidencia.METEO -> R.drawable.ic_alerta_meteo
            TipoIncidencia.OTRA -> R.drawable.ic_alerta_otra
        }

/** Icono propio de cada subtipo; el firme en mal estado usa el del badén (ver iconografía 2.5). */
@DrawableRes
internal fun iconoSubtipo(subtipo: SubtipoIncidencia): Int =
    when (subtipo) {
        SubtipoIncidencia.DESPRENDIMIENTO -> R.drawable.ic_alerta_desprendimiento
        SubtipoIncidencia.INUNDACION -> R.drawable.ic_alerta_inundacion
        SubtipoIncidencia.NIEVE -> R.drawable.ic_alerta_nieve
        SubtipoIncidencia.NIEBLA -> R.drawable.ic_alerta_niebla
        SubtipoIncidencia.VIENTO -> R.drawable.ic_alerta_viento
        SubtipoIncidencia.AVERIADO -> R.drawable.ic_alerta_averiado
        SubtipoIncidencia.INCENDIO -> R.drawable.ic_alerta_incendio
        SubtipoIncidencia.OBJETO -> R.drawable.ic_alerta_objeto
        SubtipoIncidencia.VERTIDO -> R.drawable.ic_alerta_vertido
        SubtipoIncidencia.EVENTO -> R.drawable.ic_alerta_evento
        SubtipoIncidencia.VEHICULO_ESPECIAL -> R.drawable.ic_alerta_vehiculo_especial
        SubtipoIncidencia.FIRME_DETERIORADO -> R.drawable.ic_nota_baden
    }

/** Icono del matiz de una incidencia (solo en el bocadillo); el de carril estrecho es el aviso de vía «estrecha». */
@DrawableRes
internal fun iconoMatiz(matiz: MatizIncidencia): Int =
    when (matiz) {
        MatizIncidencia.CARRIL_CORTADO -> R.drawable.ic_alerta_mat_carril_cortado
        MatizIncidencia.CIRCULACION_ALTERNA -> R.drawable.ic_alerta_mat_alterna
        MatizIncidencia.DESVIO -> R.drawable.ic_alerta_mat_desvio
        MatizIncidencia.CARRIL_ESTRECHO -> R.drawable.ic_nota_estrecha
        MatizIncidencia.LIMITE_TEMPORAL -> R.drawable.ic_alerta_mat_limite
    }

/** Título de una incidencia: el de su [subtipo] si lo tiene y es de su [tipo], y si no el de su tipo. */
@StringRes
internal fun tituloIncidencia(
    tipo: TipoIncidencia,
    subtipo: SubtipoIncidencia? = null,
): Int =
    subtipo?.takeIf { it.tipo == tipo }?.let(::tituloSubtipo)
        ?: when (tipo) {
            TipoIncidencia.OBRAS -> R.string.alerta_incidencia_obras
            TipoIncidencia.ACCIDENTE -> R.string.alerta_incidencia_accidente
            TipoIncidencia.RETENCION -> R.string.alerta_incidencia_retencion
            TipoIncidencia.CORTE -> R.string.alerta_incidencia_corte
            TipoIncidencia.METEO -> R.string.alerta_incidencia_meteo
            TipoIncidencia.OTRA -> R.string.alerta_incidencia_otra
        }

@StringRes
internal fun tituloSubtipo(subtipo: SubtipoIncidencia): Int =
    when (subtipo) {
        SubtipoIncidencia.DESPRENDIMIENTO -> R.string.alerta_subtipo_desprendimiento
        SubtipoIncidencia.INUNDACION -> R.string.alerta_subtipo_inundacion
        SubtipoIncidencia.NIEVE -> R.string.alerta_subtipo_nieve
        SubtipoIncidencia.NIEBLA -> R.string.alerta_subtipo_niebla
        SubtipoIncidencia.VIENTO -> R.string.alerta_subtipo_viento
        SubtipoIncidencia.AVERIADO -> R.string.alerta_subtipo_averiado
        SubtipoIncidencia.INCENDIO -> R.string.alerta_subtipo_incendio
        SubtipoIncidencia.OBJETO -> R.string.alerta_subtipo_objeto
        SubtipoIncidencia.VERTIDO -> R.string.alerta_subtipo_vertido
        SubtipoIncidencia.EVENTO -> R.string.alerta_subtipo_evento
        SubtipoIncidencia.VEHICULO_ESPECIAL -> R.string.alerta_subtipo_vehiculo_especial
        SubtipoIncidencia.FIRME_DETERIORADO -> R.string.alerta_subtipo_firme
    }

/** Nombre hablado del matiz (TalkBack del icono del bocadillo). */
@StringRes
internal fun tituloMatiz(matiz: MatizIncidencia): Int =
    when (matiz) {
        MatizIncidencia.CARRIL_CORTADO -> R.string.alerta_matiz_carril_cortado
        MatizIncidencia.CIRCULACION_ALTERNA -> R.string.alerta_matiz_circulacion_alterna
        MatizIncidencia.DESVIO -> R.string.alerta_matiz_desvio
        MatizIncidencia.CARRIL_ESTRECHO -> R.string.alerta_matiz_carril_estrecho
        MatizIncidencia.LIMITE_TEMPORAL -> R.string.alerta_matiz_limite
    }

/**
 * Nombre de la imagen del marcador de una incidencia en el estilo del mapa: una por icono (el del [subtipo] si lo
 * tiene y es de su [tipo], si no el del tipo), con variante roja si es [grave] y de borde discontinuo si es
 * [programada] (solo las obras la tienen: ver [imagenesDeIncidencias]).
 */
internal fun imagenMarcador(
    tipo: TipoIncidencia,
    subtipo: SubtipoIncidencia? = null,
    grave: Boolean = false,
    programada: Boolean = false,
): String {
    val icono = subtipo?.takeIf { it.tipo == tipo }?.name ?: tipo.name
    return "incidencia-" + icono.lowercase() + (if (grave) "-grave" else "") + (if (programada) "-programada" else "")
}

/** La imagen del mapa de un marcador: solo las obras tienen variante programada. */
internal fun imagenDeMarcador(marcador: MarcadorIncidencia): String =
    imagenMarcador(
        marcador.tipo,
        marcador.subtipo,
        grave = esIncidenciaGrave(marcador.tipo, marcador.gravedad),
        programada = marcador.programada && marcador.tipo == TipoIncidencia.OBRAS,
    )

/** Una incidencia es grave (rombo rojo) si corta la carretera, es un accidente o su gravedad es alta. */
internal fun esIncidenciaGrave(
    tipo: TipoIncidencia,
    gravedad: GravedadIncidencia?,
): Boolean = tipo in GRAVES || gravedad == GravedadIncidencia.ALTA

/** Qué dibuja una imagen de marcador de incidencia: su icono y cómo va el rombo. */
internal data class ImagenIncidencia(
    val nombre: String,
    @DrawableRes val icono: Int,
    val grave: Boolean,
    val programada: Boolean,
)

/**
 * Todas las imágenes de marcador de incidencia que se registran en el mapa: cada icono (un tipo sin subtipo propio o
 * un subtipo) en normal y en grave, más las obras en su variante programada (normal y grave).
 */
internal fun imagenesDeIncidencias(): List<ImagenIncidencia> {
    val claves: List<Pair<TipoIncidencia, SubtipoIncidencia?>> =
        TipoIncidencia.entries.map { it to null } + SubtipoIncidencia.entries.map { it.tipo to it }
    return claves.flatMap { (tipo, subtipo) ->
        listOf(false, true).flatMap { grave ->
            val programadas = if (tipo == TipoIncidencia.OBRAS) listOf(false, true) else listOf(false)
            programadas.map { programada ->
                ImagenIncidencia(
                    nombre = imagenMarcador(tipo, subtipo, grave, programada),
                    icono = iconoIncidencia(tipo, subtipo),
                    grave = grave,
                    programada = programada,
                )
            }
        }
    }
}
