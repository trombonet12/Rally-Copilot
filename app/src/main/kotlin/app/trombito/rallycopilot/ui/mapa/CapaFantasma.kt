package app.trombito.rallycopilot.ui.mapa

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import app.trombito.rallycopilot.domain.ajustes.IconoPosicion
import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.PosicionFantasma
import app.trombito.rallycopilot.ui.comun.recurso
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

private const val ID_FUENTE = "fantasma-fuente"
private const val ID_CAPA = "fantasma-capa"
private const val ID_IMAGEN_RECORD = "fantasma-icono-record"
private const val ID_IMAGEN_MEDIA = "fantasma-icono-media"
internal const val PROPIEDAD_RUMBO_FANTASMA = "rumbo"

/** Propiedad de cada punto con su tipo ([VALOR_TIPO_RECORD] o [VALOR_TIPO_MEDIA]): elige el icono de la capa. */
internal const val PROPIEDAD_TIPO_FANTASMA = "tipo"

/** Orden de dibujo de cada punto: el de mayor valor queda encima (el récord sobre la media). */
internal const val PROPIEDAD_ORDEN_FANTASMA = "orden"
internal const val VALOR_TIPO_RECORD = "record"
internal const val VALOR_TIPO_MEDIA = "media"
private const val LADO_ICONO_DP = 40

/** Opacidad del coche fantasma: algo translúcido (se lee el mapa) pero visible en mapa claro, oscuro y satélite. */
internal const val OPACIDAD_FANTASMA = 0.75f

/** Relleno dorado de la silueta del RÉCORD (sin opacidad; la capa lo pinta al [OPACIDAD_FANTASMA]). */
private const val COLOR_FANTASMA_RECORD = 0xFFE8B730.toInt()

/** Relleno gris azulado de la silueta de la MEDIA: se distingue del dorado y se lee en mapa claro y oscuro. */
private const val COLOR_FANTASMA_MEDIA = 0xFF8FA6C4.toInt()

/** Contorno carbón: da contraste sobre el mapa claro y el satélite. */
private const val COLOR_CONTORNO_FANTASMA = 0xFF1A1B1F.toInt()

/** Halo claro exterior, fino: separa el contorno carbón del mapa oscuro. */
private const val COLOR_HALO_FANTASMA = 0xFFF1F3F6.toInt()

private const val GROSOR_CONTORNO_DP = 2f
private const val GROSOR_HALO_DP = 1f
private const val DIRECCIONES_CONTORNO = 16

/**
 * Coches fantasma: dónde iban a este mismo instante del tramo el RÉCORD (silueta dorada) y la MEDIA (gris azulada). Un
 * punto por fantasma en una sola `SymbolLayer` con la silueta del icono de posición elegido (con contorno carbón y halo
 * claro al 75 %), girada con el rumbo de la traza; el icono se elige por la propiedad `tipo` de cada punto y el récord
 * se dibuja encima de la media (`symbol-sort-key`).
 * Se instala justo antes de activar la ubicación, así queda por debajo del coche real. Sin fantasmas (sin tramo vivo o
 * sin mejor pasada) la fuente queda vacía y no se ve nada. Una instancia por mapa: recuerda el icono dibujado.
 */
internal class CapaFantasma {
    private var iconoDibujado: IconoPosicion? = null

    /** Dónde están pintados ahora (a mitad de una animación, las posiciones intermedias). */
    private var mostrados: List<FantasmaEnCurso> = emptyList()
    private var animador: ValueAnimator? = null

    fun instalar(
        estilo: Style,
        contexto: Context,
        icono: IconoPosicion,
        fantasmas: List<FantasmaEnCurso>,
    ) {
        iconoDibujado = null
        detener()
        mostrados = fantasmas
        estilo.addSource(GeoJsonSource(ID_FUENTE, fantasmasGeoJson(fantasmas)))
        estilo.addLayer(
            SymbolLayer(ID_CAPA, ID_FUENTE).withProperties(
                PropertyFactory.iconImage(
                    Expression.match(
                        Expression.get(PROPIEDAD_TIPO_FANTASMA),
                        Expression.literal(ID_IMAGEN_MEDIA),
                        Expression.stop(VALOR_TIPO_RECORD, ID_IMAGEN_RECORD),
                    ),
                ),
                PropertyFactory.symbolSortKey(Expression.get(PROPIEDAD_ORDEN_FANTASMA)),
                PropertyFactory.iconRotate(Expression.get(PROPIEDAD_RUMBO_FANTASMA)),
                PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                PropertyFactory.iconOpacity(OPACIDAD_FANTASMA),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
            ),
        )
        dibujarIcono(estilo, contexto, icono)
    }

