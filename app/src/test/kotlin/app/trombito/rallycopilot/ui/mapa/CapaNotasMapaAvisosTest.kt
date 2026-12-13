package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.motor.notas.TipoAviso
import app.trombito.rallycopilot.ui.navegacion.notas.iconoAviso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.geojson.Point

/** Capa de avisos de vía del mapa (discos de 28 dp): propiedades de cada punto e imágenes que se registran. */
class CapaNotasMapaAvisosTest {
    private fun aviso(
        tipo: TipoAviso,
        posicionM: Double,
    ) = AvisoEnMapa(posicionM, 39.7, 2.9, tipo)

    @Test
    fun `cada aviso es un punto con su imagen y su orden en la hoja`() {
        val features =
            featuresAvisos(listOf(aviso(TipoAviso.BACHE, 120.0), aviso(TipoAviso.PASO_PEATONES, 480.0)))
                .features()
                .orEmpty()
        assertEquals(
            listOf(imagenAviso(TipoAviso.BACHE), imagenAviso(TipoAviso.PASO_PEATONES)),
            features.map { it.getStringProperty(PROPIEDAD_ICONO) },
        )
        assertEquals(listOf(120.0, 480.0), features.map { it.getNumberProperty(PROPIEDAD_ORDEN).toDouble() })
        assertEquals(2.9, (features.first().geometry() as Point).longitude(), 0.0)
    }

    @Test
    fun `cada tipo de aviso registra una imagen con nombre unico y un icono propio`() {
        val nombres = TipoAviso.entries.map { imagenAviso(it) }
        assertEquals(TipoAviso.entries.size, nombres.toSet().size)
        assertTrue(nombres.all { it.startsWith("nota-aviso-") })
        assertEquals(
            TipoAviso.entries.size,
            TipoAviso.entries
                .map { iconoAviso(it) }
                .toSet()
                .size,
        )
    }

    @Test
    fun `sin avisos la fuente esta vacia`() {
        assertTrue(featuresAvisos(emptyList()).features().orEmpty().isEmpty())
    }

    @Test
    fun `solo los avisos de cuidado llevan borde ambar y el resto crema`() {
        val cuidado = TipoAviso.entries.filter { it.esCuidado }
        assertTrue(TipoAviso.BACHE in cuidado)
        assertTrue(TipoAviso.CUIDADO in cuidado)
        assertTrue(TipoAviso.PUENTE !in cuidado)
        assertTrue(TipoAviso.PASO_PEATONES !in cuidado)
    }
}
