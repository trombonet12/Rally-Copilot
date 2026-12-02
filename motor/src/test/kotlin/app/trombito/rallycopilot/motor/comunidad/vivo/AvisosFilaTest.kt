package app.trombito.rallycopilot.motor.comunidad.vivo

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AvisosFilaTest {
    private val reloj = RelojFalso()
    private val avisos = AvisosFila(reloj::invoke, "a")

    private fun coche(
        autor: String,
        kmh: Int,
        orden: Int? = null,
        congelada: Boolean = false,
        retrasoMs: Long? = null,
    ) = CocheMostrado(
        autor = autor,
        posicion = PuntoGeo(39.6, 2.9),
        rumboGrados = 0,
        kmh = kmh,
        edadMs = 0,
        estimada = false,
        congelada = congelada,
        progresoM = null,
        orden = orden,
        intervaloMs = null,
        retrasoAlLiderMs = retrasoMs,
    )

    @Test
    fun `sin problemas no hay aviso`() {
        assertNull(avisos.evaluar(listOf(coche("a", 80), coche("b", 80))))
    }

    @Test
    fun `lider parado solo tras mas de 20 segundos con los demas en marcha`() {
        val fila = listOf(coche("a", 0), coche("b", 50))
        assertNull(avisos.evaluar(fila))
        reloj.avanzar(AvisosFila.PARADO_MS)
        assertNull(avisos.evaluar(fila))
        reloj.avanzar(1)
        assertEquals(AvisoFila.LIDER_PARADO, avisos.evaluar(fila))
    }

    @Test
    fun `el limite de parado es estrictamente menos de 3 kmh`() {
        val fila = listOf(coche("a", 2), coche("b", 50))
        avisos.evaluar(fila)
        reloj.avanzar(30_000)
        assertEquals(AvisoFila.LIDER_PARADO, avisos.evaluar(fila))
        val enMarcha = listOf(coche("a", 3), coche("b", 50))
        assertNull(avisos.evaluar(enMarcha))
    }

    @Test
    fun `si el lider arranca la cuenta se reinicia`() {
        val parado = listOf(coche("a", 0), coche("b", 50))
        avisos.evaluar(parado)
        reloj.avanzar(15_000)
        assertNull(avisos.evaluar(listOf(coche("a", 40), coche("b", 50))))
        reloj.avanzar(10_000)
        assertNull(avisos.evaluar(parado))
        reloj.avanzar(15_000)
        assertNull(avisos.evaluar(parado))
        reloj.avanzar(6_000)
        assertEquals(AvisoFila.LIDER_PARADO, avisos.evaluar(parado))
    }

    @Test
    fun `si algun otro tambien esta parado no es lider parado`() {
        val fila = listOf(coche("a", 0), coche("b", 50), coche("c", 1))
        avisos.evaluar(fila)
        reloj.avanzar(60_000)
        assertNull(avisos.evaluar(fila))
    }

    @Test
    fun `el lider solo no genera aviso`() {
        val fila = listOf(coche("a", 0))
        avisos.evaluar(fila)
        reloj.avanzar(60_000)
        assertNull(avisos.evaluar(fila))
    }

    @Test
    fun `un lider congelado es sin senal, no parado`() {
        val fila = listOf(coche("a", 0, congelada = true), coche("b", 50))
        avisos.evaluar(fila)
        reloj.avanzar(60_000)
        assertEquals(AvisoFila.ALGUIEN_SIN_SENAL, avisos.evaluar(fila))
    }

    @Test
    fun `un congelado no impide que el lider parado avise y tiene prioridad`() {
        val fila = listOf(coche("a", 0), coche("b", 50), coche("c", 50, congelada = true))
        assertEquals(AvisoFila.ALGUIEN_SIN_SENAL, avisos.evaluar(fila))
        reloj.avanzar(21_000)
        assertEquals(AvisoFila.LIDER_PARADO, avisos.evaluar(fila))
    }

    @Test
    fun `alguien congelado avisa de sin senal`() {
        val fila = listOf(coche("a", 80), coche("b", 80, congelada = true))
        assertEquals(AvisoFila.ALGUIEN_SIN_SENAL, avisos.evaluar(fila))
    }

    @Test
    fun `reagrupar si el ultimo va a mas de 2 minutos del lider`() {
        val justo =
            listOf(
                coche("a", 80, orden = 1),
                coche("b", 80, orden = 2, retrasoMs = 60_000),
                coche("c", 80, orden = 3, retrasoMs = 120_000),
            )
        assertNull(avisos.evaluar(justo))
        val pasado = justo.dropLast(1) + coche("c", 80, orden = 3, retrasoMs = 120_001)
        assertEquals(AvisoFila.REAGRUPAR, avisos.evaluar(pasado))
    }

    @Test
    fun `reagrupar mira solo al ultimo de la fila con datos`() {
        val fila =
            listOf(
                coche("a", 80, orden = 1),
                coche("b", 80, orden = 2, retrasoMs = 200_000),
                coche("c", 80, orden = 3, retrasoMs = 100_000),
            )
        assertNull(avisos.evaluar(fila))
        val sinRetraso = fila.dropLast(1) + coche("c", 80, orden = 3, retrasoMs = null)
        assertNull(avisos.evaluar(sinRetraso))
    }

    @Test
    fun `sin senal tiene prioridad sobre reagrupar`() {
        val fila =
            listOf(
                coche("a", 80, orden = 1),
                coche("b", 80, orden = 2, retrasoMs = 300_000),
                coche("c", 80, orden = 3, congelada = true, retrasoMs = 400_000),
            )
        assertEquals(AvisoFila.ALGUIEN_SIN_SENAL, avisos.evaluar(fila))
    }

    @Test
    fun `de punta a punta con EstadoCoches un coche muy retrasado pide reagrupar`() {
        val t0 = RelojFalso.T0
        val estado = EstadoCoches(reloj::invoke, "a")
        estado.recibir(pos("a", t0, kmh = 72, progresoM = 10_000))
        estado.recibir(pos("b", t0, kmh = 36, progresoM = 1_000))
        assertEquals(AvisoFila.REAGRUPAR, avisos.evaluar(estado.coches()))
        estado.recibir(pos("b", t0 + 1_000, kmh = 36, progresoM = 9_000))
        assertNull(avisos.evaluar(estado.coches()))
    }
}
