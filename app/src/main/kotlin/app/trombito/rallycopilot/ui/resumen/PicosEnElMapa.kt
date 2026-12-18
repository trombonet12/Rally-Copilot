package app.trombito.rallycopilot.ui.resumen

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.util.DisplayMetrics
import app.trombito.rallycopilot.motor.fuerzas.MAXIMO_PICOS_G
import app.trombito.rallycopilot.motor.fuerzas.PicoG
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.ui.analisis.ComplementoMapa
import app.trombito.rallycopilot.ui.mapa.limitesDe
import app.trombito.rallycopilot.ui.mapa.masCercano
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val ID_FUENTE = "resumen-picos-fuente"
private const val ID_CAPA = "resumen-picos"
internal const val PROPIEDAD_ICONO = "icono"
internal const val PROPIEDAD_TAMANO = "tamano"
internal const val TAMANO_NORMAL = 1f
internal const val TAMANO_ENFOCADO = 1.4f
private const val ZOOM_PICO = 14.0

/** Zoom con el que el mapa del análisis arranca, antes de encuadrar la traza (ver `MapaAnalisis`). */
private const val ZOOM_SIN_ENCUADRAR = 9.0
private const val DURACION_CAMARA_MS = 500
private const val MARGEN_DP = 36f
private const val RADIO_DP = 11f
private const val BORDE_DP = 2f
private const val TEXTO_DP = 13f
private const val FACTOR_BASELINE = 0.35f
private const val DOS = 2

/** Hasta dónde cuenta un toque como «en el pico»: el radio del círculo más un margen para el dedo. */
private const val TOQUE_DP = RADIO_DP + 13f

private val ROJO_MAYOR = 0xFFE02A32.toInt()
private val LATON = 0xFFE5AB46.toInt()
private val BLANCO = 0xFFFFFFFF.toInt()
private val CARBON = 0xFF0E0F12.toInt()

/** Nombre de la imagen del símbolo del pico [numero] (1 = el mayor). */
internal fun idImagenPico(numero: Int) = "resumen-pico-$numero"

/**
 * Un símbolo por pico: su imagen numerada y su tamaño (más grande el enfocado). Van de atrás adelante: el mayor se
 * dibuja el último y queda encima si se solapan.
 */
internal fun marcasDePicos(
    picos: List<PicoG>,
    enfocado: Int?,
): List<Feature> =
    picos.withIndex().reversed().map { (i, pico) ->
        Feature.fromGeometry(Point.fromLngLat(pico.lon, pico.lat)).also {
            it.addStringProperty(PROPIEDAD_ICONO, idImagenPico(i + 1))
            it.addNumberProperty(PROPIEDAD_TAMANO, if (i == enfocado) TAMANO_ENFOCADO else TAMANO_NORMAL)
        }
    }

/**
 * El pico de [picos] más cercano al toque ([x], [y], px) a no más de [margenPx], por su índice; [proyectar] da su
 * posición en pantalla. Con dos igual de cerca gana el mayor (el índice menor, el que se dibuja encima). Null si
 * ningún pico queda al alcance.
 */
internal fun picoTocado(
    picos: List<PicoG>,
    x: Float,
    y: Float,
    margenPx: Float,
    proyectar: (PicoG) -> Pair<Float, Float>?,
): Int? = masCercano(picos.indices.toList(), x, y, margenPx) { proyectar(picos[it]) }

/**
 * Los picos de G sobre el mapa del resumen: un símbolo numerado por pico (el mayor en rojo, el resto en latón) y, si se
 * enfoca uno, la cámara lo centra y su marcador crece. Se engancha al mapa como complemento: las capas se instalan cada
 * vez que se (re)carga el estilo.
 */
