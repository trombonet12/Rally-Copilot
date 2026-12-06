package app.trombito.rallycopilot.ui.ajustes

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comunidad.IconosComunidad
import kotlinx.serialization.Serializable

const val ETIQUETA_SECCION_PREFIJO = "ajustes-seccion-"
const val ETIQUETA_SECCION_PREVISTA_PREFIJO = "ajustes-prevista-de-"

/**
 * Las cinco categorías de la portada de Ajustes, una fila cada una. Cada una abre su subpantalla (vista previa fija
 * arriba, controles debajo, agrupados con subtítulos): [COPILOTO] (modo, notas, voz, indicaciones y escucha),
 * [CONDUCCION] (tramos y cronómetro), [MAPA] (estilo, capas, mapas offline y regiones, tema), [DATOS] (grupos, copia y
 * privacidad) y [AYUDA] (ayuda y acceso a Acerca de). [clave] identifica la fila en las pruebas.
 *
 * Hasta la 2.1 eran ocho (copiloto, voz, tramos, mapa, escucha, tema, datos y ayuda): [deClave] traduce esas claves a
 * las categorías en que se reparten ahora, para que ningún acceso antiguo se rompa.
 */
@Keep
@Serializable
enum class SeccionAjustes(
    val clave: String,
) {
    COPILOTO("copiloto"),
    CONDUCCION("conduccion"),
    MAPA("mapa"),
    DATOS("datos"),
    AYUDA("ayuda"),
    ;

    companion object {
        /**
         * Cada clave, nueva o de las ocho secciones antiguas, con la categoría que la contiene y, si era una de las que
         * ahora comparten pantalla (voz, escucha, tema...), la vista previa con la que se abre; null si no existe.
         */
        fun deClave(clave: String): DestinoAjustes? =
            when (clave) {
                "copiloto" -> DestinoAjustes(COPILOTO)
                "voz", "escucha", "notas", "indicaciones" -> DestinoAjustes(COPILOTO, clave)
                "conduccion", "tramos" -> DestinoAjustes(CONDUCCION)
                "mapa" -> DestinoAjustes(MAPA)
                "tema" -> DestinoAjustes(MAPA, clave)
                "datos" -> DestinoAjustes(DATOS)
                "ayuda" -> DestinoAjustes(AYUDA)
                else -> null
            }
    }
}

/**
 * Una categoría de Ajustes y, dentro de ella, la vista previa (la `clave` de uno de sus grupos) con la que se abre; sin
 * [previa] se abre la del primer grupo.
 */
data class DestinoAjustes(
    val seccion: SeccionAjustes,
    val previa: String? = null,
)

@StringRes
internal fun SeccionAjustes.titulo(): Int =
    when (this) {
        SeccionAjustes.COPILOTO -> R.string.ajustes_seccion_copiloto
        SeccionAjustes.CONDUCCION -> R.string.ajustes_seccion_conduccion
        SeccionAjustes.MAPA -> R.string.ajustes_seccion_mapa
        SeccionAjustes.DATOS -> R.string.ajustes_seccion_datos
        SeccionAjustes.AYUDA -> R.string.ajustes_seccion_ayuda
    }

/** El icono de casco del copiloto (el mismo que el botón de la hoja del mapa), si la sección usa un recurso propio. */
@DrawableRes
internal fun SeccionAjustes.iconoRecurso(): Int? =
    if (this ==
        SeccionAjustes.COPILOTO
    ) {
        R.drawable.ic_modo_completo
    } else {
        null
    }

internal fun SeccionAjustes.icono(): ImageVector =
    when (this) {
        SeccionAjustes.COPILOTO -> Iconos.Piloto
        SeccionAjustes.CONDUCCION -> Iconos.Cronometro
        SeccionAjustes.MAPA -> Iconos.Mapa
        SeccionAjustes.DATOS -> IconosComunidad.Grupo
        SeccionAjustes.AYUDA -> Iconos.Ayuda
    }
