package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.domain.tramos.AmigoFantasma
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.domain.tramos.ResultadoCrono
import app.trombito.rallycopilot.domain.tramos.SubtramoVivo
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.domain.tramos.TramoCronometrado
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.PosicionFantasma
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.geojson.Point

class CapaFantasmaTest {
    private val fantasma = PosicionFantasma(PuntoGeo(39.7, 2.9), 135.0, 1_200.0)

    private fun crono(
        fantasma: PosicionFantasma? = this.fantasma,
        media: PosicionFantasma? = null,
        tramo: Boolean = true,
        mejor: Boolean = true,
        resultado: ResultadoCrono? = null,
    ) = CronoEnCurso(
        tramo = if (tramo) TramoCronometrado("t1", null, 4_000.0, 3_990.0, emptyList(), emptyList()) else null,
        transcurridoMs = 60_000L,
        actualizadoEnMs = 1L,
        hayMejorPasada = mejor,
        resultado = resultado,
        fantasmas =
            listOfNotNull(
                fantasma?.let { FantasmaEnCurso(TipoFantasma.RECORD, it) },
                media?.let { FantasmaEnCurso(TipoFantasma.MEDIA, it) },
            ),
    )

    @Test
    fun `sin fantasmas la fuente esta vacia`() {
        assertTrue(fantasmasGeoJson(emptyList()).features().orEmpty().isEmpty())
    }

    @Test
    fun `el fantasma es un punto con su rumbo y su tipo`() {
        val features = fantasmasGeoJson(listOf(FantasmaEnCurso(TipoFantasma.RECORD, fantasma))).features().orEmpty()
        assertEquals(1, features.size)
        val punto = features.single().geometry() as Point
        assertEquals(2.9, punto.longitude(), 0.0)
        assertEquals(39.7, punto.latitude(), 0.0)
        assertEquals(135.0, features.single().getNumberProperty(PROPIEDAD_RUMBO_FANTASMA).toDouble(), 0.0)
        assertEquals(VALOR_TIPO_RECORD, features.single().getStringProperty(PROPIEDAD_TIPO_FANTASMA))
    }

    @Test
    fun `record y media son dos features con su tipo y el record se dibuja encima`() {
        val media = PosicionFantasma(PuntoGeo(39.69, 2.89), 130.0, 1_100.0)
        val features =
            fantasmasGeoJson(
                listOf(FantasmaEnCurso(TipoFantasma.RECORD, fantasma), FantasmaEnCurso(TipoFantasma.MEDIA, media)),
            ).features().orEmpty()
        assertEquals(2, features.size)
        val (delRecord, delMedia) = features
        assertEquals(VALOR_TIPO_RECORD, delRecord.getStringProperty(PROPIEDAD_TIPO_FANTASMA))
        assertEquals(VALOR_TIPO_MEDIA, delMedia.getStringProperty(PROPIEDAD_TIPO_FANTASMA))
        assertEquals(39.69, (delMedia.geometry() as Point).latitude(), 0.0)
        assertEquals(130.0, delMedia.getNumberProperty(PROPIEDAD_RUMBO_FANTASMA).toDouble(), 0.0)
        assertTrue(
            delRecord.getNumberProperty(PROPIEDAD_ORDEN_FANTASMA).toInt() >
                delMedia.getNumberProperty(PROPIEDAD_ORDEN_FANTASMA).toInt(),
        )
    }

    @Test
    fun `dos fantasmas se deslizan juntos solo si son los mismos tipos y no saltan`() {
        val record = FantasmaEnCurso(TipoFantasma.RECORD, pos(39.700, 2.900, 90.0, 1_000.0))
        val media = FantasmaEnCurso(TipoFantasma.MEDIA, pos(39.690, 2.890, 90.0, 900.0))
        val recordDespues = FantasmaEnCurso(TipoFantasma.RECORD, pos(39.701, 2.900, 90.0, 1_010.0))
        val mediaDespues = FantasmaEnCurso(TipoFantasma.MEDIA, pos(39.691, 2.890, 90.0, 910.0))
        assertTrue(puedeAnimarFantasmas(listOf(record, media), listOf(recordDespues, mediaDespues)))
        // Sin partida, con otro número de fantasmas o con un salto grande: de golpe.
        assertFalse(puedeAnimarFantasmas(emptyList(), listOf(record)))
        assertFalse(puedeAnimarFantasmas(listOf(record, media), listOf(recordDespues)))
        val salto = FantasmaEnCurso(TipoFantasma.MEDIA, pos(39.700, 2.890, 90.0, 1_900.0))
        assertFalse(puedeAnimarFantasmas(listOf(record, media), listOf(recordDespues, salto)))
        val medio = interpolarFantasmas(listOf(record, media), listOf(recordDespues, mediaDespues), 0.5)
        assertEquals(listOf(TipoFantasma.RECORD, TipoFantasma.MEDIA), medio.map { it.tipo })
        assertEquals(39.7005, medio[0].posicion.punto.lat, 1e-9)
        assertEquals(39.6905, medio[1].posicion.punto.lat, 1e-9)
    }

