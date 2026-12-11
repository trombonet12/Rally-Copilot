package app.trombito.rallycopilot.ui.mapa

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Resources
import android.os.SystemClock
import android.view.animation.LinearInterpolator
import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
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
private const val ID_CAPA_ROTULO = "fantasma-rotulo-capa"
private const val ID_CAPA_CHARLA = "fantasma-charla-capa"
private const val ID_CAPA_CHARLA_AMIGO = "fantasma-charla-amigo-capa"
private const val ID_CAPA_CHARLA_SUELTA = "fantasma-charla-suelta-capa"
private const val ID_IMAGEN_RECORD = "fantasma-icono-record"
private const val ID_IMAGEN_MEDIA = "fantasma-icono-media"
private const val PREFIJO_IMAGEN_AMIGO = "fantasma-icono-amigo-"
internal const val PROPIEDAD_RUMBO_FANTASMA = PROPIEDAD_RUMBO_MARCADOR

/** Propiedad de cada punto con su tipo ([VALOR_TIPO_RECORD], [VALOR_TIPO_MEDIA] o [VALOR_TIPO_AMIGO]). */
internal const val PROPIEDAD_TIPO_FANTASMA = "tipo"

/** Propiedad de cada punto con el nombre de su imagen en el estilo: elige el icono de la capa. */
internal const val PROPIEDAD_ICONO_FANTASMA = PROPIEDAD_IMAGEN_MARCADOR

/** Propiedad con el nombre corto del amigo (solo en los de tipo amigo); el rótulo lo escribe sobre la flecha. */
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

/**
 * Lo que sube el bocadillo sobre el punto del fantasma: por encima del rótulo (una línea el récord y la media, dos el
 * amigo con su nombre). Un bocadillo sin fantasma (la meta) se queda cerca del ancla.
 */
private const val SUBIDA_CHARLA_DP = 46f
private const val SUBIDA_CHARLA_AMIGO_DP = 62f
private const val SUBIDA_CHARLA_SUELTA_DP = 8f

/**
 * Fantasmas: dónde iban a este mismo instante del tramo el RÉCORD (flecha dorada con una «R»), la MEDIA (flecha gris
 * azulada con una «M») y, en la celda de la rejilla en curso, un AMIGO (flecha del color de su miembro con su
 * inicial). Son la misma flecha que la de los coches del grupo (ver [flechaMarcador]), girada según su rumbo y al
 * 75 %; el icono se elige por la propiedad `icono` y el amigo se dibuja sobre el récord y este sobre la media
 * (`symbol-sort-key`). Un poco por encima de cada flecha, un rótulo con la velocidad (derivada de su pasada), la
 * distancia al jugador y, solo en el amigo, su nombre. Cuando un fantasma «habla» (ver [CharlaEnMapa]) su punto lleva
 * además el nombre de la imagen de su bocadillo, que dibuja otra capa encima del rótulo, anclada al punto: se desliza
 * con él. Se instala justo antes de activar la ubicación, así queda por debajo del coche real. Sin fantasmas (sin
 * tramo vivo o sin mejor pasada) la fuente queda vacía y no se ve nada. Una instancia por mapa: recuerda lo dibujado.
 *
 * El [reloj] (milisegundos monótonos) sirve para estimar la velocidad entre dos actualizaciones. Al tocar una flecha,
 * ver [IDS_CAPAS_MARCADORES_TOCABLES] y [fichaDeFeature].
 */
