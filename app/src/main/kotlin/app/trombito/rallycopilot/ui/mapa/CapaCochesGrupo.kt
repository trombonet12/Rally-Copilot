package app.trombito.rallycopilot.ui.mapa

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.animation.LinearInterpolator
import androidx.compose.runtime.Immutable
import androidx.core.graphics.ColorUtils
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.comunidad.CocheVivo
import app.trombito.rallycopilot.domain.comunidad.EstadoSesion
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val ID_FUENTE = "coches-grupo-fuente"
private const val ID_CAPA = "coches-grupo-capa"
private const val PREFIJO_IMAGEN = "coche-grupo-"
internal const val PROPIEDAD_RUMBO_COCHE = "rumbo"
internal const val PROPIEDAD_IMAGEN_COCHE = "imagen"
internal const val PROPIEDAD_ETIQUETA_COCHE = "etiqueta"
internal const val PROPIEDAD_ESTIMADA_COCHE = "estimada"

/** Opacidad de un coche cuya posición es estimada (sin datos recientes): se ve que no es exacta. */
internal const val OPACIDAD_COCHE_ESTIMADO = 0.5f

/** Lado de la flecha de coche en dp: algo menor que la propia, para distinguirla de un vistazo. */
private const val LADO_FLECHA_DP = 38f
private const val LADO_VIEWPORT = 48f
private const val DESPLAZAMIENTO_SEGUNDA_PUNTA = 17f
private const val GROSOR_CONTORNO = 5f
private const val COLOR_CONTORNO = 0xFF14161A.toInt()
private const val ACLARADO_PUNTA_DELANTERA = 0.35f

private const val COLOR_TEXTO = "#F2EDE0"
private const val COLOR_HALO = "#0E0F12"
private const val HALO_DP = 2.5f
private const val TEXTO_SP = 12f
private const val SEPARACION_TEXTO_EM = 1.7f
private const val ANCHO_MAX_TEXTO_EM = 9f
private val FUENTE_TEXTO = arrayOf("Noto Sans Medium")

/** Lo que dura el deslizamiento entre dos posiciones: los datos llegan cada 2–3 s, así que el coche no se para. */
internal const val DURACION_ANIMACION_COCHES_MS = 2_000L

/** Un salto mayor que esto entre dos posiciones (reconexión, cambio de ruta estimada) se coloca sin deslizar. */
internal const val SALTO_MAXIMO_COCHES_M = 200.0

private const val SEGUNDOS_MINUTO = 60
private const val MS_SEGUNDO = 1_000L

/** Otro coche del grupo listo para pintar: [etiqueta] ya trae su nombre (y «hace N s» si está congelado). */
@Immutable
data class CocheGrupoMapa(
    val autor: String,
    val etiqueta: String,
    val color: Int,
    val posicion: PuntoGeo,
    val rumboGrados: Float,
    val estimada: Boolean,
)

/** Los otros coches de la sesión activa para el mapa; sin sesión, ninguno. */
internal fun cochesParaMapa(
    estado: EstadoSesion.Activa?,
    recursos: Resources,
): List<CocheGrupoMapa> =
    estado?.coches.orEmpty().map { coche ->
        CocheGrupoMapa(
            autor = coche.miembro.autor,
            etiqueta = etiquetaCoche(recursos, coche),
            color = coche.miembro.color,
            posicion = coche.posicion,
            rumboGrados = coche.rumboGrados,
            estimada = coche.estimada,
        )
    }

/** El nombre del coche y, si lleva más de ~60 s sin datos, «hace N s» (o minutos) debajo. */
internal fun etiquetaCoche(
    recursos: Resources,
    coche: CocheVivo,
): String {
    val nombre = coche.miembro.seudonimo
    if (!coche.congelada) return nombre
    val segundos = (coche.edadMs / MS_SEGUNDO).toInt()
    val hace =
        if (segundos < SEGUNDOS_MINUTO * 2) {
            recursos.getString(R.string.sesion_hace_s, segundos)
        } else {
            recursos.getString(R.string.sesion_hace_min, segundos / SEGUNDOS_MINUTO)
        }
    return recursos.getString(R.string.sesion_coche_etiqueta, nombre, hace)
}

/** Nombre de la imagen del coche del [color] (ARGB) registrada en el estilo. */
internal fun nombreImagenCoche(color: Int): String = PREFIJO_IMAGEN + Integer.toHexString(color)

