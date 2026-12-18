package app.trombito.rallycopilot.motor.fuerzas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RosaGTest {
    private val acumulador = AcumuladorRosa()

    private fun AcumuladorRosa.uno(
        long: Float,
        lat: Float,
        s: Double = 1.0,
    ) = sumar(long, lat, s)

    private fun celdaDe(
        long: Double,
        lat: Double,
    ) = RosaG.indiceCelda(long, lat)

    @Test
    fun `cada direccion cae en su sector`() {
        // Intensidad 0,2-0,3 en las ocho direcciones (celda = dir * 4 + 1 salvo donde se diga otra).
        assertEquals(RosaG.FRENADA * 4 + 0, celdaDe(-0.15, 0.0))
        assertEquals(RosaG.FRENADA_DERECHA * 4 + 1, celdaDe(-0.2, 0.2))
        assertEquals(RosaG.DERECHA * 4 + 2, celdaDe(0.0, 0.35))
        assertEquals(RosaG.ACELERACION_DERECHA * 4 + 3, celdaDe(0.35, 0.35))
        assertEquals(RosaG.ACELERACION * 4 + 1, celdaDe(0.25, 0.0))
        assertEquals(RosaG.ACELERACION_IZQUIERDA * 4 + 2, celdaDe(0.25, -0.25))
        assertEquals(RosaG.IZQUIERDA * 4 + 3, celdaDe(0.0, -0.5))
        assertEquals(RosaG.FRENADA_IZQUIERDA * 4 + 1, celdaDe(-0.2, -0.2))
    }

    @Test
    fun `los sectores se parten a 22,5 grados de cada eje`() {
        // 18,4 grados desde la frenada: aun es frenada; 33,7 grados: ya es frenada con derecha.
        assertEquals(RosaG.FRENADA, celdaDe(-0.3, 0.1)!! / 4)
        assertEquals(RosaG.FRENADA_DERECHA, celdaDe(-0.3, 0.2)!! / 4)
        // Y por el otro lado de la aceleracion.
        assertEquals(RosaG.ACELERACION, celdaDe(0.3, -0.1)!! / 4)
        assertEquals(RosaG.ACELERACION_IZQUIERDA, celdaDe(0.3, -0.2)!! / 4)
    }

    @Test
    fun `las intensidades parten en 0,2 0,3 y 0,45 g`() {
        assertEquals(0, celdaDe(-0.19, 0.0)!! % 4)
        assertEquals(1, celdaDe(-0.21, 0.0)!! % 4)
        assertEquals(1, celdaDe(-0.29, 0.0)!! % 4)
        assertEquals(2, celdaDe(-0.31, 0.0)!! % 4)
        assertEquals(2, celdaDe(-0.44, 0.0)!! % 4)
        assertEquals(3, celdaDe(-0.46, 0.0)!! % 4)
        assertEquals(3, celdaDe(-1.2, 0.0)!! % 4)
    }

    @Test
    fun `por debajo de 0,1 g o no finita no cuenta`() {
        assertNull(celdaDe(0.05, 0.05))
        assertNull(celdaDe(0.0, 0.0))
        assertNull(celdaDe(Double.NaN, 0.3))
        assertEquals(0, celdaDe(0.0, 0.11)!! % 4)
    }

    @Test
    fun `el acumulador suma el tiempo de cada muestra en su celda`() {
        acumulador.uno(-0.25f, 0f, 2.0) // frenada, nivel 1
        acumulador.uno(-0.26f, 0f, 1.5) // misma celda
        acumulador.uno(0f, 0.5f, 1.0) // derecha, nivel 3
        acumulador.uno(0.05f, 0.05f, 4.0) // tranquila: no cuenta

        val rosa = acumulador.rosa()
        assertEquals(3.5, rosa.celda(RosaG.FRENADA, 1), 1e-9)
        assertEquals(1.0, rosa.celda(RosaG.DERECHA, 3), 1e-9)
        assertEquals(4.5, rosa.total(), 1e-9)
        assertEquals(0.0, rosa.celda(RosaG.FRENADA, 0), 0.0)
    }

    @Test
    fun `el acumulador ignora duraciones no positivas`() {
        acumulador.uno(-0.25f, 0f, 0.0)
        acumulador.uno(-0.25f, 0f, -1.0)
        acumulador.uno(-0.25f, 0f, Double.NaN)

        assertEquals(RosaG.VACIA, acumulador.rosa())
    }

    @Test
    fun `sumar con una muestra usa sus dos ejes`() {
        acumulador.sumar(MuestraG(longitudinalG = 0.35f, lateralG = 0.35f, tiempoMs = 0), 2.0)

        assertEquals(2.0, acumulador.rosa().celda(RosaG.ACELERACION_DERECHA, 3), 1e-9)
    }

    @Test
    fun `la rosa vale lo que tenia al leerla y no cambia despues`() {
        acumulador.uno(-0.25f, 0f)
        val antes = acumulador.rosa()
        acumulador.uno(-0.25f, 0f)

        assertEquals(1.0, antes.total(), 1e-9)
        assertEquals(2.0, acumulador.rosa().total(), 1e-9)
    }

    @Test
    fun `celda rechaza indices fuera de rango`() {
        val rosa = RosaG.VACIA
        assertTrue(runCatching { rosa.celda(8, 0) }.isFailure)
        assertTrue(runCatching { rosa.celda(0, 4) }.isFailure)
        assertTrue(runCatching { rosa.celda(-1, 0) }.isFailure)
    }

    @Test
    fun `una rosa necesita exactamente 32 celdas`() {
        assertTrue(runCatching { RosaG(List(31) { 0.0 }) }.isFailure)
        assertTrue(runCatching { RosaG(List(33) { 0.0 }) }.isFailure)
    }

    @Test
    fun `la dominante es la direccion con mas tiempo sumados los niveles`() {
        acumulador.uno(0f, -0.5f, 3.0) // izquierda, nivel 3
        acumulador.uno(-0.25f, 0f, 2.0) // frenada, nivel 1
        acumulador.uno(-0.4f, 0f, 2.0) // frenada, nivel 2: en total 4 s, mas que izquierda

        assertEquals(RosaG.FRENADA, acumulador.rosa().dominante())
    }

    @Test
    fun `la dominante de una rosa vacia es nula y en empate gana la primera`() {
        assertNull(RosaG.VACIA.dominante())

        acumulador.uno(0f, 0.5f, 2.0) // derecha
        acumulador.uno(0f, -0.5f, 2.0) // izquierda

        assertEquals(RosaG.DERECHA, acumulador.rosa().dominante())
    }

    @Test
    fun `codificar y decodificar dan la misma rosa`() {
        acumulador.uno(-0.25f, 0f, 12.5)
        acumulador.uno(0f, 0.5f, 3.0)
        acumulador.uno(0.35f, -0.35f, 0.5)
        val rosa = acumulador.rosa()

        val texto = rosa.codificar()

        assertEquals(RosaG.CELDAS, texto.split(',').size)
        assertEquals(rosa, RosaG.decodificar(texto))
        assertEquals(texto, RosaG.decodificar(texto)!!.codificar())
    }

    @Test
    fun `la codificacion guarda decimas de segundo`() {
        val rosa = RosaG(List(RosaG.CELDAS) { if (it == 5) 1.26 else 0.0 })

        val texto = rosa.codificar()

        assertEquals(List(RosaG.CELDAS) { if (it == 5) "13" else "0" }.joinToString(","), texto)
        assertEquals(1.3, RosaG.decodificar(texto)!!.segundos[5], 1e-9)
    }

    @Test
    fun `la rosa vacia se codifica y se lee`() {
        assertEquals(RosaG.VACIA, RosaG.decodificar(RosaG.VACIA.codificar()))
    }

    @Test
    fun `decodificar rechaza textos mal formados`() {
        val bueno = RosaG.VACIA.codificar()

        assertNull(RosaG.decodificar(""))
        assertNull(RosaG.decodificar("1,2,3"))
        assertNull(RosaG.decodificar("$bueno,1"))
        assertNull(RosaG.decodificar(bueno.replaceFirst("0", "x")))
        assertNull(RosaG.decodificar(bueno.replaceFirst("0", "-3")))
        assertNull(RosaG.decodificar(bueno.replaceFirst("0", "1.5")))
    }

    @Test
    fun `sumar dos rosas suma celda a celda y la igualdad es por celdas`() {
        acumulador.uno(-0.25f, 0f, 2.0)
        val a = acumulador.rosa()
        val b = AcumuladorRosa().also { it.uno(-0.25f, 0f, 3.0) }.rosa()

        assertEquals(5.0, (a + b).celda(RosaG.FRENADA, 1), 1e-9)
        assertEquals(a, AcumuladorRosa().also { it.uno(-0.25f, 0f, 2.0) }.rosa())
        assertEquals(a.hashCode(), AcumuladorRosa().also { it.uno(-0.25f, 0f, 2.0) }.rosa().hashCode())
        assertNotEquals(a, b)
        assertFalse(a == RosaG.VACIA)
    }
}
