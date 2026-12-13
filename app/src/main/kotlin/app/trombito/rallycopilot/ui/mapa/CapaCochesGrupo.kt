package app.trombito.rallycopilot.ui.mapa

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Resources
import android.view.animation.LinearInterpolator
import androidx.compose.runtime.Immutable
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.comunidad.CocheVivo
import app.trombito.rallycopilot.domain.comunidad.EstadoSesion
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val ID_FUENTE = "coches-grupo-fuente"
private const val PREFIJO_IMAGEN = "coche-grupo-"
internal const val PROPIEDAD_RUMBO_COCHE = PROPIEDAD_RUMBO_MARCADOR
internal const val PROPIEDAD_IMAGEN_COCHE = PROPIEDAD_IMAGEN_MARCADOR
internal const val PROPIEDAD_ETIQUETA_COCHE = "etiqueta"
internal const val PROPIEDAD_ESTIMADA_COCHE = "estimada"

/** Opacidad de un coche cuya posición es estimada (sin datos recientes): se ve que no es exacta. */
internal const val OPACIDAD_COCHE_ESTIMADO = 0.5f

/** Lo que dura el deslizamiento entre dos posiciones: los datos llegan cada 2–3 s, así que el coche no se para. */
internal const val DURACION_ANIMACION_COCHES_MS = 2_000L

/** Un salto mayor que esto entre dos posiciones (reconexión, cambio de ruta estimada) se coloca sin deslizar. */
internal const val SALTO_MAXIMO_COCHES_M = 200.0

private const val SEGUNDOS_MINUTO = 60
private const val MS_SEGUNDO = 1_000L

/**
 * Otro coche del grupo listo para pintar: [etiqueta] ya trae su nombre (y «hace N s» si está congelado) y [rotulo] la
 * inicial de su flecha y los datos de su tarjeta al tocarlo (nombre, velocidad y distancia al jugador); no se escribe
 * nada fijo sobre la flecha. Sin [rotulo] (pruebas) la tarjeta lleva solo la etiqueta.
 */
@Immutable
data class CocheGrupoMapa(
    val autor: String,
    val etiqueta: String,
    val color: Int,
    val posicion: PuntoGeo,
    val rumboGrados: Float,
    val estimada: Boolean,
    val rotulo: RotuloMarcador? = null,
)

/**
 * Los otros coches de la sesión activa para el mapa; sin sesión, ninguno. Con la posición y el rumbo del [jugador] el
 * rótulo de cada coche lleva su distancia con signo (delante o detrás); sin él, solo su velocidad.
 */
internal fun cochesParaMapa(
    estado: EstadoSesion.Activa?,
    recursos: Resources,
    jugador: ReferenciaJugador? = null,
): List<CocheGrupoMapa> =
    estado?.coches.orEmpty().map { coche ->
        CocheGrupoMapa(
            autor = coche.miembro.autor,
            etiqueta = etiquetaCoche(recursos, coche),
            color = coche.miembro.color,
            posicion = coche.posicion,
            rumboGrados = coche.rumboGrados,
            estimada = coche.estimada,
            rotulo = rotuloDeCoche(recursos, coche, jugador),
        )
    }

/**
 * El rótulo de un coche del grupo: su nombre (con «hace N s» si está congelado), su velocidad (no la de uno congelado,
 * que ya no es suya) y la distancia real al [jugador] con signo. La diferencia en segundos es lo que tardaría en cubrir
 * esa distancia a su velocidad.
 */
