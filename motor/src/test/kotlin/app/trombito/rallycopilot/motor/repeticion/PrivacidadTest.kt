package app.trombito.rallycopilot.motor.repeticion

import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.distanciaASegmento
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** La privacidad de la cámara: ningún fotograma encuadra de cerca una zona privada (§ 1.6 del diseño). */
class PrivacidadTest {
    private val viaje = viajeSerpenteante()
    private val puntos = viaje.datos.puntos

    private fun zonaEn(
        indice: Int,
        radio: Double = 300.0,
    ) = ZonaPrivada(puntos[indice].lat, puntos[indice].lon, radio).conDesfaseSecreto(1_234L + indice)

    /** Comprueba, con fórmulas propias, que ningún fotograma encuadra de cerca las [zonas]. */
    private fun comprobar(
        guion: GuionRepeticion,
        zonas: List<ZonaPrivada>,
    ) {
        val relacion = if (guion.formato == FormatoRender.VERTICAL_9_16) 1.0 else 16.0 / 9.0
        val locales =
            zonas.map { Triple(guion.proyeccion.xDeLon(it.lon), guion.proyeccion.yDeLat(it.lat), it.radioM) }
        for (f in guion.fotogramas) {
            val c = f.camara
            val exento = f.plano == TipoPlano.GENERAL && c.distanciaM >= 2_000.0
            for ((zx, zy, r) in locales) {
                assertTrue(hypot(f.coche.x - zx, f.coche.y - zy) > r, "fotograma ${f.indice}: el coche pisa la zona")
                if (!exento) {
                    val el = Math.toRadians(c.elevacionGrados)
                    val abierta = c.distanciaM * tan(Math.toRadians(c.campoVisionGrados) / 2.0) * relacion / sin(el)
                    val huella = maxOf(abierta, c.distanciaM * cos(el))
                    val hueco = hypot(c.objetivo.x - zx, c.objetivo.y - zy) - r
                    val donde = "fotograma ${f.indice} (${f.plano}): hueco $hueco, huella $huella"
                    assertTrue(hueco >= huella - TOLERANCIA_M, donde)
                    val camaraAlSuelo = hypot(c.posicion.x - zx, c.posicion.y - zy)
                    assertTrue(camaraAlSuelo > r, "fotograma ${f.indice}: la camara esta sobre la zona")
                }
            }
        }
    }

    private fun generarTodo(
        zonas: List<ZonaPrivada>,
        formato: FormatoVideo = FormatoVideo.LOS_DOS,
    ) = GeneradorGuion.generar(
        viaje.datos,
        OpcionesRepeticion(formato = formato, zonasPrivadas = zonas),
        viaje.relieve,
    )

    @Test
    fun `una zona al principio no se encuadra ni en el despegue ni en la persecucion`() {
        val zona = zonaEn(15)
        val guiones = generarTodo(listOf(zona))
        assertEquals(2, guiones.size)
        guiones.forEach { comprobar(it, listOf(zona)) }
        assertTrue(guiones.all { it.fotogramas.first().plano == TipoPlano.DESPEGUE })
    }

    @Test
    fun `una zona al final no se encuadra ni en la orbita de llegada`() {
        val zona = zonaEn(puntos.size - 15)
        val guiones = generarTodo(listOf(zona))
        guiones.forEach { comprobar(it, listOf(zona)) }
        assertTrue(guiones.all { it.fotogramas.last().plano == TipoPlano.LLEGADA })
    }

    @Test
    fun `una zona a mitad de ruta y varias a la vez tampoco`() {
        val zonas = listOf(zonaEn(puntos.size / 3), zonaEn(puntos.size * 2 / 3, 250.0), zonaEn(10))
        val guiones = generarTodo(zonas)
        assertTrue(guiones.isNotEmpty())
        guiones.forEach { comprobar(it, zonas) }
    }

    @Test
    fun `sin zonas la cámara no se restringe y no se omite nada`() {
        val sin = generarTodo(emptyList(), FormatoVideo.VERTICAL_9_16).single()
        assertEquals(0.0, sin.omitidoPorZonasM, 0.0)
        val con = generarTodo(listOf(zonaEn(15)), FormatoVideo.VERTICAL_9_16).single()
        assertNotEquals(sin.fotogramas.map { it.camara.distanciaM }, con.fotogramas.map { it.camara.distanciaM })
    }

    @Test
    fun `una zona a mitad de ruta parte la traza y se avisa de lo que se pierde`() {
        val zona = zonaEn(puntos.size * 2 / 5)
        val g = generarTodo(listOf(zona), FormatoVideo.VERTICAL_9_16).single()
        val total = largoOriginalM(puntos)
        assertTrue(g.omitidoPorZonasM > 600.0, "omitido ${g.omitidoPorZonasM}")
        assertTrue(g.ruta.last().distanciaM + g.omitidoPorZonasM <= total * 1.02)
    }

