package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.SegmentoExploracion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** La línea de tiempo de la animación (pura): 5 s, con la geometría aparte y solo cuentas y opacidades. */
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
            CandidataExploracion("equilibrada", TipoCandidata.VARIANTE, linea(3.0)),
        )

    private fun animacion(
        segmentos: Int = 100,
        elegida: String? = "rapida",
    ) = EntradaExploracion(segmentos(segmentos), candidatas, elegida, ocultarRuta = true)

    private fun tiempo(
        entrada: EntradaExploracion,
        desde: Long = 0L,
    ) = LineaTiempoExploracion().also { it.entrar(entrada, desde) }

    @Test
    fun `sin nada que enseñar el fotograma esta vacio y quieto`() {
        val f = LineaTiempoExploracion().fotograma(0)
        assertEquals(Fotograma(), f)
        assertFalse(f.animando)
        assertFalse(f.pulsando)
    }

    @Test
    fun `los segmentos de la exploracion aparecen en orden durante el revelado`() {
        val t = tiempo(animacion())
        val inicio = t.fotograma(0)
        val mitad = t.fotograma(REVELADO_MS / 2)
        val final = t.fotograma(REVELADO_MS)
        assertTrue(inicio.reveladas in 1..5)
        assertTrue("a la mitad, la mitad: ${mitad.reveladas}", mitad.reveladas in 45..55)
        assertEquals(100, final.reveladas)
        assertTrue(inicio.animando && mitad.animando)
    }

    @Test
    fun `solo brillan los ultimos segmentos abiertos y los demas quedan tenues`() {
        val t = tiempo(animacion())
        val f = t.fotograma(REVELADO_MS / 2)
        assertTrue(f.desdeFrente < f.reveladas)
        assertTrue("el frente es una ventana corta: ${f.reveladas - f.desdeFrente}", f.reveladas - f.desdeFrente <= 25)
        // Al acabar el revelado ya no brilla ninguno.
        assertEquals(100, t.fotograma(REVELADO_MS).desdeFrente)
    }

    @Test
    fun `las candidatas no salen antes de acabar el revelado y la exploracion se desvanece`() {
        val t = tiempo(animacion())
        assertEquals(0, t.fotograma(REVELADO_MS - 1).candidatasVisibles)
        assertEquals(1f, t.fotograma(REVELADO_MS - 1).opacidadExploracion, 1e-6f)
        assertEquals(1, t.fotograma(REVELADO_MS).candidatasVisibles)
        assertEquals(2, t.fotograma(REVELADO_MS + ESCALON_CANDIDATA_MS).candidatasVisibles)
        assertEquals(3, t.fotograma(REVELADO_MS + 2 * ESCALON_CANDIDATA_MS).candidatasVisibles)
        val desvanecida = t.fotograma(REVELADO_MS + DESVANECE_EXPLORACION_MS)
        assertEquals(0f, desvanecida.opacidadExploracion, 1e-6f)
    }

    @Test
    fun `la elegida pasa al rojo de ruta y las demas se desvanecen y despues queda quieta`() {
        val t = tiempo(animacion())
        val antes = t.fotograma(REVELADO_MS + ESPERA_ELECCION_MS - 1)
        assertEquals(0f, antes.opacidadElegida, 1e-6f)
        assertTrue(antes.opacidadCandidatas > 0.5f)

        val fin = t.fotograma(REVELADO_MS + ESPERA_ELECCION_MS + DESVANECE_RESTO_MS)
        assertEquals(1f, fin.opacidadElegida, 1e-6f)
        assertEquals(0f, fin.opacidadCandidatas, 1e-6f)
        assertFalse("quieta: no hace falta seguir pidiendo fotogramas", fin.animando)
    }

    @Test
    fun `la animacion entera cabe en los 5 segundos y despues no hay fotogramas`() {
        val t = tiempo(animacion())
        assertEquals(5_000L, DURACION_BUSQUEDA_MS)
        assertTrue(t.fotograma(DURACION_BUSQUEDA_MS - 1).let { !it.animando })
        // Hasta el último instante en que algo cambia, sí pide fotogramas.
        assertTrue(t.fotograma(REVELADO_MS + ESPERA_ELECCION_MS).animando)
    }

    @Test
    fun `una misma entrada repetida no reinicia la animacion`() {
        val t = tiempo(animacion())
        val antes = t.fotograma(1_000)
        t.entrar(animacion(), 4_000)
        assertEquals(antes, t.fotograma(1_000))
    }

    @Test
    fun `un cambio de elegida o de candidatas con la animacion en marcha no la reinicia`() {
        val t = tiempo(animacion())
        val avance = t.fotograma(1_500).reveladas
        t.entrar(animacion(elegida = "curvas"), 1_500)
        assertEquals(avance, t.fotograma(1_500).reveladas)
    }

    @Test
    fun `sin conectividad no hay exploracion y las candidatas entran solas desde el principio`() {
        val t = tiempo(EntradaExploracion(candidatas = candidatas, elegida = "rapida", ocultarRuta = true))
        val f = t.fotograma(0)
        assertEquals(0, f.reveladas)
        assertEquals(1, f.candidatasVisibles)
        assertEquals(0f, f.opacidadExploracion, 1e-6f)
    }

    @Test
    fun `una elegida que no esta entre las candidatas no las borra`() {
        val t = tiempo(animacion(elegida = "no-existe"))
        val f = t.fotograma(REVELADO_MS + ESPERA_ELECCION_MS + DESVANECE_RESTO_MS)
        assertEquals(0f, f.opacidadElegida, 1e-6f)
        assertTrue(f.opacidadCandidatas > 0.5f)
    }

    @Test
    fun `al volver a la entrada vacia se limpia todo`() {
        val t = tiempo(animacion())
        t.fotograma(1_000)
        t.entrar(EntradaExploracion.VACIA, 2_000)
        assertEquals(Fotograma(), t.fotograma(2_000))
    }

    @Test
    fun `preparando la animacion la linea esta oculta pero no se ve nada animandose`() {
        val entrada = EntradaExploracion(ocultarRuta = true)
        assertTrue(entrada.activa)
        assertEquals(Fotograma(), tiempo(entrada).fotograma(0))
    }

    @Test
    fun `en libre el camino probable es una linea y pulsa`() {
        val camino = linea(0.0, 5)
        val t = tiempo(EntradaExploracion(caminoProbable = camino))
        val f = t.fotograma(0)
        assertTrue(f.pulsando)
        assertFalse(f.animando)
        assertEquals(1, exploracionGeoJson(EntradaExploracion(caminoProbable = camino)).features()!!.size)
    }

    @Test
    fun `el camino probable se oculta con la animacion`() {
        val t = tiempo(EntradaExploracion(candidatas = candidatas, caminoProbable = linea(0.0, 5), ocultarRuta = true))
        assertFalse(t.fotograma(0).pulsando)
    }

    @Test
    fun `el pulso queda entre sus limites y varia`() {
        val valores = (0 until 36).map { opacidadPulso(it * 50L) }
        assertTrue(valores.all { it in PULSO_MIN..PULSO_MAX })
        assertTrue(valores.max() - valores.min() > 0.2f)
    }

    @Test
    fun `la geometria se manda entera una vez con orden e indice y la elegida repetida`() {
        val entrada = animacion(segmentos = 4)
        val features = exploracionGeoJson(entrada).features()!!
        // 4 segmentos + 3 candidatas + la elegida repetida.
        assertEquals(8, features.size)
        val exploracion = features.filter { it.getStringProperty(PROPIEDAD_TIPO_LINEA) == "exp" }
        assertEquals(listOf(0, 1, 2, 3), exploracion.map { it.getNumberProperty(PROPIEDAD_ORDEN_LINEA).toInt() })
        val elegida = features.single { it.getStringProperty(PROPIEDAD_TIPO_LINEA) == "eleg" }
        assertEquals(0, elegida.getNumberProperty(PROPIEDAD_INDICE_LINEA).toInt())
        assertEquals("#E5AB46", exploracion.first().getStringProperty(PROPIEDAD_COLOR_LINEA))
    }

    @Test
    fun `el geojson descarta lineas de un punto`() {
        val entrada = EntradaExploracion(listOf(SegmentoExploracion(0, 1, linea(0.0, 1))), ocultarRuta = true)
        assertTrue(exploracionGeoJson(entrada).features()!!.isEmpty())
    }

    @Test
    fun `la entrada vacia no esta activa`() {
        assertFalse(EntradaExploracion.VACIA.activa)
        assertFalse(EntradaExploracion.VACIA.ocultarRuta)
    }

    @Test
    fun `el calculo de un fotograma con mil segmentos es barato`() {
        val t = tiempo(animacion(segmentos = 1_000))
        val inicio = System.nanoTime()
        repeat(150) { t.fotograma(it * 33L) } // los 5 s a ~30 fps
        val medioUs = (System.nanoTime() - inicio) / 150 / 1_000
        assertTrue("fotograma medio ${medioUs}us", medioUs < 2_000)
    }
}
