package app.trombito.rallycopilot.data.repeticion.rotulos

import app.trombito.rallycopilot.motor.repeticion.FormatoRender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private const val DELTA = 0.01f

/** Geometría pura de los rótulos (sin Android): zonas seguras, sin solapes, etiquetas ajustadas y fundidos. */
class GeometriaRotulosTest {
    private val formatos = FormatoRender.entries
    private val escalas = listOf(1f, 2f / 3f)

    @Test
    fun `cada formato tiene el tamano del video y su orientacion`() {
        for (formato in formatos) {
            val g = geometriaRotulos(formato)
            assertEquals(formato.ancho.toFloat(), g.ancho, DELTA)
            assertEquals(formato.alto.toFloat(), g.alto, DELTA)
            assertEquals(formato == FormatoRender.VERTICAL_9_16, g.vertical)
        }
    }

    @Test
    fun `la zona segura vertical deja libre el 14 por ciento de arriba y el 22 de abajo`() {
        val g = geometriaRotulos(FormatoRender.VERTICAL_9_16)
        assertEquals(g.alto * 0.14f, g.zonaSegura.arriba, DELTA)
        assertEquals(g.alto * 0.78f, g.zonaSegura.abajo, DELTA)
        assertTrue(g.zonaSegura.izq > 0f && g.zonaSegura.der < g.ancho)
    }

    @Test
    fun `todos los rotulos caben en la zona segura con cualquier escala`() {
        for (formato in formatos) {
            for (escala in escalas) {
                val g = geometriaRotulos(formato, escala)
                for (caja in g.cajasDeJuego() + g.tarjeta) {
                    assertTrue("$formato x$escala: $caja fuera de ${g.zonaSegura}", g.zonaSegura.contiene(caja, 0.01f))
                }
            }
        }
    }

    @Test
    fun `los rotulos de juego no se solapan entre si`() {
        for (formato in formatos) {
            val cajas = geometriaRotulos(formato).cajasDeJuego()
            for (i in cajas.indices) {
                for (j in i + 1 until cajas.size) {
                    assertFalse("$formato: ${cajas[i]} solapa con ${cajas[j]}", cajas[i].solapa(cajas[j]))
                }
            }
        }
    }

    @Test
    fun `la disposicion sigue lo pedido para cada formato`() {
        val v = geometriaRotulos(FormatoRender.VERTICAL_9_16)
        assertTrue("el delta va bajo el crono", v.delta.arriba >= v.crono.abajo)
        assertTrue("el tramo va arriba a la derecha", v.tramo.izq > v.crono.der)
        assertTrue("el perfil es la franja inferior", v.perfil.abajo >= v.nota.abajo)
        assertTrue("el perfil ocupa casi todo el ancho", v.perfil.ancho > v.ancho * 0.85f)
        assertEquals("la nota va centrada", v.ancho / 2f, v.nota.centroX, DELTA)
        val h = geometriaRotulos(FormatoRender.HORIZONTAL_16_9)
        assertTrue("el perfil va a la derecha", h.perfil.izq > h.velocidad.der)
        assertTrue("la velocidad va abajo a la izquierda", h.velocidad.izq < h.perfil.izq)
        assertTrue("la velocidad va abajo", h.velocidad.abajo > h.alto * 0.8f)
        assertEquals("la nota va centrada", h.ancho / 2f, h.nota.centroX, DELTA)
    }

    @Test
    fun `una escala menor reduce todo en proporcion`() {
        val grande = geometriaRotulos(FormatoRender.VERTICAL_9_16)
        val ligero = geometriaRotulos(FormatoRender.VERTICAL_9_16, 2f / 3f)
        assertEquals(720f, ligero.ancho, DELTA)
        assertEquals(grande.perfil.ancho * 2f / 3f, ligero.perfil.ancho, DELTA)
        assertThrows(IllegalArgumentException::class.java) { geometriaRotulos(FormatoRender.VERTICAL_9_16, 0f) }
    }

