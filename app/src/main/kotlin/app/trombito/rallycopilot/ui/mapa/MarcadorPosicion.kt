package app.trombito.rallycopilot.ui.mapa

import android.content.Context
import android.graphics.Bitmap
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.ajustes.IconoPosicion
import app.trombito.rallycopilot.domain.ajustes.OpcionesMarcador
import app.trombito.rallycopilot.domain.ajustes.TamanoMarcador
import org.maplibre.android.location.LocationComponentOptions
import org.maplibre.android.maps.Style
import app.trombito.rallycopilot.comun.marcador.bitmapMarcador as bitmapMarcadorComun
import app.trombito.rallycopilot.comun.marcador.ladoBitmapMarcadorDp as ladoBitmapComun

/** El lado del bitmap del marcador en dp (ver `comun.marcador`). */
internal fun ladoBitmapMarcadorDp(tamano: TamanoMarcador): Float = ladoBitmapComun(tamano)

/** El bitmap del marcador (lo dibuja `comun.marcador`, el mismo que usa la repetición en vídeo). */
internal fun bitmapMarcador(
    icono: IconoPosicion,
    opciones: OpcionesMarcador,
    densidad: Float,
): Bitmap = bitmapMarcadorComun(icono, opciones, densidad)

/** Lo que de verdad cambia el dibujo: el dorsal de un icono que no lo admite o el acento de la flecha no cuentan. */
private data class ClaveMarcador(
    val icono: IconoPosicion,
    val opciones: OpcionesMarcador,
    val densidad: Float,
)

private fun claveDe(
    icono: IconoPosicion,
    opciones: OpcionesMarcador,
    densidad: Float,
) = ClaveMarcador(
    icono,
    opciones.copy(
        principal = opciones.principalDe(icono),
        acento = if (icono.usaAcento) opciones.acentoDe(icono) else null,
        dorsal = opciones.dorsalDe(icono),
    ),
    densidad,
)

/**
 * Guarda el último bitmap del marcador: se vuelve a pintar solo cuando cambia algo que se ve (icono, colores,
 * contorno, halo, tamaño, dorsal donde cabe o la densidad). [pintados] cuenta cuántas veces se ha pintado de verdad.
 */
internal class GeneradorMarcador {
    private var ultimaClave: ClaveMarcador? = null
    private var ultimoBitmap: Bitmap? = null

    var pintados: Int = 0
        private set

    fun bitmap(
        icono: IconoPosicion,
        opciones: OpcionesMarcador,
        densidad: Float,
    ): Bitmap {
        val clave = claveDe(icono, opciones, densidad)
        val guardado = ultimoBitmap
        if (guardado != null && clave == ultimaClave) return guardado
        return bitmapMarcador(icono, opciones, densidad).also {
            ultimaClave = clave
            ultimoBitmap = it
            pintados++
        }
    }

    /** El nombre de la imagen del estilo de esa configuración: distinta para cada una, igual si no cambia nada. */
    fun nombre(
        icono: IconoPosicion,
        opciones: OpcionesMarcador,
        densidad: Float,
    ): String = PREFIJO_IMAGEN + claveDe(icono, opciones, densidad).hashCode().toUInt().toString(HEX)

    private companion object {
        const val PREFIJO_IMAGEN = "rally-marcador-"
        const val HEX = 16
    }
}

/** El generador de la app: un único marcador a la vez (el de los ajustes), compartido por todas las vistas de mapa. */
internal val GENERADOR_MARCADOR = GeneradorMarcador()

private var imagenAnterior: String? = null

/**
 * Opciones del `LocationComponent` con el marcador elegido: el bitmap se añade al [estilo] con un nombre propio y todas
 * las capas del componente (GPS, brújula, normal y obsoleto) lo usan; el círculo de fondo y el de precisión no se ven.
 * Se llama al activar el componente y cada vez que cambia el icono o sus opciones; el estilo nuevo (al cambiar de
 * mapa) recibe la imagen otra vez sin repintarla.
 */
internal fun opcionesUbicacion(
    contexto: Context,
    estilo: Style,
    icono: IconoPosicion,
    opciones: OpcionesMarcador,
): LocationComponentOptions {
    val densidad = contexto.resources.displayMetrics.density
    val nombre = GENERADOR_MARCADOR.nombre(icono, opciones, densidad)
    if (estilo.getImage(nombre) == null) {
        estilo.addImage(nombre, GENERADOR_MARCADOR.bitmap(icono, opciones, densidad))
    }
    imagenAnterior?.takeIf { it != nombre }?.let { estilo.removeImage(it) }
    imagenAnterior = nombre
    val vacio = R.drawable.ic_posicion_vacio
    return LocationComponentOptions
        .builder(contexto)
        .gpsName(nombre)
        .foregroundName(nombre)
        .foregroundStaleName(nombre)
        .bearingName(nombre)
        .gpsDrawable(vacio)
        .foregroundDrawable(vacio)
        .foregroundDrawableStale(vacio)
        .bearingDrawable(vacio)
        .backgroundDrawable(vacio)
        .backgroundDrawableStale(vacio)
        .accuracyAlpha(0f)
        .accuracyAnimationEnabled(false)
        .elevation(0f)
        .build()
}