internal fun rotuloDeCoche(
    recursos: Resources,
    coche: CocheVivo,
    jugador: ReferenciaJugador?,
): RotuloMarcador {
    val kmh = coche.kmh.toDouble().takeUnless { coche.congelada }
    val distancia = metrosConSigno(jugador?.punto, jugador?.rumboGrados, coche.posicion)
    val datos =
        DatosMarcador(
            titulo = coche.miembro.seudonimo,
            nombreVisible = etiquetaCoche(recursos, coche),
            kmh = kmh,
            distanciaM = distancia,
            deltaS = segundosConFantasma(null, distancia, kmh),
            inicial = inicialDe(coche.miembro.seudonimo),
        )
    return rotuloMarcador(recursos, datos)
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

/** Clave de un coche del grupo para su tarjeta (ver [PROPIEDAD_CLAVE]): no choca con la de ningún fantasma. */
internal fun claveCoche(autor: String): String = "coche-$autor"

/** Nombre de la imagen del coche del [color] (ARGB) registrada en el estilo. */
internal fun nombreImagenCoche(color: Int): String = PREFIJO_IMAGEN + Integer.toHexString(color)

/**
 * Los otros coches de la sesión: la flecha común de los marcadores ([flechaMarcador]) del color de cada miembro con su
 * inicial dentro, girada según su rumbo en el mapa y atenuada al 50 % si la posición es estimada. Sin rótulo fijo: el
 * nombre, la velocidad y la distancia al jugador salen solo al tocar la flecha. Se desliza suavemente de una posición a
 * la siguiente. Una `SymbolLayer` por mapa, instalada justo antes de la ubicación (por debajo del coche propio y del
 * bocadillo). Sin sesión la fuente queda vacía. Una instancia por mapa: recuerda lo dibujado. Al
 * tocar una flecha, ver [IDS_CAPAS_MARCADORES_TOCABLES] y [fichaDeFeature].
 */
internal class CapaCochesGrupo {
    private val imagenes = mutableSetOf<String>()
    private var mostrados: List<CocheGrupoMapa> = emptyList()

    /** Los coches vigentes por autor (sus rótulos y etiquetas): los fotogramas de un deslizamiento los leen. */
    private var vigentes: Map<String, CocheGrupoMapa> = emptyMap()

    /** A dónde desliza el deslizamiento en marcha (null si no hay). */
    private var destinoAnimacion: List<CocheGrupoMapa>? = null
    private var animador: ValueAnimator? = null

    fun instalar(
        estilo: Style,
        contexto: Context,
        coches: List<CocheGrupoMapa>,
    ) {
        detener()
        imagenes.clear()
        mostrados = coches
        vigentes = coches.associateBy { it.autor }
        dibujarImagenes(estilo, contexto, coches)
        estilo.addSource(GeoJsonSource(ID_FUENTE, cochesGeoJson(coches)))
        estilo.addLayer(
            capaFlechas(
                id = ID_CAPA_COCHES_GRUPO,
                fuente = ID_FUENTE,
                opacidad = opacidadPorEstimada(),
            ),
        )
    }

    /**
     * Pone los [coches] vigentes. Si solo cambian los datos de su tarjeta (la distancia al jugador cambia con cada
     * fijación) las posiciones no se vuelven a animar y ni siquiera se reenvía la fuente: no hay rótulos fijos que
     * repintar (la tarjeta lee los [vigentes]). Con un deslizamiento en marcha hacia las mismas posiciones, este sigue
     * (en vez de empezar otro de 2 s) y recoge los datos nuevos.
     */
    fun actualizar(
        estilo: Style,
        contexto: Context,
        coches: List<CocheGrupoMapa>,
    ) {
        dibujarImagenes(estilo, contexto, coches)
        val fuente = estilo.getSourceAs<GeoJsonSource>(ID_FUENTE) ?: return
        val origen = mostrados
        val destino = destinoAnimacion
        vigentes = coches.associateBy { it.autor }
        when {
            animador?.isRunning == true && destino != null && mismoMovimiento(destino, coches) -> {
                destinoAnimacion = coches
            }

            animador?.isRunning != true && origen.isNotEmpty() && mismaImagen(origen, coches) -> {
                // Solo cambian los datos de la tarjeta: lo dibujado sigue valiendo.
            }

            coches.isEmpty() || origen.isEmpty() || mismoMovimiento(origen, coches) -> {
                detenerDeslizamiento()
                mostrados = coches
                fuente.setGeoJson(cochesGeoJson(coches))
            }

            else -> {
                detenerDeslizamiento()
                animarHacia(fuente, origen, coches)
            }
        }
    }

    /** La tarjeta vigente del coche con la [clave] (ver [claveCoche]); null si ya no está en el mapa. */
    fun fichaDe(
        clave: String,
        recursos: Resources,
    ): FichaMarcador? =
        vigentes.values
            .firstOrNull { claveCoche(it.autor) == clave }
            ?.let { coche -> coche.rotulo?.let { fichaMarcador(recursos, it, coche.color, clave) } }

    /** Corta el deslizamiento en marcha (al cambiar de estilo, parar la vista o cerrar el mapa) sin tocar la fuente. */
    fun detener() = detenerDeslizamiento()

    private fun detenerDeslizamiento() {
        animador?.cancel()
        animador = null
        destinoAnimacion = null
    }

    private fun animarHacia(
        fuente: GeoJsonSource,
        origen: List<CocheGrupoMapa>,
        destino: List<CocheGrupoMapa>,
    ) {
        val limitador = LimitadorFotogramas(INTERVALO_MIN_FOTOGRAMA_MS)
        destinoAnimacion = destino
        animador =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = DURACION_ANIMACION_COCHES_MS
                interpolator = LinearInterpolator()
                addUpdateListener { a ->
                    val ultimo = a.animatedFraction >= 1f
                    if (!limitador.admite(a.currentPlayTime, ultimo)) return@addUpdateListener
                    val actuales =
                        interpolarCoches(origen, destino, a.animatedFraction.toDouble()).map { coche ->
                            val actual = vigentes[coche.autor]
                            actual?.copy(posicion = coche.posicion, rumboGrados = coche.rumboGrados) ?: coche
                        }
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
            if (imagenes.add(nombre)) estilo.addImage(nombre, flechaMarcador(contexto, color))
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
 * Los coches como puntos con su imagen (la de su color), rumbo, etiqueta, si es estimado y los datos del marcador
 * (inicial, rótulo y tarjeta, ver [conDatosMarcador]); sin coches, ninguno. Los puntos van en el orden recibido.
 */
internal fun cochesGeoJson(coches: List<CocheGrupoMapa>): FeatureCollection =
    FeatureCollection.fromFeatures(
        coches.map { coche ->
            Feature.fromGeometry(Point.fromLngLat(coche.posicion.lon, coche.posicion.lat)).also { f ->
                f.addStringProperty(PROPIEDAD_IMAGEN_COCHE, nombreImagenCoche(coche.color))
                f.addNumberProperty(PROPIEDAD_RUMBO_COCHE, coche.rumboGrados)
                f.addStringProperty(PROPIEDAD_ETIQUETA_COCHE, coche.etiqueta)
                f.addBooleanProperty(PROPIEDAD_ESTIMADA_COCHE, coche.estimada)
                val inicial = inicialDe(coche.etiqueta)
                val sinDatos = RotuloMarcador(coche.etiqueta, null, null, null, coche.etiqueta, inicial)
                f.conDatosMarcador(claveCoche(coche.autor), coche.color, coche.rotulo ?: sinDatos)
            }
        },
    )

/** Si los coches de [b] están en los mismos sitios y con el mismo rumbo que los de [a] (mismo orden y autores). */
internal fun mismoMovimiento(
    a: List<CocheGrupoMapa>,
    b: List<CocheGrupoMapa>,
): Boolean =
    a.size == b.size &&
        a.zip(b).all { (x, y) -> x.autor == y.autor && x.posicion == y.posicion && x.rumboGrados == y.rumboGrados }

/**
 * Si lo que se ve de los coches de [b] es igual a lo de [a]: mismo movimiento ([mismoMovimiento]), color, etiqueta y
 * atenuado. Lo demás (velocidad y distancia de la tarjeta) no se dibuja, así que no obliga a repintar.
 */
internal fun mismaImagen(
    a: List<CocheGrupoMapa>,
    b: List<CocheGrupoMapa>,
): Boolean =
    mismoMovimiento(a, b) &&
        a.zip(b).all { (x, y) ->
            x.color == y.color && x.etiqueta == y.etiqueta && x.estimada == y.estimada &&
                x.rotulo?.inicial == y.rotulo?.inicial
        }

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
