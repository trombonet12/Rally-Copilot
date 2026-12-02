package app.trombito.rallycopilot.ui.mapa

import android.animation.ValueAnimator
import android.content.Context
import android.os.SystemClock
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.LinearInterpolator
import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.PosicionFantasma
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val ID_FUENTE = "fantasma-fuente"
private const val ID_CAPA = "fantasma-capa"
private const val ID_CAPA_CHARLA = "fantasma-charla-capa"
private const val ID_IMAGEN_RECORD = "fantasma-icono-record"
private const val ID_IMAGEN_MEDIA = "fantasma-icono-media"
private const val PREFIJO_IMAGEN_AMIGO = "fantasma-icono-amigo-"
internal const val PROPIEDAD_RUMBO_FANTASMA = "rumbo"

/** Propiedad de cada punto con su tipo ([VALOR_TIPO_RECORD], [VALOR_TIPO_MEDIA] o [VALOR_TIPO_AMIGO]). */
internal const val PROPIEDAD_TIPO_FANTASMA = "tipo"

/** Propiedad de cada punto con el nombre de su imagen en el estilo: elige el icono de la capa. */
internal const val PROPIEDAD_ICONO_FANTASMA = "icono"

/** Propiedad con el nombre corto del amigo, que se escribe bajo su mini Trombito (solo en los de tipo amigo). */
internal const val PROPIEDAD_NOMBRE_FANTASMA = "nombre"

/** Orden de dibujo de cada punto: el de mayor valor queda encima (el amigo sobre el récord y este sobre la media). */
internal const val PROPIEDAD_ORDEN_FANTASMA = "orden"

/** Propiedad con el nombre de la imagen del bocadillo del fantasma (solo si está hablando). */
internal const val PROPIEDAD_CHARLA_FANTASMA = "charla"
internal const val VALOR_TIPO_RECORD = "record"
internal const val VALOR_TIPO_MEDIA = "media"
internal const val VALOR_TIPO_AMIGO = "amigo"

/** Opacidad de los fantasmas: algo translúcidos (se lee el mapa) pero visibles en mapa claro, oscuro y satélite. */
internal const val OPACIDAD_FANTASMA = 0.75f

/** Lo que sube el bocadillo sobre el punto del fantasma: media altura del mini Trombito (~28 dp) y un respiro. */
private const val SUBIDA_CHARLA_DP = 16f

/** Balanceo del mini Trombito: ± esta amplitud (grados) a 1 Hz, repintando como mucho cada [INTERVALO_BALANCEO_MS]. */
internal const val AMPLITUD_BALANCEO_GRADOS = 4f
private const val MEDIO_PERIODO_BALANCEO_MS = 500L
internal const val INTERVALO_BALANCEO_MS = 66L

/** Nombre del amigo bajo su mini Trombito: mismo estilo que el de los coches del grupo. */
private const val COLOR_TEXTO_AMIGO = "#F2EDE0"
private const val COLOR_HALO_AMIGO = "#0E0F12"
private const val HALO_AMIGO_DP = 2.5f
private const val TEXTO_AMIGO_SP = 12f
private const val SEPARACION_TEXTO_AMIGO_EM = 1.5f
private val FUENTE_TEXTO_AMIGO = arrayOf("Noto Sans Medium")

/**
 * Fantasmas: dónde iban a este mismo instante del tramo el RÉCORD (mini Trombito dorado) y la MEDIA (mini Trombito gris
 * azulado) y, en la celda de la rejilla en curso, un AMIGO (mini Trombito del color de su miembro con su nombre corto
 * debajo). Un punto por fantasma en una `SymbolLayer` con la mascota (con contorno carbón y halo claro, al 75 %),
 * siempre de pie y con un leve balanceo; el icono se elige por la propiedad `icono` y el amigo se dibuja sobre el
 * récord y este sobre la media (`symbol-sort-key`). Cuando un fantasma «habla» (ver [CharlaEnMapa]) su punto lleva
 * además el nombre de la imagen de su bocadillo, que dibuja otra capa justo encima, anclada al punto: se desliza con él.
 * Se instala justo antes de activar la ubicación, así queda por debajo del coche real. Sin fantasmas (sin tramo vivo o
 * sin mejor pasada) la fuente queda vacía y no se ve nada. Una instancia por mapa: recuerda lo dibujado.
 */
