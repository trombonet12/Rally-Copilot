package app.trombito.rallycopilot.ui.perfil.vitrina

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.motor.perfil.CategoriaVitrina
import java.util.concurrent.ConcurrentHashMap

private const val LADO_ICONO = 24f
private const val GROSOR_ICONO = 2f

/** Icono que se graba en cada trofeo si su id no está en la tabla. */
private const val ICONO_POR_DEFECTO = "star"

/**
 * Iconos de trazo (lienzo de 24 × 24) de los trofeos, los de la maqueta aprobada. Se graban en el centro del metal y
 * rotulan los estantes. Cada clave es un trazado SVG que se interpreta una sola vez.
 */
internal object TrazosTrofeo {
    private val DATOS: Map<String, String> =
        mapOf(
            "road" to "M8 21L10 3M16 21L14 3M12 6v3M12 12v3M12 18v3",
            "route" to
                "M4 18a2 2 0 1 0 4 0a2 2 0 1 0 -4 0M16 6a2 2 0 1 0 4 0a2 2 0 1 0 -4 0 " +
                "M8 18h6a3 3 0 0 0 0-6h-4a3 3 0 0 1 0-6h6",
            "curve" to "M7 21c0-7 10-6 10-18",
            "hair" to "M5 21V8a4 4 0 0 1 8 0v8a4 4 0 0 0 6 3",
            "compass" to "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0M15.5 8.5l-2 5-5 2 2-5z",
            "watch" to "M5 14a7 7 0 1 0 14 0a7 7 0 1 0 -14 0M12 14v-3M9 2h6M12 2v3",
            "star" to "M12 3l2.7 5.8 6.3.7-4.7 4.3 1.3 6.2L12 17l-5.6 3 1.3-6.2L3 9.5l6.3-.7z",
            "bolt" to "M13 2L5 14h6l-1 8 8-12h-6z",
            "cal" to
                "M6 5h12a2 2 0 0 1 2 2v11a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-11a2 2 0 0 1 2 -2z " +
                "M4 10h16M9 3v4M15 3v4",
            "sunrise" to "M4 18h16M7 18a5 5 0 0 1 10 0M12 6v3M5 11l2 2M19 11l-2 2",
            "moon" to "M20 14A8 8 0 1 1 10 4a6 6 0 0 0 10 10z",
            "secund" to "M4 20c4-2 4-8 8-8s4-6 8-8",
            "autov" to "M4 12h16M15 7l5 5-5 5",
            "house" to "M4 11l8-7 8 7M6 10v10h12V10",
            "pin" to "M12 21s7-6 7-12a7 7 0 0 0-14 0c0 6 7 12 7 12zM9.5 9a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0",
            "drop" to "M12 3c4 5 6 8 6 11a6 6 0 0 1-12 0c0-3 2-6 6-11z",
            "spiral" to "M12 12m-1 0a1 1 0 1 1 2 0a3 3 0 0 1-6 0a5 5 0 0 1 10 0a7 7 0 0 1-14 0",
            "chevs" to "M5 6l6 6-6 6M12 6l6 6-6 6",
            "stop" to "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0M12 7v6M12 16v.5",
            "pedal" to "M8 3h8l2 14H6zM5 21h14",
            "warn" to "M12 3l10 18H2zM12 10v5M12 18v.5",
            "rocket" to "M12 3c4 2 6 6 5 12H7c-1-6 1-10 5-12zM9 15l-3 5M15 15l3 5M12 9v.5",
            "gauge" to "M4 17a8 8 0 1 1 16 0M12 17l4-6",
            "shield" to "M12 3l8 3v6c0 5-4 8-8 9-4-1-8-4-8-9V6zM8.5 12l2.5 2.5 4.5-5",
            "flag" to "M5 21V4M5 5h12l-2 4 2 4H5",
            "leaf" to "M5 19c0-9 5-14 14-14 0 9-5 14-14 14zM5 19l8-8",
            "lock" to
                "M7 11h10a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-6a2 2 0 0 1 2 -2z " +
                "M8 11V8a4 4 0 0 1 8 0v3",
            "chev" to "M9 6l6 6-6 6",
        )

    private val ICONO_DE_MEDALLA: Map<String, String> =
        mapOf(
            "kilometros" to "road",
            "viaje_largo" to "route",
            "cazacurvas" to "curve",
            "horquillas" to "hair",
            "explorador" to "compass",
            "record_man" to "star",
            "horas_de_vuelo" to "watch",
            "coleccionista_de_tramos" to "flag",
            "rey_de_las_secundarias" to "secund",
            "senor_de_la_autovia" to "autov",
            "alcalde_del_barrio" to "house",
            "fiel_a_su_carretera" to "pin",
            "seda" to "drop",
            "fuerza_g" to "spiral",
            "constancia" to "bolt",
            "habitual" to "cal",
            "madrugador" to "sunrise",
            "buho" to "moon",
            "el_mas_rapido" to "chevs",
            "frenazo" to "stop",
            "pie_de_plomo" to "pedal",
            "kamikaze" to "warn",
            "cohete" to "rocket",
            "exceso_de_velocidad" to "gauge",
            "ciudadano_ejemplar" to "shield",
        )

    private val CACHE = ConcurrentHashMap<String, Path>()

    /** La clave del icono de la medalla [id]; una estrella si es una nueva sin icono propio. */
    fun claveDe(id: String): String = ICONO_DE_MEDALLA[id] ?: ICONO_POR_DEFECTO

    /** La clave del icono que rotula el estante de la [categoria]. */
    fun claveDe(categoria: CategoriaVitrina): String =
        when (categoria) {
            CategoriaVitrina.CARRETERA -> "road"
            CategoriaVitrina.VIAS -> "secund"
            CategoriaVitrina.ESTILO -> "leaf"
            CategoriaVitrina.CONSTANCIA -> "bolt"
            CategoriaVitrina.CARACTER -> "shield"
        }

    /** El trazado de la [clave] en un lienzo de 24 × 24. */
    fun trazado(clave: String): Path =
        CACHE.getOrPut(clave) { PathParser().parsePathString(DATOS.getValue(clave)).toPath() }
}

/** Un icono de trazo de la maqueta: líneas redondeadas de 2 en un lienzo de 24, del [color] dado y de [lado] dp. */
@Composable
internal fun IconoTrazo(
    clave: String,
    color: Color,
    modifier: Modifier = Modifier,
    lado: Dp = 24.dp,
) {
    val trazado = TrazosTrofeo.trazado(clave)
    Canvas(modifier.size(lado)) {
        val escala = size.width / LADO_ICONO
        withTransform({ scale(escala, escala, pivot = Offset.Zero) }) {
            drawPath(
                trazado,
                color,
                style = Stroke(GROSOR_ICONO, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}