internal class PicosEnElMapa(
    private val densidad: Float,
) : ComplementoMapa {
    private var mapa: MapLibreMap? = null
    private var estilo: Style? = null
    private var picos: List<PicoG> = emptyList()
    private var enfocado: Int? = null
    private var recorrido: List<PuntoGeo> = emptyList()

    /** Qué se hace al tocar el símbolo del pico de ese índice (en la pantalla: enfocar su fila). */
    var alTocarPico: (Int) -> Unit = {}

    /** Hay un pico enfocado que centrar en cuanto el mapa acabe de encuadrar la traza entera. */
    private var centrarAlEncuadrar = false

    override fun alIniciar(
        mapa: MapLibreMap,
        vista: MapView,
    ) {
        this.mapa = mapa
        mapa.addOnCameraIdleListener(::alQuedarseQuieta)
        mapa.addOnMapClickListener { punto -> alTocarElMapa(mapa, punto) }
    }

    /** Un toque en el mapa: si cae en un símbolo de pico, avisa de cuál; si no, lo deja pasar. */
    private fun alTocarElMapa(
        m: MapLibreMap,
        punto: LatLng,
    ): Boolean {
        val toque = m.projection.toScreenLocation(punto)
        val indice =
            picoTocado(picos, toque.x, toque.y, TOQUE_DP * densidad) {
                m.projection.toScreenLocation(LatLng(it.lat, it.lon)).let { p -> p.x to p.y }
            }
        indice?.let(alTocarPico)
        return indice != null
    }

    override fun alCargarEstilo(estilo: Style) {
        this.estilo = estilo
        // Un mapa nuevo (el elemento de la lista se recompone al volver a verlo, o tras girar la pantalla) encuadra la
        // traza entera al cargar el estilo y pisaría el centrado: se centra cuando la cámara se quede quieta.
        centrarAlEncuadrar = enfocado != null
        estilo.addSource(GeoJsonSource(ID_FUENTE, FeatureCollection.fromFeatures(emptyList<Feature>())))
        estilo.addLayer(
            SymbolLayer(ID_CAPA, ID_FUENTE).withProperties(
                PropertyFactory.iconImage(Expression.get(PROPIEDAD_ICONO)),
                PropertyFactory.iconSize(Expression.get(PROPIEDAD_TAMANO)),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
            ),
        )
        for (numero in 1..MAXIMO_PICOS_G) estilo.addImage(idImagenPico(numero), insignia(numero))
        pintar()
    }

    /** Pone [nuevos] picos, el índice [nuevoEnfocado] y el [nuevoRecorrido] (para volver al encuadre al desenfocar). */
    fun mostrar(
        nuevos: List<PicoG>,
        nuevoEnfocado: Int?,
        nuevoRecorrido: List<PuntoGeo>,
    ) {
        val cambioEnfoque = nuevoEnfocado != enfocado
        picos = nuevos
        enfocado = nuevoEnfocado
        recorrido = nuevoRecorrido
        pintar()
        if (cambioEnfoque) {
            if (estilo == null) centrarAlEncuadrar = nuevoEnfocado != null else moverCamara()
        }
    }

    /** La cámara se ha parado: si faltaba centrar un pico y ya no es la posición inicial, se centra ahora. */
    private fun alQuedarseQuieta() {
        val m = mapa ?: return
        if (!centrarAlEncuadrar || m.cameraPosition.zoom == ZOOM_SIN_ENCUADRAR) return
        centrarAlEncuadrar = false
        moverCamara()
    }

    private fun pintar() {
        val fuente = estilo?.getSourceAs<GeoJsonSource>(ID_FUENTE) ?: return
        fuente.setGeoJson(FeatureCollection.fromFeatures(marcasDePicos(picos, enfocado)))
    }

    private fun moverCamara() {
        val m = mapa ?: return
        val pico = enfocado?.let { picos.getOrNull(it) }
        if (pico != null) {
            m.easeCamera(CameraUpdateFactory.newLatLngZoom(LatLng(pico.lat, pico.lon), ZOOM_PICO), DURACION_CAMARA_MS)
        } else {
            val limites = limitesDe(recorrido) ?: return
            val margen = (MARGEN_DP * densidad).toInt()
            val encuadre = CameraUpdateFactory.newLatLngBounds(limites, margen, margen, margen, margen)
            m.easeCamera(encuadre, DURACION_CAMARA_MS)
        }
    }

    /** El círculo con el número del pico, dibujado en píxeles reales y con la densidad de la pantalla. */
    private fun insignia(numero: Int): Bitmap {
        val radio = RADIO_DP * densidad
        val borde = BORDE_DP * densidad
        val lado = ((radio + borde) * DOS).toInt() + 1
        val bitmap = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
        bitmap.density = (DisplayMetrics.DENSITY_DEFAULT * densidad).toInt()
        val lienzo = Canvas(bitmap)
        val centro = lado / DOS.toFloat()
        val pincel = Paint(Paint.ANTI_ALIAS_FLAG)
        pincel.color = CARBON
        lienzo.drawCircle(centro, centro, radio + borde, pincel)
        pincel.color = if (numero == 1) ROJO_MAYOR else LATON
        lienzo.drawCircle(centro, centro, radio, pincel)
        pincel.color = if (numero == 1) BLANCO else CARBON
        pincel.textSize = TEXTO_DP * densidad
        pincel.isFakeBoldText = true
        pincel.textAlign = Paint.Align.CENTER
        lienzo.drawText(numero.toString(), centro, centro + pincel.textSize * FACTOR_BASELINE, pincel)
        return bitmap
    }
}
