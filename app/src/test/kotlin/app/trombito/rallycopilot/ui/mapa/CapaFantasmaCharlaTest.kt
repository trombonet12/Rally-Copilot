package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.domain.tramos.AmigoFantasma
import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.PosicionFantasma
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.geojson.Point

/** La propiedad del antiguo rótulo fijo sobre cada flecha: ya no existe, solo hay tarjeta al tocar. */
internal const val ROTULO_FIJO_ANTIGUO = "rotulo"

class CapaFantasmaCharlaTest {
    private val record = FantasmaEnCurso(TipoFantasma.RECORD, PosicionFantasma(PuntoGeo(39.70, 2.90), 90.0, 500.0))
    private val media = FantasmaEnCurso(TipoFantasma.MEDIA, PosicionFantasma(PuntoGeo(39.69, 2.89), 90.0, 450.0))

    @Test
    fun `sin charla ningun punto lleva bocadillo`() {
        val features = fantasmasGeoJson(listOf(record, media)).features().orEmpty()
        assertEquals(2, features.size)
        assertTrue(features.all { !it.hasProperty(PROPIEDAD_CHARLA_FANTASMA) })
    }

    @Test
    fun `el bocadillo va solo en el punto del fantasma que habla`() {
        val charla = CharlaEnMapa(TipoFantasma.MEDIA, "¡Vamos allá, campeón!")
        val features = fantasmasGeoJson(listOf(record, media), charla).features().orEmpty()
        assertEquals(2, features.size)
        val (delRecord, delMedia) = features
        assertFalse(delRecord.hasProperty(PROPIEDAD_CHARLA_FANTASMA))
        assertEquals(nombreImagenCharla(charla), delMedia.getStringProperty(PROPIEDAD_CHARLA_FANTASMA))
        assertEquals(VALOR_TIPO_MEDIA, delMedia.getStringProperty(PROPIEDAD_TIPO_FANTASMA))
    }

    @Test
    fun `sin el fantasma pero con ancla el bocadillo es un punto suelto sin icono`() {
        val charla = CharlaEnMapa(TipoFantasma.RECORD, "Hasta luego, pringao.", PuntoGeo(39.75, 2.95))
        val features = fantasmasGeoJson(emptyList(), charla).features().orEmpty()
        assertEquals(1, features.size)
        val punto = features.single()
        assertEquals(2.95, (punto.geometry() as Point).longitude(), 0.0)
        assertEquals(nombreImagenCharla(charla), punto.getStringProperty(PROPIEDAD_CHARLA_FANTASMA))
        assertFalse(punto.hasProperty(PROPIEDAD_TIPO_FANTASMA))
    }

    @Test
    fun `sin fantasma ni ancla no hay nada que pintar`() {
        val charla = CharlaEnMapa(TipoFantasma.RECORD, "Hola", null)
        assertTrue(fantasmasGeoJson(emptyList(), charla).features().orEmpty().isEmpty())
    }

    @Test
    fun `con el fantasma presente no se duplica el bocadillo con el ancla`() {
        val charla = CharlaEnMapa(TipoFantasma.RECORD, "Aparta, que tengo prisa.", PuntoGeo(39.8, 2.8))
        assertEquals(1, fantasmasGeoJson(listOf(record), charla).features().orEmpty().size)
    }

    @Test
    fun `la imagen cambia con el texto y con el fantasma`() {
        val a = CharlaEnMapa(TipoFantasma.RECORD, "Uno")
        assertNotEquals(nombreImagenCharla(a), nombreImagenCharla(a.copy(texto = "Dos")))
        assertNotEquals(nombreImagenCharla(a), nombreImagenCharla(a.copy(tipo = TipoFantasma.MEDIA)))
        assertEquals(nombreImagenCharla(a), nombreImagenCharla(a.copy(ancla = PuntoGeo(1.0, 1.0))))
        assertNull(a.ancla)
    }

    @Test
    fun `el bocadillo es de 16 sp con sitio para tres lineas y no se sale de la pantalla`() {
        assertEquals(16f, TEXTO_GLOBO_SP, 0f)
        assertEquals(3, LINEAS_GLOBO)
        assertTrue(ANCHO_MAXIMO_GLOBO_DP in 200f..300f)
    }