    private fun pos(
        lat: Double,
        lon: Double,
        rumbo: Double,
        dist: Double = 0.0,
    ) = PosicionFantasma(PuntoGeo(lat, lon), rumbo, dist)

    @Test
    fun `la interpolacion pasa por los extremos y por el punto medio`() {
        val a = pos(39.700, 2.900, 90.0, 1_000.0)
        val b = pos(39.702, 2.904, 100.0, 1_020.0)
        assertEquals(a, interpolarFantasma(a, b, 0.0))
        assertEquals(b, interpolarFantasma(a, b, 1.0))
        val medio = interpolarFantasma(a, b, 0.5)
        assertEquals(39.701, medio.punto.lat, 1e-9)
        assertEquals(2.902, medio.punto.lon, 1e-9)
        assertEquals(95.0, medio.rumboGrados, 1e-9)
        assertEquals(1_010.0, medio.distanciaM, 1e-9)
    }

    @Test
    fun `la fraccion se acota a cero y uno`() {
        val a = pos(39.700, 2.900, 90.0)
        val b = pos(39.702, 2.904, 100.0)
        assertEquals(a, interpolarFantasma(a, b, -0.5))
        assertEquals(b, interpolarFantasma(a, b, 1.5))
    }

    @Test
    fun `el rumbo gira por el camino corto cruzando el norte`() {
        val a = pos(39.7, 2.9, 350.0)
        val b = pos(39.7, 2.9, 10.0)
        assertEquals(0.0, interpolarFantasma(a, b, 0.5).rumboGrados, 1e-9)
        assertEquals(355.0, interpolarFantasma(a, b, 0.25).rumboGrados, 1e-9)
        assertEquals(5.0, interpolarFantasma(a, b, 0.75).rumboGrados, 1e-9)
        // Y a la inversa: de 10° a 350° baja pasando por 0°.
        assertEquals(0.0, interpolarFantasma(b, a, 0.5).rumboGrados, 1e-9)
        assertTrue(interpolarFantasma(b, a, 0.3).rumboGrados in 0.0..360.0)
    }

    @Test
    fun `un avance normal se anima y un salto de mas de 200 m no`() {
        val a = pos(39.7, 2.9, 0.0)
        // 0,001° de latitud son ~111 m; 0,003° son ~334 m.
        assertTrue(debeAnimarFantasma(a, pos(39.701, 2.9, 0.0)))
        assertFalse(debeAnimarFantasma(a, pos(39.703, 2.9, 0.0)))
    }

    @Test
    fun `el limitador deja pasar un fotograma cada 66 ms y siempre el primero y el ultimo`() {
        val limitador = LimitadorFotogramas(INTERVALO_MIN_FOTOGRAMA_MS)
        assertEquals(66L, INTERVALO_MIN_FOTOGRAMA_MS)
        assertTrue(limitador.admite(0))
        assertFalse(limitador.admite(16))
        assertFalse(limitador.admite(65))
        assertTrue(limitador.admite(66))
        assertFalse(limitador.admite(100))
        assertTrue(limitador.admite(132))
        // El último pasa aunque esté pegado al anterior.
        assertTrue(limitador.admite(140, ultimo = true))
        assertFalse(limitador.admite(150))
    }

    @Test
    fun `a 60 fps en un segundo se envian como mucho 17 actualizaciones`() {
        val limitador = LimitadorFotogramas(INTERVALO_MIN_FOTOGRAMA_MS)
        val enviados = (0..60).count { limitador.admite(it * 1_000L / 60, ultimo = it == 60) }
        assertTrue("enviados: $enviados", enviados in 2..17)
    }

