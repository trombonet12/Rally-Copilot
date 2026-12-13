package app.trombito.rallycopilot.ui.resumen

import app.trombito.rallycopilot.motor.fuerzas.PicoG
import app.trombito.rallycopilot.motor.fuerzas.TipoPicoG
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.geojson.Point

/** Los símbolos de los picos sobre el mapa del resumen (la parte que no necesita MapLibre en pantalla). */
class PicosEnElMapaTest {
    private val picos =
        listOf(
            PicoG(TipoPicoG.FRENADA, 0.43, 720.0, 39.61, 2.91),
            PicoG(TipoPicoG.CURVA_IZQUIERDA, 0.39, 1_620.0, 39.62, 2.93),
            PicoG(TipoPicoG.ACELERACION, 0.24, 180.0, 39.60, 2.90),
        )

    @Test
    fun `hay un simbolo por pico con su numero y en su posicion`() {
        val marcas = marcasDePicos(picos, enfocado = null)
        assertEquals(3, marcas.size)
        val porIcono = marcas.associateBy { it.getStringProperty(PROPIEDAD_ICONO) }
        assertEquals(setOf("resumen-pico-1", "resumen-pico-2", "resumen-pico-3"), porIcono.keys)
        val segundo = porIcono.getValue(idImagenPico(2)).geometry() as Point
        assertEquals(2.93, segundo.longitude(), 1e-9)
        assertEquals(39.62, segundo.latitude(), 1e-9)
    }

    @Test
    fun `el mayor se dibuja el ultimo para quedar encima`() {
        val marcas = marcasDePicos(picos, enfocado = null)
        assertEquals(idImagenPico(1), marcas.last().getStringProperty(PROPIEDAD_ICONO))
        assertEquals(idImagenPico(3), marcas.first().getStringProperty(PROPIEDAD_ICONO))
    }

    @Test
    fun `solo el pico enfocado es mas grande`() {
        val marcas = marcasDePicos(picos, enfocado = 1)
        val tamanos =
            marcas.associate {
                it.getStringProperty(
                    PROPIEDAD_ICONO,
                ) to it.getNumberProperty(PROPIEDAD_TAMANO).toFloat()
            }
        assertEquals(TAMANO_ENFOCADO, tamanos.getValue(idImagenPico(2)), 0f)
        assertEquals(TAMANO_NORMAL, tamanos.getValue(idImagenPico(1)), 0f)
        assertEquals(TAMANO_NORMAL, tamanos.getValue(idImagenPico(3)), 0f)
        assertTrue(TAMANO_ENFOCADO > TAMANO_NORMAL)
    }

    @Test
    fun `sin picos no hay simbolos`() {
        assertTrue(marcasDePicos(emptyList(), enfocado = null).isEmpty())
    }

    /** Pantalla de mentira: cada pico a 100 px de ancho de distancia del anterior, en la misma fila. */
    private val pantalla: (PicoG) -> Pair<Float, Float> = { pico -> (picos.indexOf(pico) * 100f) to 50f }

    @Test
    fun `un toque sobre un simbolo da el indice de su pico`() {
        assertEquals(0, picoTocado(picos, 5f, 52f, margenPx = 30f, proyectar = pantalla))
        assertEquals(1, picoTocado(picos, 110f, 40f, margenPx = 30f, proyectar = pantalla))
        assertEquals(2, picoTocado(picos, 190f, 50f, margenPx = 30f, proyectar = pantalla))
    }

    @Test
    fun `un toque lejos de los simbolos no es de ningun pico`() {
        assertNull(picoTocado(picos, 50f, 200f, margenPx = 30f, proyectar = pantalla))
        assertNull(picoTocado(emptyList(), 0f, 0f, margenPx = 30f, proyectar = pantalla))
    }

    @Test
    fun `entre dos simbolos solapados gana el mas cercano y, a igual distancia, el mayor`() {
        val juntos = { pico: PicoG -> (if (pico === picos[0]) 100f else 110f) to 50f }
        assertEquals(1, picoTocado(picos.take(2), 108f, 50f, margenPx = 30f, proyectar = juntos))
        assertEquals(0, picoTocado(picos.take(2), 105f, 50f, margenPx = 30f, proyectar = juntos))
    }

    @Test
    fun `tocar el pico enfocado lo suelta y tocar otro lo enfoca`() {
        assertEquals(1, alternarEnfoque(enfocado = null, tocado = 1))
        assertEquals(2, alternarEnfoque(enfocado = 1, tocado = 2))
        assertNull(alternarEnfoque(enfocado = 2, tocado = 2))
    }
}