/**
 * Los otros coches de la sesión: una flecha de coche (la doble punta de la flecha WRC propia, con su contorno carbón)
 * del color de cada miembro, girada según su rumbo en el mapa, con su nombre debajo y atenuada al 50 % si la posición
 * es estimada. Se desliza suavemente de una posición a la siguiente. Una `SymbolLayer` por mapa, instalada justo antes
 * de la ubicación (por debajo del coche propio y del bocadillo). Sin sesión la fuente queda vacía. Una instancia por
 * mapa: recuerda lo dibujado.
 */
internal class CapaCochesGrupo {
    private val imagenes = mutableSetOf<String>()
    private var mostrados: List<CocheGrupoMapa> = emptyList()
    private var animador: ValueAnimator? = null

    fun instalar(
        estilo: Style,
        contexto: Context,
        coches: List<CocheGrupoMapa>,
    ) {
        detener()
        imagenes.clear()
        mostrados = coches
        dibujarImagenes(estilo, contexto, coches)
        estilo.addSource(GeoJsonSource(ID_FUENTE, cochesGeoJson(coches)))
        estilo.addLayer(
            SymbolLayer(ID_CAPA, ID_FUENTE).withProperties(
                PropertyFactory.iconImage(Expression.get(PROPIEDAD_IMAGEN_COCHE)),
                PropertyFactory.iconRotate(Expression.get(PROPIEDAD_RUMBO_COCHE)),
                // El rumbo es sobre el mapa: la flecha gira con él.
                PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                PropertyFactory.iconOpacity(opacidadPorEstimada()),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
                PropertyFactory.textField(Expression.get(PROPIEDAD_ETIQUETA_COCHE)),
                PropertyFactory.textFont(FUENTE_TEXTO),
                PropertyFactory.textSize(TEXTO_SP),
                PropertyFactory.textColor(COLOR_TEXTO),
                PropertyFactory.textHaloColor(COLOR_HALO),
                PropertyFactory.textHaloWidth(HALO_DP),
                PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
                PropertyFactory.textOffset(arrayOf(0f, SEPARACION_TEXTO_EM)),
                PropertyFactory.textMaxWidth(ANCHO_MAX_TEXTO_EM),
                PropertyFactory.textOpacity(opacidadPorEstimada()),
                PropertyFactory.textAllowOverlap(true),
                PropertyFactory.textIgnorePlacement(true),
            ),
        )
    }

    fun actualizar(
        estilo: Style,
        contexto: Context,
        coches: List<CocheGrupoMapa>,
    ) {
        dibujarImagenes(estilo, contexto, coches)
        val fuente = estilo.getSourceAs<GeoJsonSource>(ID_FUENTE) ?: return
        val origen = mostrados
        detenerDeslizamiento()
        if (origen.isEmpty() || origen == coches) {
            mostrados = coches
            fuente.setGeoJson(cochesGeoJson(coches))
        } else {
            animarHacia(fuente, origen, coches)
        }
    }

    /** Corta el deslizamiento en marcha (al cambiar de estilo o cerrar el mapa) sin tocar la fuente. */
    fun detener() = detenerDeslizamiento()

    private fun detenerDeslizamiento() {
        animador?.cancel()
        animador = null
    }

    private fun animarHacia(
        fuente: GeoJsonSource,
        origen: List<CocheGrupoMapa>,
        destino: List<CocheGrupoMapa>,
    ) {
        val limitador = LimitadorFotogramas(INTERVALO_MIN_FOTOGRAMA_MS)
        animador =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = DURACION_ANIMACION_COCHES_MS
                interpolator = LinearInterpolator()
                addUpdateListener { a ->
                    val ultimo = a.animatedFraction >= 1f
                    if (!limitador.admite(a.currentPlayTime, ultimo)) return@addUpdateListener
                    val actuales = interpolarCoches(origen, destino, a.animatedFraction.toDouble())
                    mostrados = actuales
                    fuente.setGeoJson(cochesGeoJson(actuales))
                }
                start()
            }
    }

    /** Dibuja una vez la flecha de cada color nuevo (y las vuelve a añadir si el estilo se recarga). */
    private fun dibujarImagenes(
        estilo: Style,
        contexto: Context,
        coches: List<CocheGrupoMapa>,
    ) {
        coches.map { it.color }.distinct().forEach { color ->
            val nombre = nombreImagenCoche(color)
            if (imagenes.add(nombre)) estilo.addImage(nombre, flechaDeCoche(contexto, color))
        }
    }

    private fun opacidadPorEstimada(): Expression =
        Expression.switchCase(
            Expression.toBool(Expression.get(PROPIEDAD_ESTIMADA_COCHE)),
            Expression.literal(OPACIDAD_COCHE_ESTIMADO),
            Expression.literal(1f),
        )
}