    @Test
    fun `la capa es translucida pero bien visible`() {
        assertEquals(0.75f, OPACIDAD_FANTASMA, 0f)
    }

    @Test
    fun `con tramo vivo y mejor pasada el mapa recibe el fantasma`() {
        assertEquals(listOf(FantasmaEnCurso(TipoFantasma.RECORD, fantasma)), fantasmasDelCrono(crono()))
    }

    @Test
    fun `con media el mapa recibe record y media`() {
        val media = PosicionFantasma(PuntoGeo(39.69, 2.89), 130.0, 1_100.0)
        val recibidos = fantasmasDelCrono(crono(media = media))
        assertEquals(listOf(TipoFantasma.RECORD, TipoFantasma.MEDIA), recibidos.map { it.tipo })
        assertEquals(media, recibidos.last().posicion)
    }

    @Test
    fun `sin cronometro, sin tramo, sin mejor pasada o tras la meta no hay fantasma`() {
        assertTrue(fantasmasDelCrono(null).isEmpty())
        assertTrue(fantasmasDelCrono(crono(tramo = false)).isEmpty())
        assertTrue(fantasmasDelCrono(crono(mejor = false)).isEmpty())
        assertTrue(fantasmasDelCrono(crono(resultado = ResultadoCrono(150_000L, -800L, true, 150_800L))).isEmpty())
        assertTrue(fantasmasDelCrono(crono(fantasma = null)).isEmpty())
    }

    private fun cronoConSubtramo(
        deltaMs: Long? = -1_500L,
        fantasma: PosicionFantasma? = this.fantasma,
        resultado: ResultadoCrono? = null,
    ) = CronoEnCurso(
        tramo = null,
        transcurridoMs = 60_000L,
        actualizadoEnMs = 1L,
        resultado = resultado,
        subtramo = SubtramoVivo(1_500.0, deltaMs, 52_000L, fantasma = fantasma),
    )

    @Test
    fun `con un subtramo vivo y referencia el mapa recibe el fantasma del subtramo`() {
        assertEquals(listOf(FantasmaEnCurso(TipoFantasma.RECORD, fantasma)), fantasmasDelCrono(cronoConSubtramo()))
    }

    @Test
    fun `un subtramo sin referencia, sin fantasma o ya con resultado no lo tiene`() {
        assertTrue(fantasmasDelCrono(cronoConSubtramo(deltaMs = null)).isEmpty())
        assertTrue(fantasmasDelCrono(cronoConSubtramo(fantasma = null)).isEmpty())
        val meta = ResultadoCrono(150_000L, -800L, true, 150_800L)
        assertTrue(fantasmasDelCrono(cronoConSubtramo(resultado = meta)).isEmpty())
    }

    @Test
    fun `con tramo y subtramo a la vez manda el fantasma del tramo`() {
        val delTramo = PosicionFantasma(PuntoGeo(39.8, 2.8), 10.0, 300.0)
        val ambos = crono(fantasma = delTramo).copy(subtramo = cronoConSubtramo().subtramo)
        assertEquals(listOf(FantasmaEnCurso(TipoFantasma.RECORD, delTramo)), fantasmasDelCrono(ambos))
    }

    // --- Fantasma de un amigo ----------------------------------------------------------------------------------------

    private val azul = 0xFF3366CC.toInt()
    private val rojo = 0xFFCC3333.toInt()

    private fun amigo(
        autor: String = "bbbbbbbbbbbbbbbb",
        nombre: String = "Pep",
        color: Int = azul,
        posicion: PosicionFantasma = PosicionFantasma(PuntoGeo(39.69, 2.89), 130.0, 1_100.0),
    ) = FantasmaEnCurso(TipoFantasma.AMIGO, posicion, AmigoFantasma(autor, nombre, color))

