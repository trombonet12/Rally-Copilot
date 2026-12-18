package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.ui.alertas.ClaseRadar
import app.trombito.rallycopilot.ui.alertas.MarcadorRadar
import app.trombito.rallycopilot.ui.alertas.TramoRadarMapa
import app.trombito.rallycopilot.ui.alertas.imagenRadar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/** Datos de la capa de radares: lo que sale al mapa (propiedades) y las imágenes que se registran. */
class CapaRadaresTest {
    private fun radar(
        id: String,
        clase: ClaseRadar,
        lat: Double = 39.7,
        lon: Double = 2.9,
    ) = MarcadorRadar(id, clase, lat, lon, limiteKmh = 80)

    @Test
    fun `sin radares la fuente esta vacia`() {
        assertTrue(featuresRadares(emptyList()).features().orEmpty().isEmpty())
        assertTrue(featuresTramos(emptyList()).features().orEmpty().isEmpty())
    }

    @Test
    fun `cada radar es un punto con su id y la imagen de su clase`() {
        val features =
            featuresRadares(
                listOf(
                    radar("a", ClaseRadar.FIJO),
                    radar("b", ClaseRadar.MOVIL, 39.8, 3.0),
                    radar("c", ClaseRadar.TRAMO),
                ),
            ).features().orEmpty()
        assertEquals(listOf("a", "b", "c"), features.map { it.getStringProperty(PROPIEDAD_ID) })
        assertEquals(
            listOf("radar-fijo", "radar-movil", "radar-tramo"),
            features.map { it.getStringProperty(PROPIEDAD_RADAR_ICONO) },
        )
        val punto = features[1].geometry() as Point
        assertEquals(3.0, punto.longitude(), 0.0)
        assertEquals(39.8, punto.latitude(), 0.0)
    }

    @Test
    fun `cada clase de radar tiene una imagen registrada distinta y la propiedad apunta a ella`() {
        val nombres = ClaseRadar.entries.map { imagenRadar(it) }
        assertEquals(ClaseRadar.entries.size, nombres.toSet().size)
        val usadas =
            featuresRadares(ClaseRadar.entries.map { radar(it.name, it) })
                .features()
                .orEmpty()
                .map { it.getStringProperty(PROPIEDAD_RADAR_ICONO) }
        assertEquals(nombres, usadas)
    }

    @Test
    fun `un tramo de radar es una linea con su id y los de menos de dos puntos no se pintan`() {
        val completo = TramoRadarMapa("t1", 80, listOf(PuntoGeo(39.70, 2.90), PuntoGeo(39.71, 2.91)), 1_500.0)
        val corto = TramoRadarMapa("t2", 80, listOf(PuntoGeo(39.70, 2.90)), 0.0)
        val features = featuresTramos(listOf(completo, corto)).features().orEmpty()
        assertEquals(listOf("t1"), features.map { it.getStringProperty(PROPIEDAD_ID) })
        val linea = features.single().geometry() as LineString
        assertEquals(2, linea.coordinates().size)
        assertEquals(2.90, linea.coordinates().first().longitude(), 0.0)
    }

    @Test
    fun `los radares se ven desde mas lejos que los segmentos de tramo y las notas`() {
        assertTrue(ZOOM_MIN_RADARES < ZOOM_MIN_TRAMOS_RADAR)
        assertTrue(ZOOM_MIN_TRAMOS_RADAR < ZOOM_MIN_NOTAS_MAPA)
    }
}
