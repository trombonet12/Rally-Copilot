package app.trombito.rallycopilot.ui.mapasoffline

import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.region.EstadoRegion
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.ui.mapa.PuenteCicloVida
import app.trombito.rallycopilot.ui.mapa.limitesDe
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.MultiPolygon
import org.maplibre.geojson.Point

private const val LAT_ESPANA = 38.5
private const val LON_ESPANA = -5.5
private const val ZOOM_ESPANA = 4.2

private const val ID_FUENTE = "regiones-fuente"
private const val ID_RELLENO = "regiones-relleno"
private const val ID_CONTORNO = "regiones-contorno"
private const val ID_FUENTE_MARCO = "regiones-marco-fuente"
private const val ID_MARCO = "regiones-marco"
private const val PROPIEDAD_ESTADO = "estado"
private const val PROPIEDAD_ELEGIDA = "elegida"
private const val ENCUADRE_MARGEN_DP = 8f
private const val GROSOR_CONTORNO = 1.2f
private const val GROSOR_ELEGIDA = 3.5f
private const val GROSOR_MARCO = 1.2f
private const val OPACIDAD_RELLENO = 0.82f
private const val TRAZO_MARCO = 3f

/** Estilo mínimo sin red ni teselas: solo el fondo carbón; las comunidades se pintan encima como GeoJSON. */
internal const val ESTILO_REGIONES =
    """{"version":8,"name":"regiones","sources":{},"layers":""" +
        """[{"id":"fondo","type":"background","paint":{"background-color":"#0E0F12"}}]}"""

// Colores del mapa de regiones (el mapa tiene su propio estilo, no el del tema). Misma paleta que la leyenda.
internal val COLOR_NO_INSTALADA = Color.parseColor("#2C2F35")
internal val COLOR_INSTALADA = Color.parseColor("#3DDC84")
internal val COLOR_ACTUALIZABLE = Color.parseColor("#E5AB46")
internal val COLOR_DESCARGANDO = Color.parseColor("#C4C7CC")
internal val COLOR_PRONTO = Color.parseColor("#1A1C20")
private val COLOR_BORDE = Color.parseColor("#80858D")
private val COLOR_ELEGIDA = Color.parseColor("#FFFFFF")

internal fun colorDe(estado: EstadoVisualRegion): Int =
    when (estado) {
        EstadoVisualRegion.NO_INSTALADA -> COLOR_NO_INSTALADA
        EstadoVisualRegion.INSTALADA -> COLOR_INSTALADA
        EstadoVisualRegion.ACTUALIZABLE -> COLOR_ACTUALIZABLE
        EstadoVisualRegion.DESCARGANDO -> COLOR_DESCARGANDO
        EstadoVisualRegion.PRONTO -> COLOR_PRONTO
    }

/**
 * Mapa de España por comunidades, sin red: cada comunidad es un polígono GeoJSON del color de su estado (instalada,
 * con actualización, descargando, sin descargar), con Canarias en un recuadro aparte. Un toque llama a [onToque] con
 * el id de la comunidad tocada (null en el mar). La cámara encuadra todo y no hay gestos de cámara: el país entero cabe
 * y la vista va dentro de una pantalla que se desplaza.
 */
@Composable
fun MapaRegiones(
    regiones: List<EstadoRegion>,
    elegida: String?,
    onToque: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val contexto = LocalContext.current
    val ciclo = LocalLifecycleOwner.current
    val alTocar = rememberUpdatedState(onToque)
    val vigentes = rememberUpdatedState(regiones)
    val vista =
        remember {
            MapLibre.getInstance(contexto)
            MapLibre.setConnected(false)
            MapView(contexto)
        }
    val controlador =
        remember(vista) {
            ControladorMapaRegiones(vista) { punto ->
                alTocar.value(GeometriaRegiones.regionEnPunto(vigentes.value, punto))
            }
        }
    DisposableEffect(vista, ciclo) {
        val puente = PuenteCicloVida(vista) { }
        ciclo.lifecycle.addObserver(puente)
        controlador.iniciar()
        onDispose {
            ciclo.lifecycle.removeObserver(puente)
            puente.cerrar()
        }
    }
    LaunchedEffect(controlador, regiones, elegida) { controlador.pintar(regiones, elegida) }
    val descripcion = stringResource(R.string.regiones_mapa_descripcion)
    AndroidView(factory = { vista }, modifier = modifier.semantics { contentDescription = descripcion })
}

