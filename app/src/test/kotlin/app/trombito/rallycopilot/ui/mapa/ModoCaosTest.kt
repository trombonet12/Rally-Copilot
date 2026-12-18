package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.domain.tramos.AmigoFantasma
import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.PosicionFantasma
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.geojson.Point

class ModoCaosTest {
    private val posicion = PosicionFantasma(PuntoGeo(39.70, 2.90), 90.0, 500.0)

    @Test
    fun `cinco toques en menos de dos segundos completan la serie`() {
        val detector = DetectorToquesRapidos()
        assertFalse(detector.toque(0L))
        assertFalse(detector.toque(400L))
        assertFalse(detector.toque(800L))
        assertFalse(detector.toque(1_200L))
        assertTrue(detector.toque(1_999L))
    }

    @Test
    fun `el quinto toque a los dos segundos justos ya no cuenta`() {
        val detector = DetectorToquesRapidos()
        listOf(0L, 500L, 1_000L, 1_500L).forEach { assertFalse(detector.toque(it)) }
        assertFalse(detector.toque(2_000L))
    }

    @Test
    fun `toques lentos nunca completan la serie`() {
        val detector = DetectorToquesRapidos()
        assertTrue((0 until 20).none { detector.toque(it * 800L) })
    }

    @Test
    fun `tras completar la serie hay que empezar otra`() {
        val detector = DetectorToquesRapidos()
        assertTrue((0 until 5).map { detector.toque(it * 100L) }.last())
        assertFalse(detector.toque(600L))
        assertFalse(detector.toque(700L))
        assertFalse(detector.toque(800L))
        assertFalse(detector.toque(900L))
        assertTrue(detector.toque(1_000L))
    }

    @Test
    fun `una pausa larga en medio reinicia la cuenta`() {
        val detector = DetectorToquesRapidos()
        listOf(0L, 100L, 200L).forEach { detector.toque(it) }
        assertFalse(detector.toque(5_000L))
        assertFalse(detector.toque(5_100L))
        assertFalse(detector.toque(5_200L))
        assertFalse(detector.toque(5_300L))
        assertTrue(detector.toque(5_400L))
    }

    @Test
    fun `un reloj que retrocede invalida los toques anotados`() {
        val detector = DetectorToquesRapidos()
        listOf(1_000L, 1_100L, 1_200L, 1_300L).forEach { detector.toque(it) }
        assertFalse(detector.toque(10L))
    }

    @Test
    fun `reiniciar vacia la cuenta`() {
        val detector = DetectorToquesRapidos()
        listOf(0L, 100L, 200L, 300L).forEach { detector.toque(it) }
        detector.reiniciar()
        assertFalse(detector.toque(400L))
    }

    @Test
    fun `el toque cuenta como sobre el coche dentro del radio`() {
        assertTrue(tocaElPuck(100f, 100f, 110f, 100f, 28f))
        assertTrue(tocaElPuck(100f, 100f, 100f, 128f, 28f))
        assertFalse(tocaElPuck(100f, 100f, 150f, 100f, 28f))
    }

    private fun filtro(
        sobre: Boolean = true,
        toques: MutableList<Unit> = mutableListOf(),
    ) = FiltroToquesPuck({ _, _ -> sobre }, { toques += Unit }, holguraPx = 8f)

    @Test
    fun `un toque corto sobre el coche se avisa y el primero llega al mapa`() {
        val toques = mutableListOf<Unit>()
        val f = filtro(toques = toques)
        assertFalse(f.abajo(100f, 100f, 1_000L))
        assertFalse(f.arriba(1_080L))
        assertEquals(1, toques.size)
    }

    @Test
    fun `el segundo toque seguido no llega al mapa para que no haga zoom pero cuenta`() {
        val toques = mutableListOf<Unit>()
        val f = filtro(toques = toques)
        f.abajo(100f, 100f, 1_000L)
        f.arriba(1_080L)
        assertTrue(f.abajo(100f, 100f, 1_200L))
        assertTrue(f.mueve(101f, 100f))
        assertTrue(f.arriba(1_280L))
        assertEquals(2, toques.size)
    }