internal class CapaFantasma {
    private var imagenesDibujadas = false
    private val imagenesAmigo = mutableSetOf<String>()

    /** Dónde están pintados ahora (a mitad de una animación, las posiciones intermedias). */
    private var mostrados: List<FantasmaEnCurso> = emptyList()
    private var charlaVigente: CharlaEnMapa? = null
    private var imagenCharla: String? = null
    private var capaIconos: SymbolLayer? = null
    private var animador: ValueAnimator? = null
    private var balanceo: ValueAnimator? = null

    fun instalar(
        estilo: Style,
        contexto: Context,
        fantasmas: List<FantasmaEnCurso>,
        charla: CharlaEnMapa?,
    ) {
        detener()
        imagenesDibujadas = false
        imagenesAmigo.clear()
        imagenCharla = null
        mostrados = fantasmas
        charlaVigente = charla
        dibujarImagenes(estilo, contexto, fantasmas)
        ponerImagenCharla(estilo, contexto, charla)
        estilo.addSource(GeoJsonSource(ID_FUENTE, fantasmasGeoJson(fantasmas, charla)))
        val iconos =
            SymbolLayer(ID_CAPA, ID_FUENTE)
                .withProperties(
                    PropertyFactory.iconImage(Expression.get(PROPIEDAD_ICONO_FANTASMA)),
                    PropertyFactory.symbolSortKey(Expression.get(PROPIEDAD_ORDEN_FANTASMA)),
                    PropertyFactory.iconRotate(0f),
                    // Siempre de pie respecto a la pantalla, aunque el mapa gire o se incline.
                    PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_VIEWPORT),
                    PropertyFactory.iconOpacity(OPACIDAD_FANTASMA),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    // El nombre corto del amigo bajo su mini Trombito; los demás no llevan la propiedad y no escriben.
                    PropertyFactory.textField(Expression.get(PROPIEDAD_NOMBRE_FANTASMA)),
                    PropertyFactory.textFont(FUENTE_TEXTO_AMIGO),
                    PropertyFactory.textSize(TEXTO_AMIGO_SP),
                    PropertyFactory.textColor(COLOR_TEXTO_AMIGO),
                    PropertyFactory.textHaloColor(COLOR_HALO_AMIGO),
                    PropertyFactory.textHaloWidth(HALO_AMIGO_DP),
                    PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
                    PropertyFactory.textOffset(arrayOf(0f, SEPARACION_TEXTO_AMIGO_EM)),
                    PropertyFactory.textAllowOverlap(true),
                    PropertyFactory.textIgnorePlacement(true),
                ).withFilter(Expression.has(PROPIEDAD_TIPO_FANTASMA))
        capaIconos = iconos
        estilo.addLayer(iconos)
        estilo.addLayer(
            SymbolLayer(ID_CAPA_CHARLA, ID_FUENTE)
                .withProperties(
                    PropertyFactory.iconImage(Expression.get(PROPIEDAD_CHARLA_FANTASMA)),
                    PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                    PropertyFactory.iconOffset(arrayOf(0f, -SUBIDA_CHARLA_DP)),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                ).withFilter(Expression.has(PROPIEDAD_CHARLA_FANTASMA)),
        )
        gestionarBalanceo(fantasmas.isNotEmpty())
    }

    fun actualizar(
        estilo: Style,
        contexto: Context,
        fantasmas: List<FantasmaEnCurso>,
        charla: CharlaEnMapa?,
    ) {
        dibujarImagenes(estilo, contexto, fantasmas)
        val fuente = estilo.getSourceAs<GeoJsonSource>(ID_FUENTE) ?: return
        val origen = mostrados
        val imagenAnterior = imagenCharla
        val cambioCharla = charla != charlaVigente
        detenerDeslizamiento()
        ponerImagenCharla(estilo, contexto, charla)
        charlaVigente = charla
        if (!puedeAnimarFantasmas(origen, fantasmas)) {
            // Primer punto, fin de un fantasma, cambio de tipos o salto grande: se colocan de golpe.
            mostrados = fantasmas
            fuente.setGeoJson(fantasmasGeoJson(fantasmas, charla))
        } else if (origen != fantasmas) {
            animarHacia(fuente, origen, fantasmas)
        } else if (cambioCharla) {
            fuente.setGeoJson(fantasmasGeoJson(fantasmas, charla))
        }
        if (imagenAnterior != null && imagenAnterior != imagenCharla) estilo.removeImage(imagenAnterior)
        gestionarBalanceo(fantasmas.isNotEmpty())
    }

    /** Corta las animaciones en marcha (al cambiar de estilo o cerrar el mapa) sin tocar la fuente. */
    fun detener() {
        detenerDeslizamiento()
        balanceo?.cancel()
        balanceo = null
    }

    private fun detenerDeslizamiento() {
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
                    fuente.setGeoJson(fantasmasGeoJson(actuales, charlaVigente))
                }
                start()
            }
    }

    /**
     * Mientras haya fantasmas, los mini Trombitos se balancean ± [AMPLITUD_BALANCEO_GRADOS] grados a 1 Hz. Solo cambia
     * una propiedad de la capa (sin tocar la fuente): es barato. Sin fantasmas se para.
     */
    private fun gestionarBalanceo(hay: Boolean) {
        val capa = capaIconos
        if (!hay || capa == null) {
            balanceo?.cancel()
            balanceo = null
            return
        }
        if (balanceo != null) return
        val limitador = LimitadorFotogramas(INTERVALO_BALANCEO_MS)
        balanceo =
            ValueAnimator.ofFloat(-AMPLITUD_BALANCEO_GRADOS, AMPLITUD_BALANCEO_GRADOS).apply {
                duration = MEDIO_PERIODO_BALANCEO_MS
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                interpolator = AccelerateDecelerateInterpolator()
                addUpdateListener { a ->
                    if (limitador.admite(SystemClock.uptimeMillis())) {
                        capa.setProperties(PropertyFactory.iconRotate(a.animatedValue as Float))
                    }
                }
                start()
            }
    }

    /**
     * Los mini Trombitos del récord y la media se dibujan una vez por estilo (y se vuelven a añadir si el estilo se
     * recarga); el de cada amigo, la primera vez que aparece con su color.
     */
    private fun dibujarImagenes(
        estilo: Style,
        contexto: Context,
        fantasmas: List<FantasmaEnCurso>,
    ) {
        if (!imagenesDibujadas) {
            imagenesDibujadas = true
            estilo.addImage(ID_IMAGEN_RECORD, trombitoFantasma(contexto, TipoFantasma.RECORD))
            estilo.addImage(ID_IMAGEN_MEDIA, trombitoFantasma(contexto, TipoFantasma.MEDIA))
        }
        fantasmas.filter { it.tipo == TipoFantasma.AMIGO }.forEach { amigo ->
            val nombre = nombreImagenFantasma(amigo)
            if (imagenesAmigo.add(nombre)) {
                estilo.addImage(nombre, trombitoFantasma(contexto, TipoFantasma.AMIGO, amigo.amigo?.color))
            }
        }
    }

    /** Añade la imagen del bocadillo si es nueva; la anterior se retira al terminar de actualizar la fuente. */
    private fun ponerImagenCharla(
        estilo: Style,
        contexto: Context,
        charla: CharlaEnMapa?,
    ) {
        val nombre = charla?.let(::nombreImagenCharla)
        if (charla != null && nombre != null && nombre != imagenCharla) {
            estilo.addImage(nombre, imagenCharla(contexto, charla))
        }
        imagenCharla = nombre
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
        desde.zip(hasta).all { (a, b) ->
            a.tipo == b.tipo && a.amigo?.autor == b.amigo?.autor && debeAnimarFantasma(a.posicion, b.posicion)
        }

/** Cada fantasma de [desde] interpolado hacia el de [hasta] del mismo tipo y orden (ver [interpolarFantasma]). */
internal fun interpolarFantasmas(
    desde: List<FantasmaEnCurso>,
    hasta: List<FantasmaEnCurso>,
    fraccion: Double,
): List<FantasmaEnCurso> =
    desde.zip(hasta).map { (a, b) -> b.copy(posicion = interpolarFantasma(a.posicion, b.posicion, fraccion)) }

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

/** Nombre de la imagen de un fantasma en el estilo: una por tipo y, en los amigos, una por color. */
internal fun nombreImagenFantasma(fantasma: FantasmaEnCurso): String =
    when (fantasma.tipo) {
        TipoFantasma.RECORD -> ID_IMAGEN_RECORD
        TipoFantasma.MEDIA -> ID_IMAGEN_MEDIA
        TipoFantasma.AMIGO -> PREFIJO_IMAGEN_AMIGO + Integer.toHexString(fantasma.amigo?.color ?: 0)
    }

private fun valorTipo(tipo: TipoFantasma): String =
    when (tipo) {
        TipoFantasma.RECORD -> VALOR_TIPO_RECORD
        TipoFantasma.MEDIA -> VALOR_TIPO_MEDIA
        TipoFantasma.AMIGO -> VALOR_TIPO_AMIGO
    }

private fun ordenDeDibujo(tipo: TipoFantasma): Int =
    when (tipo) {
        TipoFantasma.MEDIA -> 0
        TipoFantasma.RECORD -> 1
        TipoFantasma.AMIGO -> 2
    }

/**
 * Los fantasmas como puntos con su rumbo (grados desde el norte), su tipo, su imagen y su orden de dibujo (el amigo
 * encima del récord y este encima de la media); el amigo lleva además su nombre corto. Sin fantasmas, ninguno. Con una
 * [charla], el punto de ese fantasma lleva el nombre de la imagen de su bocadillo; si el fantasma no está (la meta, o
 * aún no salió) pero se conoce su ancla, un punto aparte lleva solo el bocadillo.
 */
internal fun fantasmasGeoJson(
    fantasmas: List<FantasmaEnCurso>,
    charla: CharlaEnMapa? = null,
): FeatureCollection {
    val nombreCharla = charla?.let(::nombreImagenCharla)
    val tipoCharla = charla?.tipo
    val puntos =
        fantasmas.map { fantasma ->
            val posicion = fantasma.posicion
            Feature.fromGeometry(Point.fromLngLat(posicion.punto.lon, posicion.punto.lat)).also { f ->
                f.addNumberProperty(PROPIEDAD_RUMBO_FANTASMA, posicion.rumboGrados)
                f.addStringProperty(PROPIEDAD_TIPO_FANTASMA, valorTipo(fantasma.tipo))
                f.addStringProperty(PROPIEDAD_ICONO_FANTASMA, nombreImagenFantasma(fantasma))
                f.addNumberProperty(PROPIEDAD_ORDEN_FANTASMA, ordenDeDibujo(fantasma.tipo))
                fantasma.amigo?.let { f.addStringProperty(PROPIEDAD_NOMBRE_FANTASMA, it.nombre) }
                if (nombreCharla != null && tipoCharla == fantasma.tipo) {
                    f.addStringProperty(PROPIEDAD_CHARLA_FANTASMA, nombreCharla)
                }
            }
        }
    val ancla = charla?.ancla
    val sinFantasma = charla != null && fantasmas.none { it.tipo == charla.tipo }
    val suelto =
        if (nombreCharla != null && ancla != null && sinFantasma) {
            listOf(
                Feature.fromGeometry(Point.fromLngLat(ancla.lon, ancla.lat)).also {
                    it.addStringProperty(PROPIEDAD_CHARLA_FANTASMA, nombreCharla)
                },
            )
        } else {
            emptyList()
        }
    return FeatureCollection.fromFeatures(puntos + suelto)
}