/** Estado imperativo del mapa de regiones: estilo mínimo, fuente de polígonos y encuadre. */
private class ControladorMapaRegiones(
    private val vista: MapView,
    private val alTocar: (PuntoGeo) -> Unit,
) {
    private var mapa: MapLibreMap? = null
    private var estilo: Style? = null
    private var regiones: List<EstadoRegion> = emptyList()
    private var elegida: String? = null
    private var encuadrado = false

    fun iniciar() {
        vista.getMapAsync { m ->
            mapa = m
            m.uiSettings.apply {
                isLogoEnabled = false
                isAttributionEnabled = false
                isCompassEnabled = false
                setAllGesturesEnabled(false)
            }
            m.moveCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition
                        .Builder()
                        .target(LatLng(LAT_ESPANA, LON_ESPANA))
                        .zoom(ZOOM_ESPANA)
                        .build(),
                ),
            )
            m.addOnMapClickListener { punto ->
                alTocar(PuntoGeo(punto.latitude, punto.longitude))
                true
            }
            // El mapa se mide después de crearse: el encuadre se hace en cuanto tenga tamaño.
            vista.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> encuadrarSiToca() }
            m.setStyle(Style.Builder().fromJson(ESTILO_REGIONES)) { cargado ->
                instalarCapas(cargado)
                estilo = cargado
                volcar(cargado)
                encuadrarSiToca()
            }
        }
    }

    fun pintar(
        nuevas: List<EstadoRegion>,
        nuevaElegida: String?,
    ) {
        val cambioGeometria = nuevas.map(::huellaGeometria) != regiones.map(::huellaGeometria)
        regiones = nuevas
        elegida = nuevaElegida
        estilo?.let(::volcar)
        if (cambioGeometria) encuadrado = false
        encuadrarSiToca()
    }

    private fun instalarCapas(cargado: Style) {
        cargado.addSource(GeoJsonSource(ID_FUENTE, FeatureCollection.fromFeatures(emptyList<Feature>())))
        cargado.addSource(GeoJsonSource(ID_FUENTE_MARCO, FeatureCollection.fromFeatures(emptyList<Feature>())))
        cargado.addLayer(
            FillLayer(ID_RELLENO, ID_FUENTE).withProperties(
                PropertyFactory.fillColor(colorPorEstado()),
                PropertyFactory.fillOpacity(OPACIDAD_RELLENO),
            ),
        )
        cargado.addLayer(
            LineLayer(ID_CONTORNO, ID_FUENTE).withProperties(
                PropertyFactory.lineColor(
                    Expression.switchCase(
                        Expression.eq(Expression.get(PROPIEDAD_ELEGIDA), Expression.literal(true)),
                        Expression.color(COLOR_ELEGIDA),
                        Expression.color(COLOR_BORDE),
                    ),
                ),
                PropertyFactory.lineWidth(
                    Expression.switchCase(
                        Expression.eq(Expression.get(PROPIEDAD_ELEGIDA), Expression.literal(true)),
                        Expression.literal(GROSOR_ELEGIDA),
                        Expression.literal(GROSOR_CONTORNO),
                    ),
                ),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
        cargado.addLayer(
            LineLayer(ID_MARCO, ID_FUENTE_MARCO).withProperties(
                PropertyFactory.lineColor(COLOR_BORDE),
                PropertyFactory.lineWidth(GROSOR_MARCO),
                PropertyFactory.lineDasharray(arrayOf(TRAZO_MARCO, TRAZO_MARCO)),
            ),
        )
    }

    @Suppress("SpreadOperator") // `Expression.match` solo admite las paradas como vararg (una por estado: son pocas)
    private fun colorPorEstado(): Expression =
        Expression.match(
            Expression.get(PROPIEDAD_ESTADO),
            Expression.color(COLOR_NO_INSTALADA),
            *EstadoVisualRegion.entries
                .map { Expression.stop(it.clave, Expression.color(colorDe(it))) }
                .toTypedArray(),
        )

    private fun volcar(cargado: Style) {
        cargado.getSourceAs<GeoJsonSource>(ID_FUENTE)?.setGeoJson(FeatureCollection.fromFeatures(features()))
        val marco = GeometriaRegiones.recuadroCanarias(regiones)
        val coleccion =
            if (marco == null) {
                FeatureCollection.fromFeatures(emptyList<Feature>())
            } else {
                FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(marco.map(::punto))))
            }
        cargado.getSourceAs<GeoJsonSource>(ID_FUENTE_MARCO)?.setGeoJson(coleccion)
    }

    private fun features(): List<Feature> =
        regiones.map { region ->
            val poligonos = GeometriaRegiones.anillosEnMapa(region).map { anillo -> listOf(anillo.map(::punto)) }
            Feature.fromGeometry(MultiPolygon.fromLngLats(poligonos)).also {
                it.addStringProperty(PROPIEDAD_ESTADO, region.estadoVisual().clave)
                it.addBooleanProperty(PROPIEDAD_ELEGIDA, region.id == elegida)
            }
        }

    private fun huellaGeometria(region: EstadoRegion) = region.id to region.anillos.sumOf { it.size }

    private fun punto(p: PuntoGeo): Point = Point.fromLngLat(p.lon, p.lat)

    private fun encuadrarSiToca() {
        val m = mapa
        val limites = if (m != null && puedeEncuadrar()) limitesDe(GeometriaRegiones.puntosDelMapa(regiones)) else null
        if (m != null && limites != null) {
            encuadrado = true
            val margen = (ENCUADRE_MARGEN_DP * vista.resources.displayMetrics.density).toInt()
            m.moveCamera(CameraUpdateFactory.newLatLngBounds(limites, margen, margen, margen, margen))
        }
    }

    /** Aún sin encuadrar, con el estilo cargado y la vista ya medida. */
    private fun puedeEncuadrar(): Boolean = !encuadrado && estilo != null && vista.width > 0 && vista.height > 0
}