    @Test
    fun `cinco toques rapidos se cuentan los cinco y solo el primero llega al mapa`() {
        val toques = mutableListOf<Unit>()
        val f = filtro(toques = toques)
        val consumidos =
            (0 until 5).map { i ->
                val t = 1_000L + i * 250L
                val consumido = f.abajo(100f, 100f, t)
                f.arriba(t + 60L)
                consumido
            }
        assertEquals(listOf(false, true, true, true, true), consumidos)
        assertEquals(5, toques.size)
    }

    @Test
    fun `un toque lento o con arrastre no cuenta`() {
        val toques = mutableListOf<Unit>()
        val f = filtro(toques = toques)
        f.abajo(100f, 100f, 0L)
        f.arriba(600L)
        f.abajo(100f, 100f, 2_000L)
        f.mueve(140f, 100f)
        f.arriba(2_050L)
        assertTrue(toques.isEmpty())
    }

    @Test
    fun `lejos del coche no cuenta ni se consume nada`() {
        val toques = mutableListOf<Unit>()
        val f = filtro(sobre = false, toques = toques)
        assertFalse(f.abajo(100f, 100f, 0L))
        f.arriba(50L)
        assertFalse(f.abajo(100f, 100f, 100L))
        f.arriba(150L)
        assertTrue(toques.isEmpty())
    }

    @Test
    fun `tras una pausa el siguiente toque vuelve a llegar al mapa`() {
        val f = filtro()
        f.abajo(100f, 100f, 0L)
        f.arriba(50L)
        assertFalse(f.abajo(100f, 100f, 2_000L))
    }

    @Test
    fun `un gesto cancelado o con segundo dedo no cuenta`() {
        val toques = mutableListOf<Unit>()
        val f = filtro(toques = toques)
        f.abajo(100f, 100f, 0L)
        f.cancela()
        f.arriba(50L)
        assertTrue(toques.isEmpty())
    }

    @Test
    fun `la paleta tiene doce colores distintos y numera desde uno`() {
        assertEquals(MAX_FANTASMAS_CAOS, PALETA_CAOS.size)
        assertEquals(PALETA_CAOS.size, PALETA_CAOS.toSet().size)
        assertEquals(PALETA_CAOS[0], colorCaos(1))
        assertEquals(PALETA_CAOS[11], colorCaos(12))
        // Pasado el tope da la vuelta en vez de fallar.
        assertEquals(PALETA_CAOS[0], colorCaos(13))
    }

    @Test
    fun `un fantasma del caos lleva su numero y su color como si fuera un amigo`() {
        val f = fantasmaCaos(3, posicion)
        assertEquals(TipoFantasma.AMIGO, f.tipo)
        assertEquals("3", f.amigo?.nombre)
        assertEquals(colorCaos(3), f.amigo?.color)
        assertEquals(3, numeroCaos(f))
        assertEquals(12, numeroCaos(fantasmaCaos(12, posicion)))
    }

    @Test
    fun `un amigo de verdad o el record no son del caos`() {
        val amigo = FantasmaEnCurso(TipoFantasma.AMIGO, posicion, AmigoFantasma("a1b2", "Pep", 0xFF00FF00.toInt()))
        assertNull(numeroCaos(amigo))
        assertNull(numeroCaos(FantasmaEnCurso(TipoFantasma.RECORD, posicion)))
    }

    @Test
    fun `cada fantasma del caos se distingue por su clave y su imagen`() {
        val a = fantasmaCaos(1, posicion)
        val b = fantasmaCaos(2, posicion)
        assertTrue(claveFantasma(a) != claveFantasma(b))
        assertTrue(nombreImagenFantasma(a) != nombreImagenFantasma(b))
    }