/**
 * Los coches como puntos con su imagen (la de su color), rumbo, etiqueta y si es estimado; sin coches, ninguno. Los
 * puntos van en el orden recibido.
 */
internal fun cochesGeoJson(coches: List<CocheGrupoMapa>): FeatureCollection =
    FeatureCollection.fromFeatures(
        coches.map { coche ->
            Feature.fromGeometry(Point.fromLngLat(coche.posicion.lon, coche.posicion.lat)).also { f ->
                f.addStringProperty(PROPIEDAD_IMAGEN_COCHE, nombreImagenCoche(coche.color))
                f.addNumberProperty(PROPIEDAD_RUMBO_COCHE, coche.rumboGrados)
                f.addStringProperty(PROPIEDAD_ETIQUETA_COCHE, coche.etiqueta)
                f.addBooleanProperty(PROPIEDAD_ESTIMADA_COCHE, coche.estimada)
            }
        },
    )

/**
 * Cada coche de [hasta] a la [fraccion] (0..1) del deslizamiento desde su posición en [desde] (mismo autor):
 * coordenadas en línea recta y rumbo por el camino corto del círculo. Un coche nuevo, o que salta más de
 * [SALTO_MAXIMO_COCHES_M], aparece ya en su destino. Nombre, color y atenuado son siempre los del destino.
 */
internal fun interpolarCoches(
    desde: List<CocheGrupoMapa>,
    hasta: List<CocheGrupoMapa>,
    fraccion: Double,
): List<CocheGrupoMapa> {
    val f = fraccion.coerceIn(0.0, 1.0)
    val anteriores = desde.associateBy { it.autor }
    return hasta.map { destino ->
        val origen = anteriores[destino.autor]
        if (origen == null || origen.posicion.distanciaA(destino.posicion) > SALTO_MAXIMO_COCHES_M) {
            destino
        } else {
            val giro = ((destino.rumboGrados - origen.rumboGrados + 540f) % 360f) - 180f
            destino.copy(
                posicion =
                    PuntoGeo(
                        origen.posicion.lat + (destino.posicion.lat - origen.posicion.lat) * f,
                        origen.posicion.lon + (destino.posicion.lon - origen.posicion.lon) * f,
                    ),
                rumboGrados = (((origen.rumboGrados + giro * f) % 360.0 + 360.0) % 360.0).toFloat(),
            )
        }
    }
}

/**
 * La flecha de coche de [color]: la silueta de dos puntas de la flecha WRC propia (contorno carbón, punta delantera
 * algo más clara y la trasera en el color pleno), apuntando hacia arriba (norte, rumbo 0).
 */
private fun flechaDeCoche(
    contexto: Context,
    color: Int,
): Bitmap {
    val densidad = contexto.resources.displayMetrics.density
    val lado = (LADO_FLECHA_DP * densidad).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
    val lienzo = Canvas(bitmap)
    val escala = lado / LADO_VIEWPORT
    val delantera = punta(0f, escala)
    val trasera = punta(DESPLAZAMIENTO_SEGUNDA_PUNTA, escala)
    val contorno =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL_AND_STROKE
            strokeWidth = GROSOR_CONTORNO * escala
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            this.color = COLOR_CONTORNO
        }
    lienzo.drawPath(delantera, contorno)
    lienzo.drawPath(trasera, contorno)
    val relleno = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    relleno.color = color
    lienzo.drawPath(trasera, relleno)
    relleno.color = ColorUtils.blendARGB(color, Color.WHITE, ACLARADO_PUNTA_DELANTERA)
    lienzo.drawPath(delantera, relleno)
    return bitmap
}

/** Una punta de flecha (la del vector `ic_posicion_flecha_wrc`) bajada [bajada] unidades del viewport de 48. */
private fun punta(
    bajada: Float,
    escala: Float,
): Path =
    Path().apply {
        moveTo(24f * escala, (2f + bajada) * escala)
        lineTo(43f * escala, (27f + bajada) * escala)
        lineTo(34f * escala, (27f + bajada) * escala)
        lineTo(24f * escala, (14f + bajada) * escala)
        lineTo(14f * escala, (27f + bajada) * escala)
        lineTo(5f * escala, (27f + bajada) * escala)
        close()
    }
