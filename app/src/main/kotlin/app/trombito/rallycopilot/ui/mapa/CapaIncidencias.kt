package app.trombito.rallycopilot.ui.mapa

import android.content.Context
import android.graphics.RectF
import app.trombito.rallycopilot.ui.alertas.MarcadorIncidencia
import app.trombito.rallycopilot.ui.alertas.imagenDeMarcador
import app.trombito.rallycopilot.ui.alertas.imagenesDeIncidencias
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val ID_FUENTE = "incidencias-fuente"
private const val ID_CAPA = "incidencias-capa"
internal const val PROPIEDAD_ID = "id"
internal const val PROPIEDAD_ICONO = "icono"

private const val TOLERANCIA_TOQUE_DP = 24f

/**
 * Marcadores de las incidencias de tráfico: un `GeoJsonSource` con una `SymbolLayer` que pinta, por icono (tipo o
 * subtipo), un rombo ([romboIncidencia]: carbón con borde ámbar, rojo si es grave, discontinuo si es una obra
 * programada) con el icono ic_alerta_* dentro. Se coloca encima de todo lo del estilo y debajo del componente de
 * ubicación (que se activa después). Se vuelve a instalar al cargar cada estilo; la fuente siempre existe (vacía sin
 * incidencias), así que cambiar los marcadores solo cambia sus datos.
 */
internal object CapaIncidencias {
    fun instalar(
        estilo: Style,
        contexto: Context,
        marcadores: List<MarcadorIncidencia>,
    ) {
        imagenesDeIncidencias().forEach {
            estilo.addImage(it.nombre, romboIncidencia(contexto, it.icono, it.grave, it.programada))
        }
        estilo.addSource(GeoJsonSource(ID_FUENTE, featuresIncidencias(marcadores)))
        estilo.addLayer(
            SymbolLayer(ID_CAPA, ID_FUENTE).withProperties(
                PropertyFactory.iconImage(Expression.get(PROPIEDAD_ICONO)),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
            ),
        )
    }

    fun actualizar(
        estilo: Style,
        marcadores: List<MarcadorIncidencia>,
    ) {
        estilo.getSourceAs<GeoJsonSource>(ID_FUENTE)?.setGeoJson(featuresIncidencias(marcadores))
    }

    /** El id de la incidencia pintada bajo el toque en [x], [y] (píxeles), con un margen cómodo para el dedo. */
    fun idEn(
        mapa: MapLibreMap,
        x: Float,
        y: Float,
        densidad: Float,
    ): String? {
        val margen = TOLERANCIA_TOQUE_DP * densidad
        val zona = RectF(x - margen, y - margen, x + margen, y + margen)
        return mapa
            .queryRenderedFeatures(zona, ID_CAPA)
            .firstOrNull()
            ?.getStringProperty(PROPIEDAD_ID)
    }

    /**
     * Igual que [idEn] pero sin depender de lo que la capa tenga colocado en ese instante: proyecta los [marcadores] a
     * pantalla y elige el más cercano al toque. `queryRenderedFeatures` solo ve lo ya colocado en el último fotograma y
     * falla justo con la cámara en movimiento (el seguimiento del coche), que es cuando se toca una incidencia.
     */
    fun idCercano(
        mapa: MapLibreMap,
        marcadores: List<MarcadorIncidencia>,
        x: Float,
        y: Float,
        densidad: Float,
    ): String? =
        incidenciaMasCercana(marcadores, x, y, TOLERANCIA_TOQUE_DP * densidad) {
            mapa.projection.toScreenLocation(LatLng(it.lat, it.lon)).let { p -> p.x to p.y }
        }?.id
}

/**
 * El marcador de [marcadores] más cercano al toque ([x], [y]) a no más de [margenPx] píxeles; [proyectar] da su
 * posición en pantalla (null si no se puede proyectar). null si ninguno está al alcance.
 */
internal fun incidenciaMasCercana(
    marcadores: List<MarcadorIncidencia>,
    x: Float,
    y: Float,
    margenPx: Float,
    proyectar: (MarcadorIncidencia) -> Pair<Float, Float>?,
): MarcadorIncidencia? = masCercano(marcadores, x, y, margenPx, proyectar)

/** Un punto por incidencia con su `id` y el nombre de su imagen: lo que se pinta en el mapa. */
internal fun featuresIncidencias(marcadores: List<MarcadorIncidencia>): FeatureCollection =
    FeatureCollection.fromFeatures(
        marcadores.map { m ->
            Feature.fromGeometry(Point.fromLngLat(m.lon, m.lat)).also {
                it.addStringProperty(PROPIEDAD_ID, m.id)
                it.addStringProperty(PROPIEDAD_ICONO, imagenDeMarcador(m))
            }
        },
    )