    @Test
    fun `con el caos activo se pintan sus fantasmas y los amigos pero no el record ni la media`() {
        val record = FantasmaEnCurso(TipoFantasma.RECORD, posicion)
        val media = FantasmaEnCurso(TipoFantasma.MEDIA, posicion)
        val amigo = FantasmaEnCurso(TipoFantasma.AMIGO, posicion, AmigoFantasma("a1b2", "Pep", 1))
        val caos = listOf(fantasmaCaos(1, posicion), fantasmaCaos(2, posicion))
        val estado = EstadoCaos(activo = true, fantasmas = caos)
        assertEquals(caos + amigo, estado.fantasmasVisibles(listOf(record, media, amigo)))
        assertEquals(listOf(record, media), EstadoCaos().fantasmasVisibles(listOf(record, media)))
    }

    @Test
    fun `la charla visible es el coro con el caos y la normal sin el`() {
        val normal = CharlaEnMapa(TipoFantasma.RECORD, "Hola")
        val coro = CharlaEnMapa.deCaos(listOf(ParlaCaos(1, "¡Hey!")))
        assertEquals(coro, EstadoCaos(activo = true, charla = coro).charlaVisible(normal))
        assertEquals(normal, EstadoCaos().charlaVisible(normal))
        assertNull(CharlaEnMapa.deCaos(emptyList()))
    }

    @Test
    fun `el coro pone un bocadillo en cada fantasma que habla y no en los demas`() {
        val uno = fantasmaCaos(1, posicion)
        val dos = fantasmaCaos(2, posicion)
        val tres = fantasmaCaos(3, posicion)
        val coro = CharlaEnMapa.deCaos(listOf(ParlaCaos(1, "¡Hey!"), ParlaCaos(3, "¡Que te pillo!")))
        val (a, b, c) = fantasmasGeoJson(listOf(uno, dos, tres), coro).features().orEmpty()
        assertEquals(nombreImagenParla(ParlaCaos(1, "¡Hey!")), a.getStringProperty(PROPIEDAD_CHARLA_FANTASMA))
        assertFalse(b.hasProperty(PROPIEDAD_CHARLA_FANTASMA))
        assertEquals(nombreImagenParla(ParlaCaos(3, "¡Que te pillo!")), c.getStringProperty(PROPIEDAD_CHARLA_FANTASMA))
    }

    @Test
    fun `el coro no genera un bocadillo suelto ni uno en los amigos de verdad`() {
        val amigo = FantasmaEnCurso(TipoFantasma.AMIGO, posicion, AmigoFantasma("a1b2", "Pep", 1))
        val coro = CharlaEnMapa.deCaos(listOf(ParlaCaos(1, "¡Hey!")))
        val features = fantasmasGeoJson(listOf(amigo), coro).features().orEmpty()
        assertEquals(1, features.size)
        assertFalse(features.single().hasProperty(PROPIEDAD_CHARLA_FANTASMA))
        assertEquals(2.9, (features.single().geometry() as Point).longitude(), 0.0)
    }

    @Test
    fun `con varios miembros solo habla el suyo`() {
        val pep = FantasmaEnCurso(TipoFantasma.AMIGO, posicion, AmigoFantasma("aaaa", "Pep", 1))
        val ana = FantasmaEnCurso(TipoFantasma.AMIGO, posicion, AmigoFantasma("bbbb", "Ana", 2))
        val charla = CharlaEnMapa(TipoFantasma.AMIGO, "¡Te espero!", color = 2, autor = "bbbb")
        val (delPep, delAna) = fantasmasGeoJson(listOf(pep, ana), charla).features().orEmpty()
        assertFalse(delPep.hasProperty(PROPIEDAD_CHARLA_FANTASMA))
        assertEquals(nombreImagenCharla(charla), delAna.getStringProperty(PROPIEDAD_CHARLA_FANTASMA))
    }
}