    @Test
    fun `con rotulos cada fantasma lleva su inicial, su rotulo y los datos de la tarjeta`() {
        val rotuloRecord = RotuloMarcador("Récord", 62, 120.0, 4.3, "62 km/h · +120 m", "R")
        val rotuloMedia = RotuloMarcador("Media", null, null, null, "", "M")
        val rotulos = mapOf(claveFantasma(record) to rotuloRecord, claveFantasma(media) to rotuloMedia)
        val (delRecord, delMedia) = fantasmasGeoJson(listOf(record, media), null, rotulos).features().orEmpty()
        assertEquals("R", delRecord.getStringProperty(PROPIEDAD_INICIAL))
        // No hay rótulo fijo: el nombre, la velocidad y la distancia salen solo al tocar (los datos de la tarjeta).
        assertFalse(delRecord.hasProperty(ROTULO_FIJO_ANTIGUO))
        assertEquals(62, delRecord.getNumberProperty(PROPIEDAD_KMH).toInt())
        assertEquals(COLOR_FANTASMA_RECORD, delRecord.getNumberProperty(PROPIEDAD_COLOR_MARCADOR).toInt())
        assertEquals("M", delMedia.getStringProperty(PROPIEDAD_INICIAL))
        assertEquals(COLOR_FANTASMA_MEDIA, delMedia.getNumberProperty(PROPIEDAD_COLOR_MARCADOR).toInt())
        assertFalse(delMedia.hasProperty(ROTULO_FIJO_ANTIGUO))
    }

    @Test
    fun `un punto suelto de bocadillo no lleva datos de marcador`() {
        val charla = CharlaEnMapa(TipoFantasma.RECORD, "Hasta luego.", PuntoGeo(39.75, 2.95))
        val rotulos = mapOf(claveFantasma(record) to RotuloMarcador("Récord", 1, null, null, "1 km/h", "R"))
        val suelto = fantasmasGeoJson(emptyList(), charla, rotulos).features().orEmpty().single()
        assertFalse(suelto.hasProperty(PROPIEDAD_INICIAL))
        assertFalse(suelto.hasProperty(ROTULO_FIJO_ANTIGUO))
    }

    @Test
    fun `ningun fantasma lleva rotulo fijo sin tocar ni cuando habla, y la tarjeta sigue teniendo sus datos`() {
        val amigo = FantasmaEnCurso(TipoFantasma.AMIGO, record.posicion, AmigoFantasma("a", "Pep", 0xFF3366CC.toInt()))
        val fantasmas = listOf(record, media, amigo)
        val rotulos =
            fantasmas.associate {
                claveFantasma(it) to RotuloMarcador("Título", 62, 120.0, 4.3, "62 km/h · +120 m", "T")
            }
        val habla = CharlaEnMapa(TipoFantasma.AMIGO, "¡Vamos! —Pep", autor = "a")
        for (charla in listOf<CharlaEnMapa?>(null, habla)) {
            val features = fantasmasGeoJson(fantasmas, charla, rotulos).features().orEmpty()
            assertEquals(3, features.size)
            features.forEach {
                assertFalse(it.hasProperty(ROTULO_FIJO_ANTIGUO))
                // Lo necesario para la tarjeta que sale al tocar sigue en cada flecha.
                assertTrue(it.hasProperty(PROPIEDAD_TITULO))
                assertTrue(it.hasProperty(PROPIEDAD_KMH))
                assertTrue(it.hasProperty(PROPIEDAD_DISTANCIA_M))
                assertTrue(it.hasProperty(PROPIEDAD_CLAVE))
            }
        }
    }

    @Test
    fun `las claves distinguen el tipo y, en el amigo, quien es`() {
        val amigo = { autor: String ->
            FantasmaEnCurso(TipoFantasma.AMIGO, record.posicion, AmigoFantasma(autor, "X", 1))
        }
        assertNotEquals(claveFantasma(record), claveFantasma(media))
        assertNotEquals(claveFantasma(amigo("a")), claveFantasma(amigo("b")))
        assertEquals(claveFantasma(amigo("a")), claveFantasma(amigo("a")))
    }
}