    @Test
    fun `el desfase secreto es estable, esta acotado y cambia el punto de corte`() {
        val base = ZonaPrivada(puntos[20].lat, puntos[20].lon, 400.0)
        val a = base.conDesfaseSecreto(7L)
        assertEquals(a, base.conDesfaseSecreto(7L))
        assertNotEquals(a, base.conDesfaseSecreto(8L))
        assertTrue(a.desfaseM in 100.0..300.0, "desfase ${a.desfaseM}")
        assertEquals(0.0, base.desfaseM, 0.0)
        val corteBase = LimpiezaTraza.limpiar(puntos, OpcionesRepeticion(zonasPrivadas = listOf(base)))
        val corteA = LimpiezaTraza.limpiar(puntos, OpcionesRepeticion(zonasPrivadas = listOf(a)))
        val inicioBase = assertNotNull(corteBase).ruta.let { proyectarInicio(it) }
        val inicioA = assertNotNull(corteA).ruta.let { proyectarInicio(it) }
        assertTrue(hypot(inicioA.first - inicioBase.first, inicioA.second - inicioBase.second) > 50.0)
    }

    private fun proyectarInicio(r: RutaLimpia): Pair<Double, Double> {
        val p = r.proyeccion.aPunto(r.x[0], r.y[0])
        val global = ProyeccionPlana(ORIGEN_PRUEBA)
        return global.x(p) to global.y(p)
    }

    @Test
    fun `el corte cubre siempre la zona verdadera aunque el centro este desplazado`() {
        val zona = zonaEn(20, 350.0)
        val ruta = assertNotNull(LimpiezaTraza.limpiar(puntos, OpcionesRepeticion(zonasPrivadas = listOf(zona)))).ruta
        val cx = ruta.proyeccion.xDeLon(zona.lon)
        val cy = ruta.proyeccion.yDeLat(zona.lat)
        val minima = (0 until ruta.n).minOf { hypot(ruta.x[it] - cx, ruta.y[it] - cy) }
        assertTrue(minima >= 350.0 + 250.0, "la ruta llega a ${minima.toInt()} m del centro verdadero")
    }

    @Test
    fun `un salto de GPS que cruza la zona sin pisarla no deja la cuerda dibujada encima`() {
        val antes = (0..40).map { puntoLocal(it * 15.0, 0.0, it * 1_000L) }
        val despues = (0..40).map { puntoLocal(3_000.0 + it * 15.0, 0.0, 41_000L + it * 1_000L) }
        val zona = ZonaPrivada(ORIGEN_PRUEBA.lat, ORIGEN_PRUEBA.lon, 100.0)
        val centro = puntoLocal(1_800.0, 0.0, 0L)
        val z = zona.copy(lat = centro.lat, lon = centro.lon)
        val traza = assertNotNull(LimpiezaTraza.limpiar(antes + despues, OpcionesRepeticion(zonasPrivadas = listOf(z))))
        val ruta = traza.ruta
        val cx = ruta.proyeccion.xDeLon(z.lon)
        val cy = ruta.proyeccion.yDeLat(z.lat)
        for (i in 1 until ruta.n) {
            val d = distanciaASegmento(cx, cy, ruta.x[i - 1], ruta.y[i - 1], ruta.x[i], ruta.y[i])
            assertTrue(d > 100.0, "el segmento $i pasa a $d m del centro")
        }
        assertTrue(traza.omitidoPorZonasM > 500.0)
    }

    @Test
    fun `la huella y los limites de la privacidad son coherentes`() {
        val perfil = PerfilFormato.VERTICAL
        val dMax = Privacidad.distanciaMaxima(400.0, 50.0, perfil)
        val e = Privacidad.elevacionMinima(400.0, dMax, 50.0, perfil)
        assertTrue(Privacidad.huella(dMax, e, 50.0, perfil.relacionMax) <= 400.0 - 50.0 + 1.0)
        assertEquals(0.0, Privacidad.elevacionMinima(Double.POSITIVE_INFINITY, 500.0, 50.0, perfil), 0.0)
        assertEquals(ELEVACION_MAX_GRADOS, Privacidad.elevacionMinima(10.0, 500.0, 50.0, perfil), 0.0)
        assertEquals(0.0, Privacidad.distanciaMaxima(10.0, 50.0, perfil), 0.0)
        assertTrue(Privacidad.exento(TipoPlano.GENERAL, 2_500.0) && !Privacidad.exento(TipoPlano.GENERAL, 1_000.0))
        assertTrue(!Privacidad.exento(TipoPlano.ORBITA, 5_000.0))
    }

    private companion object {
        const val TOLERANCIA_M = 15.0
    }
}