    @Test
    fun `el amigo es un punto con su tipo, su icono por color y su nombre, y se dibuja encima del record`() {
        val delAmigo = amigo()
        val features =
            fantasmasGeoJson(listOf(FantasmaEnCurso(TipoFantasma.RECORD, fantasma), delAmigo)).features().orEmpty()
        val (record, conAmigo) = features
        assertEquals(VALOR_TIPO_AMIGO, conAmigo.getStringProperty(PROPIEDAD_TIPO_FANTASMA))
        assertEquals("Pep", conAmigo.getStringProperty(PROPIEDAD_NOMBRE_FANTASMA))
        assertEquals(nombreImagenFantasma(delAmigo), conAmigo.getStringProperty(PROPIEDAD_ICONO_FANTASMA))
        assertEquals(130.0, conAmigo.getNumberProperty(PROPIEDAD_RUMBO_FANTASMA).toDouble(), 0.0)
        assertFalse(record.hasProperty(PROPIEDAD_NOMBRE_FANTASMA))
        assertTrue(
            conAmigo.getNumberProperty(PROPIEDAD_ORDEN_FANTASMA).toInt() >
                record.getNumberProperty(PROPIEDAD_ORDEN_FANTASMA).toInt(),
        )
    }

    @Test
    fun `cada tipo y cada color de amigo tiene su propio icono`() {
        val iconos =
            listOf(
                nombreImagenFantasma(FantasmaEnCurso(TipoFantasma.RECORD, fantasma)),
                nombreImagenFantasma(FantasmaEnCurso(TipoFantasma.MEDIA, fantasma)),
                nombreImagenFantasma(amigo(color = azul)),
                nombreImagenFantasma(amigo(color = rojo)),
            )
        assertEquals(4, iconos.toSet().size)
        assertEquals(nombreImagenFantasma(amigo(autor = "otro", color = azul)), nombreImagenFantasma(amigo()))
    }

    @Test
    fun `el amigo se desliza solo si es el mismo amigo y no salta`() {
        val antes = amigo(posicion = PosicionFantasma(PuntoGeo(39.690, 2.890), 90.0, 1_000.0))
        val despues = amigo(posicion = PosicionFantasma(PuntoGeo(39.691, 2.890), 90.0, 1_010.0))
        assertTrue(puedeAnimarFantasmas(listOf(antes), listOf(despues)))
        val otroAmigo = despues.copy(amigo = AmigoFantasma("otro", "Ana", rojo))
        assertFalse(puedeAnimarFantasmas(listOf(antes), listOf(otroAmigo)))
        val medio = interpolarFantasmas(listOf(antes), listOf(despues), 0.5).single()
        assertEquals(TipoFantasma.AMIGO, medio.tipo)
        assertEquals("Pep", medio.amigo?.nombre)
        assertEquals(39.6905, medio.posicion.punto.lat, 1e-9)
    }

    @Test
    fun `el amigo se suma a los fantasmas del tramo y se dibuja el ultimo`() {
        val delTramo = listOf(FantasmaEnCurso(TipoFantasma.RECORD, fantasma))
        val delAmigo = amigo()
        assertEquals(delTramo + delAmigo, fantasmasConAmigo(delTramo, delAmigo))
        assertEquals(delTramo, fantasmasConAmigo(delTramo, null))
        assertEquals(listOf(delAmigo), fantasmasConAmigo(emptyList(), delAmigo))
    }

    @Test
    fun `el bocadillo del amigo lleva su color en el nombre de la imagen`() {
        val azulCharla = CharlaEnMapa(TipoFantasma.AMIGO, "¡Vamos! —Pep", null, azul)
        val rojaCharla = azulCharla.copy(color = rojo)
        assertTrue(nombreImagenCharla(azulCharla) != nombreImagenCharla(rojaCharla))
        assertEquals(azul, colorDeFantasma(TipoFantasma.AMIGO, azul))
        assertEquals(COLOR_FANTASMA_RECORD, colorDeFantasma(TipoFantasma.RECORD, azul))
    }

    @Test
    fun `el tinte del amigo sigue a su color y los tres canales quedan por encima de un minimo`() {
        val (r, g, b) = tinteDe(TipoFantasma.AMIGO, rojo)
        assertTrue(r > g && r > b)
        assertTrue(listOf(r, g, b).all { it >= 0.35f })
        val (r2, g2, b2) = tinteDe(TipoFantasma.AMIGO, azul)
        assertTrue(b2 > r2 && b2 > g2)
        assertEquals(listOf(1.25f, 1.0f, 0.35f), tinteDe(TipoFantasma.RECORD, azul))
    }
}
