package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.SegmentoExploracion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapaExploracionTest {
    private fun linea(
        norte: Double,
        largo: Int = 3,
    ) = (0 until largo).map { PuntoGeo(39.6 + norte / 1_000.0, 2.9 + it / 1_000.0) }

    private fun segmentos(n: Int) = (0 until n).map { SegmentoExploracion(it, 100L + it, linea(it.toDouble())) }

    private val candidatas =
        listOf(
            CandidataExploracion("rapida", TipoCandidata.RAPIDA, linea(1.0)),
            CandidataExploracion("curvas", TipoCandidata.VARIANTE, linea(2.0)),
            CandidataExploracion("tu-camino", TipoCandidata.TU_CAMINO, linea(3.0)),
        )

    private fun LineaTiempoExploracion.tipos(ahora: Long) = fotograma(ahora).lineas.map { it.tipo }

    @Test
    fun `sin nada que enseñar el fotograma esta vacio y quieto`() {
        val tiempo = LineaTiempoExploracion()
        tiempo.entrar(EntradaExploracion.VACIA, 0L)
        val f = tiempo.fotograma(500L)
        assertTrue(f.lineas.isEmpty())
        assertFalse(f.animando)
        assertFalse(f.pulsando)
    }

    @Test
    fun `los segmentos aparecen en orden durante el revelado`() {
        val tiempo = LineaTiempoExploracion()
        tiempo.entrar(EntradaExploracion(calculando = true, segmentos = segmentos(100)), 1_000L)
        val alPrincipio = tiempo.fotograma(1_000L + 200L).lineas.map { it.clave }
        val aMedias = tiempo.fotograma(1_000L + 800L).lineas.map { it.clave }
        val alFinal = tiempo.fotograma(1_000L + REVELADO_MIN_MS + 100L).lineas.map { it.clave }
        assertTrue(alPrincipio.size < aMedias.size)
        assertTrue(aMedias.size < alFinal.size)
        assertEquals((0 until 100).toList(), alFinal)
        // Siempre los primeros, nunca saltándose uno.
        assertEquals((0 until aMedias.size).toList(), aMedias)
    }

    @Test
    fun `el revelado dura entre 1,5 y 2,5 segundos`() {
        val poco = LineaTiempoExploracion()
        poco.entrar(EntradaExploracion(calculando = true, segmentos = segmentos(5)), 0L)
        assertEquals(5, poco.fotograma(REVELADO_MIN_MS + 10L).lineas.size)
        val mucho = LineaTiempoExploracion()
        mucho.entrar(EntradaExploracion(calculando = true, segmentos = segmentos(900)), 0L)
        assertTrue(mucho.fotograma(REVELADO_MAX_MS - 100L).lineas.size < 900)
        assertEquals(900, mucho.fotograma(REVELADO_MAX_MS + 10L).lineas.size)
    }

    @Test
    fun `el segmento recien abierto brilla y luego queda tenue`() {
        val tiempo = LineaTiempoExploracion()
        tiempo.entrar(EntradaExploracion(calculando = true, segmentos = segmentos(10)), 0L)
        val primero = 0
        val recien = tiempo.fotograma(APARECE_SEGMENTO_MS + 10L).lineas.single { it.clave == primero }
        val despues = tiempo.fotograma(REVELADO_MIN_MS).lineas.single { it.clave == primero }
        assertTrue(recien.opacidad > despues.opacidad)
        assertEquals(OPACIDAD_TENUE, despues.opacidad, 0.001f)
        assertTrue(tiempo.tipos(REVELADO_MIN_MS).all { it == TipoLinea.EXPLORA })
    }

    @Test
    fun `terminado el revelado el fotograma queda quieto hasta que llegan las candidatas`() {
        val tiempo = LineaTiempoExploracion()
        tiempo.entrar(EntradaExploracion(calculando = true, segmentos = segmentos(20)), 0L)
        assertTrue(tiempo.fotograma(500L).animando)
        assertFalse(tiempo.fotograma(REVELADO_MIN_MS + FRENTE_MS + 10L).animando)
    }

    @Test
    fun `una misma entrada repetida no reinicia la animacion`() {
        val tiempo = LineaTiempoExploracion()
        val entrada = EntradaExploracion(calculando = true, segmentos = segmentos(20))
        tiempo.entrar(entrada, 0L)
        tiempo.entrar(entrada.copy(), 900L)
        assertEquals(20, tiempo.fotograma(REVELADO_MIN_MS + 10L).lineas.size)
    }

    @Test
    fun `sin conectividad no hay exploracion y las candidatas entran solas`() {
        val tiempo = LineaTiempoExploracion()
        tiempo.entrar(EntradaExploracion(calculando = true), 0L)
        assertTrue(tiempo.fotograma(1_000L).lineas.isEmpty())
        tiempo.entrar(EntradaExploracion(candidatas = candidatas), 1_000L)
        val f = tiempo.fotograma(1_000L + 2 * ESCALON_CANDIDATA_MS + APARECE_CANDIDATA_MS)
        assertEquals(3, f.lineas.size)
        assertTrue(f.lineas.all { it.tipo == TipoLinea.CANDIDATA })
        assertEquals(candidatas.map { it.tipo.color }, f.lineas.map { it.color })
    }

    @Test
    fun `las candidatas no salen antes de acabar el revelado y la exploracion se desvanece`() {
        val tiempo = LineaTiempoExploracion()
        tiempo.entrar(EntradaExploracion(calculando = true, segmentos = segmentos(50)), 0L)
        // Valhalla contesta a los 300 ms: las candidatas esperan al final del revelado (1,5 s).
        tiempo.entrar(EntradaExploracion(segmentos = segmentos(50), candidatas = candidatas), 300L)
        assertTrue(tiempo.tipos(1_000L).none { it == TipoLinea.CANDIDATA })
        val entrando = tiempo.fotograma(REVELADO_MIN_MS + ESCALON_CANDIDATA_MS + 50L)
        assertTrue(entrando.lineas.any { it.tipo == TipoLinea.CANDIDATA })
        assertTrue(entrando.lineas.any { it.tipo == TipoLinea.EXPLORA })
        val despues = tiempo.fotograma(REVELADO_MIN_MS + DESVANECE_EXPLORACION_MS + 10L)
        assertTrue(despues.lineas.none { it.tipo == TipoLinea.EXPLORA })
    }

    @Test
    fun `la elegida pasa al rojo de ruta y el resto se desvanece en 600 ms`() {
        val tiempo = LineaTiempoExploracion()
        tiempo.entrar(EntradaExploracion(candidatas = candidatas), 0L)
        tiempo.entrar(EntradaExploracion(candidatas = candidatas, elegida = "curvas"), 100L)
        val inicio = ESPERA_ELECCION_MS
        // Antes de decidir todas se ven con su color.
        val antes = tiempo.fotograma(inicio - 10L)
        assertEquals(3, antes.lineas.size)
        assertTrue(antes.lineas.none { it.tipo == TipoLinea.ELEGIDA })
        // A mitad del desvanecimiento las demás ya son más tenues y la elegida va a su rojo.
        val aMedias = tiempo.fotograma(inicio + DESVANECE_RESTO_MS / 2)
        val elegida = aMedias.lineas.single { it.tipo == TipoLinea.ELEGIDA }
        assertEquals(COLOR_RUTA, elegida.color)
        assertEquals(candidatas[1].puntos, elegida.puntos)
        assertEquals(elegida, aMedias.lineas.last())
        assertTrue(aMedias.lineas.filter { it.tipo == TipoLinea.CANDIDATA }.all { it.opacidad < OPACIDAD_CANDIDATA })
        assertTrue(aMedias.animando)
        // Pasados los 600 ms solo queda la elegida, a plena opacidad, y todo está quieto.
        val fin = tiempo.fotograma(inicio + DESVANECE_RESTO_MS + 10L)
        assertEquals(listOf(TipoLinea.ELEGIDA), fin.lineas.map { it.tipo })
        assertEquals(1f, fin.lineas.single().opacidad, 0.001f)
        assertFalse(fin.animando)
    }

    @Test
    fun `una elegida que no esta entre las candidatas no las borra`() {
        val tiempo = LineaTiempoExploracion()
        tiempo.entrar(EntradaExploracion(candidatas = candidatas, elegida = "otra"), 0L)
        val f = tiempo.fotograma(ESPERA_ELECCION_MS + DESVANECE_RESTO_MS + 100L)
        assertEquals(3, f.lineas.size)
        assertTrue(f.lineas.none { it.tipo == TipoLinea.ELEGIDA })
    }

    @Test
    fun `al volver a la entrada vacia se limpia todo`() {
        val tiempo = LineaTiempoExploracion()
        tiempo.entrar(EntradaExploracion(calculando = true, segmentos = segmentos(10)), 0L)
        tiempo.entrar(EntradaExploracion(candidatas = candidatas, elegida = "rapida"), 100L)
        tiempo.entrar(EntradaExploracion.VACIA, 5_000L)
        val f = tiempo.fotograma(5_100L)
        assertTrue(f.lineas.isEmpty())
        assertFalse(f.animando)
    }

    @Test
    fun `un recalculo vuelve a empezar la exploracion`() {
        val tiempo = LineaTiempoExploracion()
        tiempo.entrar(EntradaExploracion(candidatas = candidatas, elegida = "rapida"), 0L)
        tiempo.entrar(EntradaExploracion(calculando = true, segmentos = segmentos(30)), 10_000L)
        val f = tiempo.fotograma(10_000L + 100L)
        assertTrue(f.lineas.all { it.tipo == TipoLinea.EXPLORA })
        assertTrue(f.lineas.isNotEmpty())
    }

    @Test
    fun `en libre el camino probable es una linea y pulsa`() {
        val tiempo = LineaTiempoExploracion()
        val camino = linea(5.0, largo = 6)
        tiempo.entrar(EntradaExploracion(caminoProbable = camino), 0L)
        val f = tiempo.fotograma(100L)
        val unica = f.lineas.single()
        assertEquals(TipoLinea.PROBABLE, unica.tipo)
        assertEquals(camino, unica.puntos)
        assertTrue(f.pulsando)
        assertFalse(f.animando)
        // Un camino de un solo punto no se dibuja.
        tiempo.entrar(EntradaExploracion(caminoProbable = camino.take(1)), 200L)
        assertTrue(tiempo.fotograma(300L).lineas.isEmpty())
    }

    @Test
    fun `el camino probable se oculta mientras se calcula una ruta`() {
        val tiempo = LineaTiempoExploracion()
        tiempo.entrar(EntradaExploracion(calculando = true, caminoProbable = linea(5.0, 6)), 0L)
        assertTrue(tiempo.fotograma(100L).lineas.isEmpty())
    }

    @Test
    fun `el pulso queda entre sus limites y varia`() {
        val valores = (0L until PERIODO_PULSO_MS step 100L).map { opacidadPulso(it) }
        assertTrue(valores.all { it in (PULSO_MIN - 0.001f)..(PULSO_MAX + 0.001f) })
        assertTrue(valores.max() > valores.min() + 0.2f)
        assertEquals(opacidadPulso(0L), opacidadPulso(PERIODO_PULSO_MS), 0.001f)
    }

    private fun fotogramaCon(
        clave: Int,
        opacidad: Float,
    ) = Fotograma(listOf(LineaVisual(clave, TipoLinea.EXPLORA, COLOR_EXPLORA, opacidad, linea(0.0))), false, false)

    @Test
    fun `la huella cambia con las lineas y su opacidad`() {
        val a = fotogramaCon(1, 0.4f)
        assertEquals(a.huella, fotogramaCon(1, 0.41f).huella)
        assertNotEquals(a.huella, fotogramaCon(1, 0.6f).huella)
        assertNotEquals(a.huella, fotogramaCon(2, 0.4f).huella)
    }

    @Test
    fun `un camino probable nuevo cambia la huella aunque tenga la misma clave y opacidad`() {
        val tiempo = LineaTiempoExploracion()
        tiempo.entrar(EntradaExploracion(caminoProbable = linea(5.0, largo = 6)), 0L)
        val antes = tiempo.fotograma(100L)
        // El coche avanza: otro camino, con los mismos puntos de largo y la misma clave y opacidad.
        tiempo.entrar(EntradaExploracion(caminoProbable = linea(5.0005, largo = 6)), 1_100L)
        val despues = tiempo.fotograma(1_200L)
        assertEquals(antes.lineas.single().clave, despues.lineas.single().clave)
        assertEquals(antes.lineas.single().opacidad, despues.lineas.single().opacidad, 0f)
        assertNotEquals(antes.huella, despues.huella)
    }

    @Test
    fun `una candidata con el mismo id pero otro trazo cambia la huella`() {
        val a = listOf(CandidataExploracion("rapida", TipoCandidata.RAPIDA, linea(1.0)))
        val b = listOf(CandidataExploracion("rapida", TipoCandidata.RAPIDA, linea(1.5)))
        val tiempo = LineaTiempoExploracion()
        tiempo.entrar(EntradaExploracion(candidatas = a), 0L)
        val antes = tiempo.fotograma(1_000L)
        tiempo.entrar(EntradaExploracion(candidatas = b), 1_100L)
        assertNotEquals(antes.huella, tiempo.fotograma(1_200L).huella)
    }

    @Test
    fun `el geojson lleva tipo color y opacidad y descarta lineas de un punto`() {
        val lineas =
            listOf(
                LineaVisual(1, TipoLinea.CANDIDATA, 0xFF7CC4FF.toInt(), 0.5f, linea(0.0)),
                LineaVisual(2, TipoLinea.ELEGIDA, COLOR_RUTA, 1f, linea(1.0)),
                LineaVisual(3, TipoLinea.EXPLORA, COLOR_EXPLORA, 1f, linea(2.0).take(1)),
            )
        val features = exploracionGeoJson(lineas).features().orEmpty()
        assertEquals(2, features.size)
        assertEquals("cand", features[0].getStringProperty(PROPIEDAD_TIPO_LINEA))
        assertEquals("#7CC4FF", features[0].getStringProperty(PROPIEDAD_COLOR_LINEA))
        assertEquals(0.5f, features[0].getNumberProperty(PROPIEDAD_OPACIDAD_LINEA).toFloat(), 0.001f)
        assertEquals("eleg", features[1].getStringProperty(PROPIEDAD_TIPO_LINEA))
        assertEquals(hex(COLOR_RUTA), features[1].getStringProperty(PROPIEDAD_COLOR_LINEA))
    }

    private fun hex(color: Int): String = "#%06X".format(color and 0xFFFFFF)

    @Test
    fun `la entrada vacia no esta activa`() {
        assertFalse(EntradaExploracion.VACIA.activa)
        assertTrue(EntradaExploracion(calculando = true).activa)
        assertTrue(EntradaExploracion(caminoProbable = linea(0.0)).activa)
        assertFalse(EntradaExploracion(caminoProbable = linea(0.0).take(1)).activa)
    }
}
