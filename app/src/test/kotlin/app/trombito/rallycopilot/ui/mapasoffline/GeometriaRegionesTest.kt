package app.trombito.rallycopilot.ui.mapasoffline

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.ui.comun.regionCuadrada
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeometriaRegionesTest {
    private val ib = regionCuadrada("es-ib", "Illes Balears", sur = 39.0, oeste = 2.0)
    private val cm = regionCuadrada("es-cm", "Castilla-La Mancha", sur = 38.0, oeste = -5.0, lado = 4.0)
    private val md = regionCuadrada("es-md", "Madrid", sur = 39.5, oeste = -4.0, lado = 1.0)
    private val cn = regionCuadrada("es-cn", "Canarias", sur = 28.0, oeste = -17.0, lado = 3.0)

    @Test
    fun `el estado visual manda descargar sobre actualizar y sobre instalada`() {
        assertEquals(EstadoVisualRegion.NO_INSTALADA, ib.estadoVisual())
        assertEquals(EstadoVisualRegion.INSTALADA, ib.copy(instalada = true).estadoVisual())
        assertEquals(EstadoVisualRegion.ACTUALIZABLE, ib.copy(instalada = true, actualizable = true).estadoVisual())
        assertEquals(
            EstadoVisualRegion.DESCARGANDO,
            ib.copy(instalada = true, actualizable = true, progreso = 0.3f).estadoVisual(),
        )
    }

    @Test
    fun `el porcentaje es entero y se queda en 0 a 100`() {
        assertNull(ib.porcentaje())
        assertEquals(42, ib.copy(progreso = 0.42f).porcentaje())
        assertEquals(100, ib.copy(progreso = 7f).porcentaje())
        assertEquals(0, ib.copy(progreso = -1f).porcentaje())
    }

    @Test
    fun `el anillo se cierra repitiendo el primer punto`() {
        val anillos = GeometriaRegiones.anillosEnMapa(ib)
        assertEquals(1, anillos.size)
        assertEquals(5, anillos[0].size)
        assertEquals(anillos[0].first(), anillos[0].last())
    }

    @Test
    fun `una region de varias islas se pinta con un anillo cerrado por isla`() {
        val islas =
            ib.copy(
                anillos =
                    listOf(
                        listOf(PuntoGeo(39.0, 2.0), PuntoGeo(39.0, 3.0), PuntoGeo(40.0, 3.0)),
                        listOf(PuntoGeo(39.0, 4.0), PuntoGeo(39.0, 4.5), PuntoGeo(39.5, 4.5)),
                    ),
            )
        val anillos = GeometriaRegiones.anillosEnMapa(islas)
        assertEquals(2, anillos.size)
        assertTrue(anillos.all { it.size == 4 && it.first() == it.last() })
    }

    @Test
    fun `sin contorno se pinta el recuadro`() {
        val sinContorno = ib.copy(anillos = emptyList())
        val anillo = GeometriaRegiones.anillosEnMapa(sinContorno).single()
        assertEquals(5, anillo.size)
        assertTrue(anillo.all { it.lat in 39.0..41.0 && it.lon in 2.0..4.0 })
    }

    @Test
    fun `Canarias se dibuja desplazada y el resto no`() {
        val caja = GeometriaRegiones.cajaEnMapa(cn)
        assertEquals(28.0 + GeometriaRegiones.DESPLAZAMIENTO_CANARIAS_LAT, caja.sur, 1e-9)
        assertEquals(-17.0 + GeometriaRegiones.DESPLAZAMIENTO_CANARIAS_LON, caja.oeste, 1e-9)
        assertEquals(ib.bbox, GeometriaRegiones.cajaEnMapa(ib))
    }

    @Test
    fun `el recuadro de Canarias existe solo si hay Canarias y rodea a su caja`() {
        assertNull(GeometriaRegiones.recuadroCanarias(listOf(ib, cm)))
        val marco = checkNotNull(GeometriaRegiones.recuadroCanarias(listOf(ib, cn)))
        val caja = GeometriaRegiones.cajaEnMapa(cn)
        assertEquals(marco.first(), marco.last())
        assertTrue(marco.minOf { it.lat } < caja.sur && marco.maxOf { it.lat } > caja.norte)
        assertTrue(marco.minOf { it.lon } < caja.oeste && marco.maxOf { it.lon } > caja.este)
    }

    @Test
    fun `un toque dentro de una comunidad la elige`() {
        val regiones = listOf(ib, cm)
        assertEquals("es-ib", GeometriaRegiones.regionEnPunto(regiones, PuntoGeo(40.0, 3.0)))
        assertEquals("es-cm", GeometriaRegiones.regionEnPunto(regiones, PuntoGeo(40.0, -3.0)))
    }

    @Test
    fun `entre dos comunidades anidadas gana la mas pequena`() {
        val regiones = listOf(cm, md)
        assertEquals("es-md", GeometriaRegiones.regionEnPunto(regiones, PuntoGeo(40.0, -3.5)))
        assertEquals("es-cm", GeometriaRegiones.regionEnPunto(regiones, PuntoGeo(38.5, -3.5)))
    }

    @Test
    fun `un toque en Canarias dibujada se traduce a Canarias`() {
        val dibujada =
            PuntoGeo(
                29.5 + GeometriaRegiones.DESPLAZAMIENTO_CANARIAS_LAT,
                -15.5 + GeometriaRegiones.DESPLAZAMIENTO_CANARIAS_LON,
            )
        assertEquals("es-cn", GeometriaRegiones.regionEnPunto(listOf(ib, cn), dibujada))
        // En el sitio real de Canarias, ya no hay nada: el mapa la dibuja en su recuadro.
        assertNull(GeometriaRegiones.regionEnPunto(listOf(ib, cn), PuntoGeo(29.5, -15.5)))
    }

    @Test
    fun `un toque cerca de una comunidad diminuta la elige y lejos no elige nada`() {
        val melilla = regionCuadrada("es-ml", "Melilla", sur = 35.0, oeste = -3.0, lado = 0.1)
        assertEquals("es-ml", GeometriaRegiones.regionEnPunto(listOf(melilla), PuntoGeo(35.3, -2.95)))
        assertNull(GeometriaRegiones.regionEnPunto(listOf(melilla), PuntoGeo(36.0, 0.0)))
    }

    @Test
    fun `todos los puntos del mapa incluyen el marco de Canarias`() {
        val puntos = GeometriaRegiones.puntosDelMapa(listOf(ib, cn))
        assertEquals(5 + 5 + 5, puntos.size)
    }
}
