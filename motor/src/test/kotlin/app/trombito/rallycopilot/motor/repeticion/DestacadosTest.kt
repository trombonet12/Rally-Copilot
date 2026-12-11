package app.trombito.rallycopilot.motor.repeticion

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DestacadosTest {
    private val viaje = viajeSerpenteante()
    private val opciones = OpcionesRepeticion()
    private val ruta = assertNotNull(LimpiezaTraza.limpiar(viaje.datos.puntos, opciones)).ruta
    private val escena = Escena.crear(ruta, viaje.relieve, opciones)
    private val tramos = tramosEnRuta(ruta, viaje.datos.tramos)

    private fun elegir(
        o: OpcionesRepeticion = opciones,
        datos: DatosViaje = viaje.datos,
        duracion: Int = 50,
    ) = Destacados.elegir(escena, datos, tramosEnRuta(ruta, datos.tramos), o, duracion)

    @Test
    fun `el tramo del viaje se situa en la ruta`() {
        assertEquals(1, tramos.size)
        assertTrue(tramos[0].sDesde < tramos[0].sHasta)
        assertTrue(tramos[0].sHasta - tramos[0].sDesde > ruta.largoM * 0.4)
    }

    @Test
    fun `un tramo fuera de la ruta recortada se descarta`() {
        val fuera = TramoViaje("fuera", -50_000L, -10_000L)
        assertTrue(tramosEnRuta(ruta, listOf(fuera)).isEmpty())
    }

    @Test
    fun `se respeta el tope por duracion y la separacion minima`() {
        val e = elegir(duracion = 50)
        assertTrue(e.size in 1..(50 / 8), "salieron ${e.size} destacados")
        val separacion = e.zipWithNext { a, b -> b.s - a.s }
        assertTrue(separacion.all { it >= 300.0 })
        assertTrue(e.zipWithNext().all { (a, b) -> b.s >= a.s }, "van por orden de ruta")
    }

    @Test
    fun `la intensidad cero no deja destacados y la doble permite mas`() {
        assertTrue(elegir(OpcionesRepeticion(intensidadDestacados = 0.0)).isEmpty())
        val notas = (1..9).map { NotaViaje(it * 80_000L, "I1 $it", 1) }
        val datos = viaje.datos.copy(tramos = emptyList(), notas = notas)
        val normal = elegir(OpcionesRepeticion(intensidadDestacados = 1.0), datos, 30)
        val doble = elegir(OpcionesRepeticion(intensidadDestacados = 2.0), datos, 30)
        assertTrue(doble.size > normal.size, "${doble.size} frente a ${normal.size}")
    }

    @Test
    fun `el pico de G sale con su cifra y la meta del record puntua mas`() {
        val e = elegir(duracion = 120)
        val pico = e.firstOrNull { it.tipo == TipoDestacado.PICO_G }
        assertNotNull(pico)
        assertEquals(0.62, pico.valor!!, 1e-9)
        val meta = e.firstOrNull { it.tipo == TipoDestacado.META_TRAMO }
        assertNotNull(meta)
        assertTrue(meta.puntuacion > 8.0)
    }

    @Test
    fun `sin mostrar velocidad no hay destacado de velocidad`() {
        val con = elegir(duracion = 120)
        val sin = elegir(OpcionesRepeticion(mostrarVelocidad = false), duracion = 120)
        assertTrue(sin.none { it.tipo == TipoDestacado.VELOCIDAD_MAXIMA })
        assertTrue(con.isNotEmpty() && sin.isNotEmpty())
    }

    @Test
    fun `sin notas ni picos se detectan curvas cerradas propias`() {
        val desnudo = viaje.datos.copy(tramos = emptyList(), picos = emptyList(), notas = emptyList())
        val e = elegir(datos = desnudo, duracion = 120)
        assertTrue(e.any { it.tipo == TipoDestacado.CURVA_CERRADA || it.tipo == TipoDestacado.CUMBRE })
        assertTrue(e.all { abs(it.s) <= ruta.largoM })
    }

    @Test
    fun `una nota de grado 1 o 2 es una curva cerrada candidata`() {
        val datos = viaje.datos.copy(tramos = emptyList(), picos = emptyList())
        val e = elegir(datos = datos, duracion = 120)
        assertTrue(e.any { it.tipo == TipoDestacado.CURVA_CERRADA && it.etiqueta == "D2" })
    }

    @Test
    fun `un pico lejos de la ruta no cuenta`() {
        val lejos = PicoViaje(10.0, 0.9, 40.5, 3.5, "FRENADA")
        val datos = viaje.datos.copy(picos = listOf(lejos))
        assertTrue(elegir(datos = datos, duracion = 120).none { it.tipo == TipoDestacado.PICO_G })
    }
}