internal class CapaFantasma(
    private val reloj: () -> Long = SystemClock::elapsedRealtime,
) {
    private var imagenesDibujadas = false
    private val imagenesAmigo = mutableSetOf<String>()
    private val velocidades = VelocidadesFantasmas(reloj)
    private var rotulos: Map<String, RotuloMarcador> = emptyMap()
    private var vigentes: List<FantasmaEnCurso> = emptyList()

    /** Dónde están pintados ahora (a mitad de una animación, las posiciones intermedias). */
    private var mostrados: List<FantasmaEnCurso> = emptyList()
    private var charlaVigente: CharlaEnMapa? = null
    private var imagenCharla: String? = null
    private var animador: ValueAnimator? = null

    /** A dónde desliza el deslizamiento en marcha (null si no hay): un cambio solo de charla no lo reinicia. */
    private var destinoAnimacion: List<FantasmaEnCurso>? = null
    private val coro = ImagenesCoro()

    fun instalar(
        estilo: Style,
        contexto: Context,
        fantasmas: List<FantasmaEnCurso>,
        charla: CharlaEnMapa?,
        jugador: ReferenciaJugador? = null,
    ) {
        detener()
        imagenesDibujadas = false
        imagenesAmigo.clear()
        imagenCharla = null
        coro.reiniciar()
        mostrados = fantasmas
        vigentes = fantasmas
        charlaVigente = charla
        rotulos = rotulosDe(contexto, fantasmas, jugador)
        dibujarImagenes(estilo, contexto, fantasmas)
        ponerImagenCharla(estilo, contexto, charla?.principal)
        coro.poner(estilo, contexto, charla?.coro.orEmpty())
        estilo.addSource(GeoJsonSource(ID_FUENTE, fantasmasGeoJson(fantasmas, charla, rotulos)))
        val esMarcador = Expression.has(PROPIEDAD_TIPO_FANTASMA)
        val esAmigo = Expression.eq(Expression.get(PROPIEDAD_TIPO_FANTASMA), Expression.literal(VALOR_TIPO_AMIGO))
        val habla = Expression.has(PROPIEDAD_CHARLA_FANTASMA)
        val flechas =
            capaFlechas(
                id = ID_CAPA_FANTASMA,
                fuente = ID_FUENTE,
                opacidad = Expression.literal(OPACIDAD_FANTASMA),
                filtro = esMarcador,
            ).withProperties(PropertyFactory.symbolSortKey(Expression.get(PROPIEDAD_ORDEN_FANTASMA)))
        estilo.addLayer(flechas)
        val conRotulo = Expression.has(PROPIEDAD_ROTULO)
        estilo.addLayer(capaRotulos(ID_CAPA_ROTULO, ID_FUENTE, Expression.literal(1f), conRotulo))
        val delRecordOMedia = Expression.all(habla, esMarcador, Expression.not(esAmigo))
        estilo.addLayer(capaCharla(ID_CAPA_CHARLA, SUBIDA_CHARLA_DP, delRecordOMedia))
        estilo.addLayer(capaCharla(ID_CAPA_CHARLA_AMIGO, SUBIDA_CHARLA_AMIGO_DP, Expression.all(habla, esAmigo)))
        val suelta = Expression.all(habla, Expression.not(esMarcador))
        estilo.addLayer(capaCharla(ID_CAPA_CHARLA_SUELTA, SUBIDA_CHARLA_SUELTA_DP, suelta))
    }

    /**
     * Pone los [fantasmas] y la [charla] vigentes. El [jugador] da la referencia para la distancia y la diferencia de
     * cada rótulo (sin él, solo la velocidad); se lee en cada llamada, que el mapa hace con cada avance de los
     * fantasmas (1 Hz).
     */
    fun actualizar(
        estilo: Style,
        contexto: Context,
        fantasmas: List<FantasmaEnCurso>,
        charla: CharlaEnMapa?,
        jugador: ReferenciaJugador? = null,
    ) {
        dibujarImagenes(estilo, contexto, fantasmas)
        val fuente = estilo.getSourceAs<GeoJsonSource>(ID_FUENTE) ?: return
        val origen = mostrados
        val imagenAnterior = imagenCharla
        val cambioCharla = charla != charlaVigente
        // Los rótulos se rehacen con cada cambio de fantasmas o de jugador; la velocidad solo se vuelve a muestrear si
        // cambian los fantasmas (ver [VelocidadesFantasmas]).
        val nuevosRotulos = rotulosDe(contexto, fantasmas, jugador)
        val cambioRotulos = nuevosRotulos != rotulos
        rotulos = nuevosRotulos
        vigentes = fantasmas
        // Si los fantasmas son los mismos a los que ya se desliza, solo ha cambiado lo que dicen o su rótulo: el
        // deslizamiento sigue (lee la charla y los rótulos vigentes en cada fotograma) en vez de empezar otro.
        val sigueDeslizando = animador?.isRunning == true && destinoAnimacion == fantasmas
        if (!sigueDeslizando) detenerDeslizamiento()
        ponerImagenCharla(estilo, contexto, charla?.principal)
        coro.poner(estilo, contexto, charla?.coro.orEmpty())
        charlaVigente = charla
        // Con un deslizamiento hacia estos mismos fantasmas en marcha no hay nada que enviar: el siguiente fotograma
        // ya lleva lo nuevo.
        if (!sigueDeslizando) {
            when {
                !puedeAnimarFantasmas(origen, fantasmas) -> {
                    // Primer punto, fin de un fantasma, cambio de tipos o salto grande: se colocan de golpe.
                    mostrados = fantasmas
                    fuente.setGeoJson(fantasmasGeoJson(fantasmas, charla, rotulos))
                }

                origen != fantasmas -> {
                    animarHacia(fuente, origen, fantasmas)
                }

                cambioCharla || cambioRotulos -> {
                    fuente.setGeoJson(fantasmasGeoJson(fantasmas, charla, rotulos))
                }
            }
        }
        if (imagenAnterior != null && imagenAnterior != imagenCharla) estilo.removeImage(imagenAnterior)
    }

    /** La tarjeta vigente del fantasma con la [clave] (ver [claveFantasma]); null si ya no está en el mapa. */
    fun fichaDe(
        clave: String,
        recursos: Resources,
    ): FichaMarcador? {
        val fantasma = vigentes.firstOrNull { claveFantasma(it) == clave }
        val rotulo = rotulos[clave]
        val color = fantasma?.let { colorDeFantasma(it.tipo, it.amigo?.color) }
        return if (rotulo != null && color != null) fichaMarcador(recursos, rotulo, color, clave) else null
    }

    /** Corta el deslizamiento en marcha (al cambiar de estilo, parar la vista o cerrar el mapa) sin tocar la fuente. */
    fun detener() = detenerDeslizamiento()

    private fun detenerDeslizamiento() {
        animador?.cancel()
        animador = null
        destinoAnimacion = null
    }

    /** Desliza los fantasmas de [origen] a [destino] en [DURACION_ANIMACION_MS] cambiando solo su fuente GeoJSON. */
    private fun animarHacia(
        fuente: GeoJsonSource,
        origen: List<FantasmaEnCurso>,
        destino: List<FantasmaEnCurso>,
    ) {
        val limitador = LimitadorFotogramas(INTERVALO_MIN_FOTOGRAMA_MS)
        destinoAnimacion = destino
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
                    fuente.setGeoJson(fantasmasGeoJson(actuales, charlaVigente, rotulos))
                }
                start()
            }
    }

    /**
     * Las flechas del récord y la media se dibujan una vez por estilo (y se vuelven a añadir si el estilo se recarga);
     * la de cada amigo, la primera vez que aparece con su color.
     */
    private fun dibujarImagenes(
        estilo: Style,
        contexto: Context,
        fantasmas: List<FantasmaEnCurso>,
    ) {
        if (!imagenesDibujadas) {
            imagenesDibujadas = true
            estilo.addImage(ID_IMAGEN_RECORD, flechaMarcador(contexto, COLOR_FANTASMA_RECORD))
            estilo.addImage(ID_IMAGEN_MEDIA, flechaMarcador(contexto, COLOR_FANTASMA_MEDIA))
        }
        fantasmas.filter { it.tipo == TipoFantasma.AMIGO }.forEach { amigo ->
            val nombre = nombreImagenFantasma(amigo)
            if (imagenesAmigo.add(nombre)) {
                val color = colorDeFantasma(TipoFantasma.AMIGO, amigo.amigo?.color)
                estilo.addImage(nombre, flechaMarcador(contexto, color))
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

    /** El rótulo de cada fantasma (clave por [claveFantasma]), con la velocidad vigente de su pasada. */
    private fun rotulosDe(
        contexto: Context,
        fantasmas: List<FantasmaEnCurso>,
        jugador: ReferenciaJugador?,
    ): Map<String, RotuloMarcador> {
        val kmh = velocidades.de(fantasmas)
        return fantasmas.associate { fantasma ->
            val clave = claveFantasma(fantasma)
            val caos = numeroCaos(fantasma)
            clave to
                if (caos != null) {
                    rotuloDeCaos(contexto.resources, fantasma, caos, kmh[clave], jugador)
                } else {
                    rotuloDeFantasma(contexto.resources, fantasma, kmh[clave], jugador)
                }
        }
    }
}

/**
 * Las imágenes de los bocadillos del coro del caos que hay en el estilo. Las que ya no hacen falta no se quitan hasta
 * la llamada siguiente: la fuente puede seguir llevándolas en el fotograma que se está deslizando.
 */
private class ImagenesCoro {
    private val puestas = mutableSetOf<String>()
    private val sobrantes = mutableSetOf<String>()

    fun reiniciar() {
        puestas.clear()
        sobrantes.clear()
    }

    fun poner(
        estilo: Style,
        contexto: Context,
        coro: List<ParlaCaos>,
    ) {
        val necesarias = coro.associateBy(::nombreImagenParla)
        sobrantes.removeAll { it in necesarias }
        sobrantes.forEach {
            estilo.removeImage(it)
            puestas.remove(it)
        }
        sobrantes.clear()
        necesarias.forEach { (nombre, parla) ->
            if (puestas.add(nombre)) estilo.addImage(nombre, imagenCharla(contexto, parla.comoCharla()))
        }
        sobrantes += puestas.filter { it !in necesarias }
    }
}

/** Capa del bocadillo de un fantasma, anclada a su punto y subida [subidaDp] (por encima de su rótulo). */
private fun capaCharla(
    id: String,
    subidaDp: Float,
    filtro: Expression,
): SymbolLayer =
    SymbolLayer(id, ID_FUENTE)
        .withProperties(
            PropertyFactory.iconImage(Expression.get(PROPIEDAD_CHARLA_FANTASMA)),
            PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
            PropertyFactory.iconOffset(arrayOf(0f, -subidaDp)),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        ).withFilter(filtro)

/** Clave de un fantasma entre actualizaciones: su tipo y, en el amigo, su autor. */
internal fun claveFantasma(fantasma: FantasmaEnCurso): String = fantasma.tipo.name + fantasma.amigo?.autor.orEmpty()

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
 * encima del récord y este encima de la media); el amigo lleva además su nombre corto. Con su [rotulos] (por
 * [claveFantasma]) el punto lleva también la inicial, el rótulo y los datos de su tarjeta (ver [conDatosMarcador]).
 * Sin fantasmas, ninguno. Con una [charla], el punto de ese fantasma lleva el nombre de la imagen de su bocadillo; si
 * el fantasma no está (la meta, o aún no salió) pero se conoce su ancla, un punto aparte lleva solo el bocadillo.
 */
internal fun fantasmasGeoJson(
    fantasmas: List<FantasmaEnCurso>,
    charla: CharlaEnMapa? = null,
    rotulos: Map<String, RotuloMarcador> = emptyMap(),
): FeatureCollection {
    val principal = charla?.principal
    val nombreCharla = principal?.let(::nombreImagenCharla)
    val coro = charla?.coro.orEmpty().associateBy { it.numero }
    val puntos =
        fantasmas.map { fantasma ->
            val posicion = fantasma.posicion
            Feature.fromGeometry(Point.fromLngLat(posicion.punto.lon, posicion.punto.lat)).also { f ->
                f.addNumberProperty(PROPIEDAD_RUMBO_FANTASMA, posicion.rumboGrados)
                f.addStringProperty(PROPIEDAD_TIPO_FANTASMA, valorTipo(fantasma.tipo))
                f.addStringProperty(PROPIEDAD_ICONO_FANTASMA, nombreImagenFantasma(fantasma))
                f.addNumberProperty(PROPIEDAD_ORDEN_FANTASMA, ordenDeDibujo(fantasma.tipo))
                fantasma.amigo?.let { f.addStringProperty(PROPIEDAD_NOMBRE_FANTASMA, it.nombre) }
                rotulos[claveFantasma(fantasma)]?.let {
                    val color = colorDeFantasma(fantasma.tipo, fantasma.amigo?.color)
                    f.conDatosMarcador(claveFantasma(fantasma), color, it)
                }
                val parla = numeroCaos(fantasma)?.let(coro::get)
                if (parla != null) {
                    f.addStringProperty(PROPIEDAD_CHARLA_FANTASMA, nombreImagenParla(parla))
                } else if (principal != null && nombreCharla != null && principal.esDe(fantasma)) {
                    f.addStringProperty(PROPIEDAD_CHARLA_FANTASMA, nombreCharla)
                }
            }
        }
    val ancla = principal?.ancla
    val sinFantasma = principal != null && fantasmas.none { principal.esDe(it) }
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

/** Nombre de la imagen del bocadillo del fantasma del caos: cambia con su número y su texto. */
internal fun nombreImagenParla(parla: ParlaCaos): String = "fantasma-coro-${parla.numero}-${parla.texto.hashCode()}"

/** El bocadillo del caos como un bocadillo normal (para dibujarlo): mini Trombito y borde del color del fantasma. */
private fun ParlaCaos.comoCharla() = CharlaEnMapa(TipoFantasma.AMIGO, texto, color = colorCaos(numero))