    fun actualizar(
        estilo: Style,
        contexto: Context,
        icono: IconoPosicion,
        fantasmas: List<FantasmaEnCurso>,
    ) {
        dibujarIcono(estilo, contexto, icono)
        val fuente = estilo.getSourceAs<GeoJsonSource>(ID_FUENTE) ?: return
        val origen = mostrados
        detener()
        if (!puedeAnimarFantasmas(origen, fantasmas)) {
            // Primer punto, fin de un fantasma, cambio de tipos o salto grande: se colocan de golpe.
            mostrados = fantasmas
            fuente.setGeoJson(fantasmasGeoJson(fantasmas))
        } else if (origen != fantasmas) {
            animarHacia(fuente, origen, fantasmas)
        }
    }

    /** Corta la animación en marcha (al cambiar de estilo o cerrar el mapa) sin tocar la fuente. */
    fun detener() {
        animador?.cancel()
        animador = null
    }

    /** Desliza los fantasmas de [origen] a [destino] en [DURACION_ANIMACION_MS] cambiando solo su fuente GeoJSON. */
    private fun animarHacia(
        fuente: GeoJsonSource,
        origen: List<FantasmaEnCurso>,
        destino: List<FantasmaEnCurso>,
    ) {
        val limitador = LimitadorFotogramas(INTERVALO_MIN_FOTOGRAMA_MS)
        animador =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = DURACION_ANIMACION_MS
                interpolator = LinearInterpolator()
                addUpdateListener { a ->
                    // setGeoJson serializa y re-tesela: solo se envía a ~15 fps (y siempre el último fotograma).
                    val ultimo = a.animatedFraction >= 1f
                    if (!limitador.admite(a.currentPlayTime, ultimo)) return@addUpdateListener
                    val actuales = interpolarFantasmas(origen, destino, a.animatedFraction.toDouble())
                    mostrados = actuales
                    fuente.setGeoJson(fantasmasGeoJson(actuales))
                }
                start()
            }
    }

    /** Las siluetas se vuelven a dibujar solo si cambia el icono de posición. */
    private fun dibujarIcono(
        estilo: Style,
        contexto: Context,
        icono: IconoPosicion,
    ) {
        if (icono == iconoDibujado) return
        iconoDibujado = icono
        estilo.addImage(ID_IMAGEN_RECORD, siluetaDe(contexto, icono, COLOR_FANTASMA_RECORD))
        estilo.addImage(ID_IMAGEN_MEDIA, siluetaDe(contexto, icono, COLOR_FANTASMA_MEDIA))
    }
}

/** Separación mínima entre dos envíos a la fuente durante el deslizamiento: ~15 fps (66 ms). */
internal const val INTERVALO_MIN_FOTOGRAMA_MS = 66L

/**
 * Deja pasar un fotograma como mucho cada [intervaloMs] (por el reloj de la animación, no por el de pared). El primero
 * y el [ultimo] pasan siempre, para empezar y terminar exactos.
 */
internal class LimitadorFotogramas(
    private val intervaloMs: Long,
) {
    private var anteriorMs: Long? = null

    fun admite(
        ahoraMs: Long,
        ultimo: Boolean = false,
    ): Boolean {
        val anterior = anteriorMs
        if (!ultimo && anterior != null && ahoraMs - anterior < intervaloMs) return false
        anteriorMs = ahoraMs
        return true
    }
}

/** Lo que dura el deslizamiento entre dos posiciones: el intervalo del cronómetro (1 Hz), para que sea continuo. */
internal const val DURACION_ANIMACION_MS = 1_000L

/** Más allá de esta distancia entre dos posiciones (un salto, no un avance) el fantasma se coloca sin animar. */
internal const val SALTO_MAXIMO_ANIMADO_M = 200.0

/** Si [hasta] se alcanza deslizando desde [desde]: un avance normal, no un salto de más de [SALTO_MAXIMO_ANIMADO_M]. */
internal fun debeAnimarFantasma(
    desde: PosicionFantasma,
    hasta: PosicionFantasma,
): Boolean = desde.punto.distanciaA(hasta.punto) <= SALTO_MAXIMO_ANIMADO_M

/**
 * Si se puede deslizar de [desde] a [hasta]: hay los mismos fantasmas (mismo tipo y orden) y ninguno da un salto. Sin
 * fantasmas de partida o con otros tipos, se colocan de golpe.
 */
internal fun puedeAnimarFantasmas(
    desde: List<FantasmaEnCurso>,
    hasta: List<FantasmaEnCurso>,
): Boolean =
    desde.isNotEmpty() &&
        desde.size == hasta.size &&
        desde.zip(hasta).all { (a, b) -> a.tipo == b.tipo && debeAnimarFantasma(a.posicion, b.posicion) }