    @Test
    fun `la etiqueta de una baliza se queda dentro de la zona aunque el punto este en el borde`() {
        val zona = geometriaRotulos(FormatoRender.VERTICAL_9_16).zonaSegura
        val puntos = listOf(0f to 0f, 1080f to 0f, 0f to 1920f, 1080f to 1920f, 540f to zona.arriba + 5f, 3f to 800f)
        for ((x, y) in puntos) {
            val izq = izquierdaEtiqueta(x, 300f, zona)
            val arriba = arribaEtiqueta(y, 58f, 46f, zona)
            val caja = Caja(izq, arriba, izq + 300f, arriba + 58f)
            assertTrue("($x, $y) -> $caja", zona.contiene(caja, 0.01f))
        }
    }

    @Test
    fun `la etiqueta de una baliza en el centro queda centrada y encima del punto`() {
        val zona = geometriaRotulos(FormatoRender.VERTICAL_9_16).zonaSegura
        assertEquals(540f - 150f, izquierdaEtiqueta(540f, 300f, zona), DELTA)
        assertEquals(900f - 46f - 58f, arribaEtiqueta(900f, 58f, 46f, zona), DELTA)
    }

    @Test
    fun `una etiqueta mas grande que la zona se reduce a ella`() {
        val zona = geometriaRotulos(FormatoRender.HORIZONTAL_16_9).zonaSegura
        assertEquals(zona.izq, izquierdaEtiqueta(10f, zona.ancho * 2, zona), DELTA)
        assertEquals(zona.arriba, arribaEtiqueta(10f, zona.alto * 2, 46f, zona), DELTA)
    }

    @Test
    fun `escalaParaCaber solo reduce y respeta el minimo`() {
        assertEquals(1f, escalaParaCaber(100f, 200f), DELTA)
        assertEquals(0.5f, escalaParaCaber(200f, 100f), DELTA)
        assertEquals(0.6f, escalaParaCaber(1000f, 100f, 0.6f), DELTA)
        assertEquals(1f, escalaParaCaber(0f, 100f), DELTA)
    }

    @Test
    fun `la entrada suave va de 0 a 1 sin pasarse y sube siempre`() {
        assertEquals(0f, entradaSuave(-1f), DELTA)
        assertEquals(1f, entradaSuave(2f), DELTA)
        var previo = -1f
        for (i in 0..10) {
            val v = entradaSuave(i / 10f)
            assertTrue(v >= previo)
            previo = v
        }
    }

    @Test
    fun `la tarjeta final entra en fundido desde su segundo`() {
        assertEquals(0f, opacidadTarjeta(47.9, 48.0), DELTA)
        assertEquals(0.5f, opacidadTarjeta(48.25, 48.0), DELTA)
        assertEquals(1f, opacidadTarjeta(50.0, 48.0), DELTA)
    }

    @Test
    fun `en vertical la marca queda fuera de la columna de botones de las redes`() {
        for (escala in escalas) {
            val v = geometriaRotulos(FormatoRender.VERTICAL_9_16, escala)
            assertTrue(v.margenBotonesDer > 0f)
            assertTrue("marca ${v.marca}", v.marca.der <= v.ancho - v.margenBotonesDer)
            assertTrue("perfil con sitio para la pendiente", v.perfil.der > v.ancho - v.margenBotonesDer)
        }
        assertEquals(0f, geometriaRotulos(FormatoRender.HORIZONTAL_16_9).margenBotonesDer, DELTA)
    }

    @Test
    fun `ningun texto baja del minimo legible y la escala de reduccion lo respeta`() {
        assertEquals(26f, tamanoLegible(18f, 1f), DELTA)
        assertEquals(26f * 2f / 3f, tamanoLegible(10f, 2f / 3f), DELTA)
        assertEquals(40f, tamanoLegible(40f, 1f), DELTA)
        // Un texto de 30 px solo puede reducirse hasta 26/30; uno de 100 px hasta el 55 %.
        assertEquals(26f / 30f, escalaMinimaTexto(30f, 1f), DELTA)
        assertEquals(0.55f, escalaMinimaTexto(100f, 1f), DELTA)
        assertEquals(1f, escalaMinimaTexto(20f, 1f), DELTA)
    }

    @Test
    fun `expandida ensancha la caja por todos los lados`() {
        val c = Caja(10f, 20f, 30f, 40f).expandida(5f)
        assertEquals(Caja(5f, 15f, 35f, 45f), c)
    }
}
