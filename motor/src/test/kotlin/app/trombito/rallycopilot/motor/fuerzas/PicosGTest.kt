package app.trombito.rallycopilot.motor.fuerzas

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PicosGTest {
    private val acumulador = AcumuladorPicos()
    private val palma = PuntoGeo(39.5696, 2.6502)

    private fun AcumuladorPicos.freno(
        g: Float,
        segundo: Double,
        donde: PuntoGeo = palma,
    ) = registrar(MuestraG(-g, 0f, (segundo * 1_000).toLong()), segundo, donde)

    /** Las fuerzas guardadas, a 2 decimales (las muestras son Float y no se comparan exactas). */
    private fun AcumuladorPicos.gs() = picos().map { Math.round(it.g * 100) / 100.0 }

    private fun tipoDe(
        long: Double,
        lat: Double,
    ) = clasificarPicoG(long, lat)?.first

    @Test
    fun `cada instante se clasifica por su componente dominante`() {
        assertEquals(TipoPicoG.FRENADA, tipoDe(-0.4, 0.05))
        assertEquals(TipoPicoG.ACELERACION, tipoDe(0.3, 0.1))
        assertEquals(TipoPicoG.CURVA_IZQUIERDA, tipoDe(0.05, 0.3)) // lateral positiva = el coche gira a la izquierda
        assertEquals(TipoPicoG.CURVA_DERECHA, tipoDe(-0.05, -0.3))
    }

    @Test
    fun `frenar y girar a la vez es una frenada en curva con el modulo de ambas`() {
        val izquierda = checkNotNull(clasificarPicoG(-0.3, 0.3))
        val derecha = checkNotNull(clasificarPicoG(-0.3, -0.3))

        assertEquals(TipoPicoG.FRENADA_EN_CURVA_IZQUIERDA, izquierda.first)
        assertEquals(TipoPicoG.FRENADA_EN_CURVA_DERECHA, derecha.first)
        assertEquals(0.4243, izquierda.second, 1e-3)
        // Aunque la curva mande, si se frena de verdad es combinada.
        assertEquals(TipoPicoG.FRENADA_EN_CURVA_DERECHA, tipoDe(-0.16, -0.5))
    }

    @Test
    fun `con poca fuerza en un eje no es combinada`() {
        assertEquals(TipoPicoG.FRENADA, tipoDe(-0.4, 0.14))
        assertEquals(TipoPicoG.CURVA_DERECHA, tipoDe(-0.14, -0.4))
        // Acelerar en curva no tiene tipo combinado: manda la mayor.
        assertEquals(TipoPicoG.CURVA_IZQUIERDA, tipoDe(0.2, 0.4))
        assertEquals(TipoPicoG.ACELERACION, tipoDe(0.4, 0.4)) // empate: la longitudinal
    }

    @Test
    fun `por debajo de 0,1 g no hay pico`() {
        assertNull(clasificarPicoG(0.05, 0.05))
        assertNull(clasificarPicoG(-0.09, 0.0))
        assertNull(clasificarPicoG(Double.NaN, 0.3))
        assertEquals(TipoPicoG.FRENADA, tipoDe(-0.10, 0.0))
    }

    @Test
    fun `el pico lleva el tipo la fuerza el segundo y la posicion`() {
        acumulador.registrar(MuestraG(-0.4f, 0.1f, 0), 42.0, PuntoGeo(39.7, 2.9))

        val pico = acumulador.picos().single()
        assertEquals(TipoPicoG.FRENADA, pico.tipo)
        assertEquals(0.4, pico.g, 1e-6)
        assertEquals(42.0, pico.segundo, 0.0)
        assertEquals(39.7, pico.lat, 0.0)
        assertEquals(2.9, pico.lon, 0.0)
    }

    @Test
    fun `se guardan los cinco mayores del mayor al menor`() {
        listOf(0.2f, 0.7f, 0.3f, 0.6f, 0.25f, 0.5f, 0.4f).forEachIndexed { i, g -> acumulador.freno(g, i * 20.0) }

        assertEquals(listOf(0.7, 0.6, 0.5, 0.4, 0.3), acumulador.gs())
    }

    @Test
    fun `un pico menor que los cinco guardados no entra`() {
        listOf(0.5f, 0.6f, 0.7f, 0.8f, 0.9f).forEachIndexed { i, g -> acumulador.freno(g, i * 20.0) }
        acumulador.freno(0.3f, 200.0)

        assertEquals(5, acumulador.picos().size)
        assertEquals(0.5, acumulador.picos().last().g, 1e-6)
    }

    @Test
    fun `de un mismo evento solo cuenta el maximo`() {
        acumulador.freno(0.4f, 100.0)
        acumulador.freno(0.5f, 105.0) // supera al anterior: lo sustituye
        acumulador.freno(0.3f, 109.0) // dentro de los 10 s del maximo: no entra

        val picos = acumulador.picos()
        assertEquals(1, picos.size)
        assertEquals(0.5, picos.single().g, 1e-6)
        assertEquals(105.0, picos.single().segundo, 0.0)
    }

    @Test
    fun `a 10 s o mas de distancia son eventos distintos`() {
        acumulador.freno(0.4f, 100.0)
        acumulador.freno(0.3f, 110.0)
        acumulador.freno(0.35f, 89.0) // a 11 s del primero y a 21 del segundo
        acumulador.freno(0.2f, 109.9) // a 9,9 s del primero (0,4) y 0,1 s del segundo: menor que ambos, no entra

        // Del mayor al menor fuerza.
        assertEquals(listOf(100.0, 89.0, 110.0), acumulador.picos().map { it.segundo })
    }

    @Test
    fun `un pico mayor sustituye a todos los que tiene cerca`() {
        acumulador.freno(0.3f, 100.0)
        acumulador.freno(0.35f, 112.0)
        acumulador.freno(0.5f, 106.0) // a 6 s de los dos

        assertEquals(listOf(106.0), acumulador.picos().map { it.segundo })
    }

    @Test
    fun `los tipos distintos tambien se separan por tiempo`() {
        acumulador.freno(0.4f, 100.0)
        acumulador.registrar(MuestraG(0f, 0.6f, 0), 103.0, palma) // curva, 3 s despues y mayor: sustituye

        val pico = acumulador.picos().single()
        assertEquals(TipoPicoG.CURVA_IZQUIERDA, pico.tipo)
    }

    @Test
    fun `una frenada en curva se guarda como un solo pico combinado`() {
        acumulador.registrar(MuestraG(-0.3f, 0.3f, 0), 50.0, palma)
        acumulador.registrar(MuestraG(-0.2f, 0.25f, 0), 51.0, palma) // el mismo evento, menor

        val pico = acumulador.picos().single()
        assertEquals(TipoPicoG.FRENADA_EN_CURVA_IZQUIERDA, pico.tipo)
        assertEquals(0.4243, pico.g, 1e-3)
    }

    @Test
    fun `se puede configurar el maximo y la separacion`() {
        val corto = AcumuladorPicos(maximo = 2, separacionS = 1.0)
        listOf(0.3f, 0.4f, 0.5f).forEachIndexed { i, g -> corto.freno(g, i * 2.0) }

        assertEquals(listOf(0.5, 0.4), corto.gs())
    }

    @Test
    fun `codificar y decodificar dan los mismos picos`() {
        val picos =
            listOf(
                PicoG(TipoPicoG.FRENADA, 0.612, 123.4, 39.569612, 2.650201),
                PicoG(TipoPicoG.ACELERACION, 0.3, 5.0, 39.6, 2.7),
                PicoG(TipoPicoG.CURVA_IZQUIERDA, 0.45, 300.0, -33.868820, 151.209296),
                PicoG(TipoPicoG.CURVA_DERECHA, 0.41, 301.5, 39.0, -2.5),
                PicoG(TipoPicoG.FRENADA_EN_CURVA_IZQUIERDA, 0.55, 400.0, 39.1, 2.1),
            ) + PicoG(TipoPicoG.FRENADA_EN_CURVA_DERECHA, 0.5, 500.0, 39.2, 2.2)

        val vuelta = decodificarPicos(picos.codificarPicos())

        assertEquals(picos, vuelta)
    }

    @Test
    fun `la codificacion redondea y es estable`() {
        val pico = PicoG(TipoPicoG.FRENADA, 0.61234, 12.34, 39.5696123456, 2.65020149)

        val texto = listOf(pico).codificarPicos()

        assertEquals("F,0.612,12.3,39.569612,2.650201", texto)
        assertEquals(texto, decodificarPicos(texto).codificarPicos())
    }

    @Test
    fun `varios picos se separan con punto y coma`() {
        val texto =
            listOf(
                PicoG(TipoPicoG.FRENADA, 0.5, 1.0, 39.0, 2.0),
                PicoG(TipoPicoG.CURVA_DERECHA, 0.4, 2.0, 39.0, 2.0),
            ).codificarPicos()

        assertEquals("F,0.5,1.0,39.0,2.0;CD,0.4,2.0,39.0,2.0", texto)
    }

    @Test
    fun `una lista vacia se codifica a vacio y se lee a vacia`() {
        assertEquals("", emptyList<PicoG>().codificarPicos())
        assertTrue(decodificarPicos("").isEmpty())
        assertTrue(decodificarPicos("  ").isEmpty())
    }

    @Test
    fun `decodificar se salta los picos mal formados y guarda el resto`() {
        val texto =
            "F,0.5,1.0,39.0,2.0;XX,0.4,2.0,39.0,2.0;CD,abc,2.0,39.0,2.0;CD,0.4,2.0;" +
                "A,0.3,4.0,39.0,2.0;;A,NaN,1,2,3"

        val picos = decodificarPicos(texto)

        assertEquals(listOf(TipoPicoG.FRENADA, TipoPicoG.ACELERACION), picos.map { it.tipo })
    }

    @Test
    fun `los picos acumulados sobreviven a la codificacion`() {
        listOf(0.5f, 0.6f).forEachIndexed { i, g -> acumulador.freno(g, i * 30.0, PuntoGeo(39.5 + i, 2.5)) }
        val picos = acumulador.picos()

        val vuelta = decodificarPicos(picos.codificarPicos())

        assertEquals(2, vuelta.size)
        assertEquals(picos.map { it.tipo to it.segundo }, vuelta.map { it.tipo to it.segundo })
        assertEquals(picos.codificarPicos(), vuelta.codificarPicos())
    }
}
