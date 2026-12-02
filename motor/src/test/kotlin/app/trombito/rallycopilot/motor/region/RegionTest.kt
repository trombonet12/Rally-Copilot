package app.trombito.rallycopilot.motor.region

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.Sol
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RegionTest {
    private val cuadrado =
        Region(
            "es-xx",
            "Cuadrada",
            Rectangulo(oeste = -2.0, sur = 42.0, este = 0.0, norte = 44.0),
            anillos =
                listOf(
                    listOf(
                        PuntoGeo(42.0, -2.0),
                        PuntoGeo(42.0, 0.0),
                        PuntoGeo(44.0, 0.0),
                        PuntoGeo(44.0, -2.0),
                    ),
                ),
        )

    @Test
    fun `el centro y la latitud de referencia salen del recuadro`() {
        assertEquals(43.0, cuadrado.centro.lat, 1e-9)
        assertEquals(-1.0, cuadrado.centro.lon, 1e-9)
        assertEquals(43.0, cuadrado.latReferencia, 1e-9)
        assertEquals(cuadrado.centro, cuadrado.origenPk)
    }

    @Test
    fun `la capital manda sobre el centro como origen de PK`() {
        assertEquals(PuntoGeo(39.5696, 2.6502), Region.ES_IB_MALLORCA.origenPk)
    }

    @Test
    fun `la region de reserva es Baleares con el recuadro de Mallorca de siempre`() {
        val r = Region.ES_IB_MALLORCA
        assertEquals("es-ib", r.id)
        assertEquals(Rectangulo(2.30, 39.26, 3.50, 39.97), r.bbox)
        assertEquals(39.26, r.cajaGeo().latMin, 0.0)
        assertEquals(2.30, r.cajaGeo().lonMin, 0.0)
        assertEquals(39.97, r.cajaGeo().latMax, 0.0)
        assertEquals(3.50, r.cajaGeo().lonMax, 0.0)
        assertTrue(r.contiene(PuntoGeo(39.57, 2.65)))
        assertFalse(r.contiene(PuntoGeo(39.97, 3.51)))
        assertEquals(Sol.MADRID, r.zona)
    }

    @Test
    fun `Canarias usa su zona horaria`() {
        val canarias = Region("es-cn", "Canarias", Rectangulo(-18.2, 27.6, -13.3, 29.5))
        assertEquals(Sol.CANARIAS, canarias.zona)
    }

    @Test
    fun `sin contorno contiene lo que cae en el recuadro y con contorno el poligono`() {
        assertTrue(cuadrado.contiene(PuntoGeo(43.0, -1.0)))
        assertFalse(cuadrado.contiene(PuntoGeo(45.0, -1.0)))
        val triangulo =
            cuadrado.copy(anillos = listOf(listOf(PuntoGeo(42.0, -2.0), PuntoGeo(42.0, 0.0), PuntoGeo(44.0, -2.0))))
        assertTrue(triangulo.contiene(PuntoGeo(42.5, -1.5)))
        // Dentro del recuadro pero fuera del triangulo.
        assertFalse(triangulo.contiene(PuntoGeo(43.5, -0.2)))
        val sinContorno = cuadrado.copy(anillos = emptyList())
        assertTrue(sinContorno.contiene(PuntoGeo(43.5, -0.2)))
    }

    @Test
    fun `una region de varios anillos contiene lo que cae en cualquiera de ellos`() {
        val islas =
            cuadrado.copy(
                anillos =
                    listOf(
                        listOf(PuntoGeo(42.0, -2.0), PuntoGeo(42.0, -1.5), PuntoGeo(42.5, -1.5), PuntoGeo(42.5, -2.0)),
                        listOf(PuntoGeo(43.5, -0.5), PuntoGeo(43.5, 0.0), PuntoGeo(44.0, 0.0), PuntoGeo(44.0, -0.5)),
                    ),
            )
        assertTrue(islas.contiene(PuntoGeo(42.2, -1.8)))
        assertTrue(islas.contiene(PuntoGeo(43.8, -0.2)))
        assertFalse(islas.contiene(PuntoGeo(43.0, -1.0)))
    }

    @Test
    fun `el plano de la region mide a la escala de su latitud`() {
        val plano = cuadrado.plano()
        val a = PuntoGeo(43.0, -1.0)
        val b = PuntoGeo(43.0, -0.999)
        assertEquals(a.distanciaA(b), plano.distancia(a, b), a.distanciaA(b) * 0.005)
    }

    @Test
    fun `archivo busca por id de dato`() {
        val f = ArchivoRegion("vias", "vias-es-xx.tsv.gz", 10, "a".repeat(64))
        val r = cuadrado.copy(archivos = listOf(f))
        assertEquals(f, r.archivo("vias"))
        assertNull(r.archivo("mapa"))
    }

    @Test
    fun `la polilinea decodifica el ejemplo clasico de Google`() {
        val puntos = Polilinea.decodificar("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, puntos.size)
        assertEquals(38.5, puntos[0].lat, 1e-9)
        assertEquals(-120.2, puntos[0].lon, 1e-9)
        assertEquals(40.7, puntos[1].lat, 1e-9)
        assertEquals(-120.95, puntos[1].lon, 1e-9)
        assertEquals(43.252, puntos[2].lat, 1e-9)
        assertEquals(-126.453, puntos[2].lon, 1e-9)
    }

    @Test
    fun `codificar y decodificar es una ida y vuelta con precision 1e5`() {
        val originales =
            listOf(PuntoGeo(39.26, 2.30), PuntoGeo(39.97, 3.5), PuntoGeo(-28.1, -15.43), PuntoGeo(0.0, 0.0))
        val vuelta = Polilinea.decodificar(Polilinea.codificar(originales))
        assertEquals(originales.size, vuelta.size)
        originales.zip(vuelta).forEach { (o, v) ->
            assertEquals(o.lat, v.lat, 1e-5)
            assertEquals(o.lon, v.lon, 1e-5)
        }
    }

    @Test
    fun `una polilinea truncada o con caracteres raros falla`() {
        assertTrue(Polilinea.decodificar("").isEmpty())
        val truncada = Polilinea.codificar(listOf(PuntoGeo(10.0, 10.0))).dropLast(1)
        assertTrue(runCatching { Polilinea.decodificar(truncada) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { Polilinea.decodificar("\u0001\u0002") }.exceptionOrNull() is IllegalArgumentException)
    }
}