/** Cada fantasma de [desde] interpolado hacia el de [hasta] del mismo tipo y orden (ver [interpolarFantasma]). */
internal fun interpolarFantasmas(
    desde: List<FantasmaEnCurso>,
    hasta: List<FantasmaEnCurso>,
    fraccion: Double,
): List<FantasmaEnCurso> =
    desde.zip(hasta).map { (a, b) -> FantasmaEnCurso(b.tipo, interpolarFantasma(a.posicion, b.posicion, fraccion)) }

/**
 * Posición a la [fraccion] (0 = [desde], 1 = [hasta]; se acota a 0..1) del deslizamiento: coordenadas y distancia en
 * línea recta (el tramo es de metros) y rumbo por el camino corto del círculo (350° → 10° pasa por 0°, no por 180°).
 */
internal fun interpolarFantasma(
    desde: PosicionFantasma,
    hasta: PosicionFantasma,
    fraccion: Double,
): PosicionFantasma {
    val f = fraccion.coerceIn(0.0, 1.0)
    val giro = ((hasta.rumboGrados - desde.rumboGrados + 540.0) % 360.0) - 180.0
    return PosicionFantasma(
        punto =
            PuntoGeo(
                desde.punto.lat + (hasta.punto.lat - desde.punto.lat) * f,
                desde.punto.lon + (hasta.punto.lon - desde.punto.lon) * f,
            ),
        rumboGrados = ((desde.rumboGrados + giro * f) % 360.0 + 360.0) % 360.0,
        distanciaM = desde.distanciaM + (hasta.distanciaM - desde.distanciaM) * f,
    )
}

/**
 * Los fantasmas como puntos con su rumbo (grados desde el norte), su tipo y su orden de dibujo (el récord encima de la
 * media); sin fantasmas, ninguno.
 */
internal fun fantasmasGeoJson(fantasmas: List<FantasmaEnCurso>): FeatureCollection =
    FeatureCollection.fromFeatures(
        fantasmas.map { fantasma ->
            val posicion = fantasma.posicion
            val record = fantasma.tipo == TipoFantasma.RECORD
            Feature.fromGeometry(Point.fromLngLat(posicion.punto.lon, posicion.punto.lat)).also { f ->
                f.addNumberProperty(PROPIEDAD_RUMBO_FANTASMA, posicion.rumboGrados)
                f.addStringProperty(PROPIEDAD_TIPO_FANTASMA, if (record) VALOR_TIPO_RECORD else VALOR_TIPO_MEDIA)
                f.addNumberProperty(PROPIEDAD_ORDEN_FANTASMA, if (record) 1 else 0)
            }
        },
    )

/**
 * Dibuja el icono de posición como silueta de [relleno] con contorno carbón de [GROSOR_CONTORNO_DP] y un halo claro
 * fino fuera (el icono apunta hacia arriba: rumbo 0 = norte). El contorno y el halo se obtienen repitiendo el icono
 * tintado desplazado en un círculo; el bitmap lleva margen para que no se recorten.
 */
private fun siluetaDe(
    contexto: Context,
    icono: IconoPosicion,
    relleno: Int,
): Bitmap {
    val densidad = contexto.resources.displayMetrics.density
    val lado = (LADO_ICONO_DP * densidad).toInt().coerceAtLeast(1)
    val contorno = GROSOR_CONTORNO_DP * densidad
    val halo = GROSOR_HALO_DP * densidad
    val margen = ceil(contorno + halo).toInt() + 1
    val bitmap = Bitmap.createBitmap(lado + 2 * margen, lado + 2 * margen, Bitmap.Config.ARGB_8888)
    val lienzo = Canvas(bitmap)
    ContextCompat.getDrawable(contexto, icono.recurso())?.mutate()?.let { dibujo ->
        dibujo.setBounds(margen, margen, margen + lado, margen + lado)
        repetirDesplazado(lienzo, dibujo, COLOR_HALO_FANTASMA, contorno + halo)
        repetirDesplazado(lienzo, dibujo, COLOR_CONTORNO_FANTASMA, contorno)
        dibujo.setTint(relleno)
        dibujo.draw(lienzo)
    }
    return bitmap
}

/** Pinta [dibujo] teñido de [color] desplazado [radio] px en [DIRECCIONES_CONTORNO] direcciones (engorda el icono). */
private fun repetirDesplazado(
    lienzo: Canvas,
    dibujo: Drawable,
    color: Int,
    radio: Float,
) {
    dibujo.setTint(color)
    for (i in 0 until DIRECCIONES_CONTORNO) {
        val angulo = 2.0 * PI * i / DIRECCIONES_CONTORNO
        lienzo.save()
        lienzo.translate((radio * cos(angulo)).toFloat(), (radio * sin(angulo)).toFloat())
        dibujo.draw(lienzo)
        lienzo.restore()
    }
}
