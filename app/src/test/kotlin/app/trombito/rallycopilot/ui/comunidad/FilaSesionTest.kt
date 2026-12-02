package app.trombito.rallycopilot.ui.comunidad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilaSesionTest {
    private val yo = EjemploComunidad.yo
    private val ana = EjemploComunidad.ana
    private val luis = EjemploComunidad.luis

    @Test
    fun `con ruta y yo de lider, yo voy primero y los demas por su puesto`() {
        val fila =
            filaDeSesion(
                EjemploSesion.activa(
                    coches = listOf(EjemploSesion.coche(luis, orden = 3), EjemploSesion.coche(ana, orden = 2)),
                    lider = yo,
                ),
            )
        assertEquals(listOf(yo, ana, luis), fila.map { it.miembro })
        assertEquals(listOf(1, 2, 3), fila.map { it.orden })
        assertTrue(fila[0].esYo)
        assertTrue(fila[0].esLider)
    }

    @Test
    fun `mi puesto es el que falta entre los de los otros coches`() {
        val fila =
            filaDeSesion(
                EjemploSesion.activa(
                    coches =
                        listOf(
                            EjemploSesion.coche(ana, orden = 1, intervaloMs = null),
                            EjemploSesion.coche(luis, orden = 3),
                        ),
                    lider = ana,
                ),
            )
        assertEquals(listOf(ana, yo, luis), fila.map { it.miembro })
        assertEquals(2, fila[1].orden)
        assertTrue(fila[0].esLider)
    }

    @Test
    fun `sin ruta no hay puestos ni intervalos y yo voy primero`() {
        val fila =
            filaDeSesion(
                EjemploSesion.activa(
                    coches = listOf(EjemploSesion.coche(ana, orden = null, intervaloMs = null)),
                    conRuta = false,
                ),
            )
        assertEquals(listOf(yo, ana), fila.map { it.miembro })
        assertTrue(fila.all { it.orden == null && it.intervaloMs == null })
    }

    @Test
    fun `puestos repetidos o fuera de rango se tratan como sin orden`() {
        val repetidos =
            filaDeSesion(
                EjemploSesion.activa(
                    coches = listOf(EjemploSesion.coche(ana, orden = 2), EjemploSesion.coche(luis, orden = 2)),
                ),
            )
        assertTrue(repetidos.all { it.orden == null })
        val fuera = filaDeSesion(EjemploSesion.activa(coches = listOf(EjemploSesion.coche(ana, orden = 7))))
        assertTrue(fuera.all { it.orden == null })
    }

    @Test
    fun `un coche congelado lleva los segundos sin datos y uno estimado queda marcado`() {
        val fila =
            filaDeSesion(
                EjemploSesion.activa(
                    coches =
                        listOf(
                            EjemploSesion.coche(ana, congelada = true, edadMs = 75_000L, estimada = true),
                            EjemploSesion.coche(luis, orden = 3, estimada = true),
                        ),
                ),
            )
        val deAna = fila.first { it.miembro == ana }
        assertEquals(75, deAna.congeladaS)
        assertTrue(fila.first { it.miembro == luis }.estimada)
        assertNull(fila.first { it.miembro == luis }.congeladaS)
    }

    @Test
    fun `mover un puesto intercambia con el vecino y no pasa de los extremos`() {
        val fila =
            filaDeSesion(
                EjemploSesion.activa(
                    coches = listOf(EjemploSesion.coche(ana, orden = 2), EjemploSesion.coche(luis, orden = 3)),
                ),
            )
        assertEquals(listOf(ana.autor, yo.autor, luis.autor), filaMovida(fila, yo.autor, 1))
        assertEquals(listOf(yo.autor, luis.autor, ana.autor), filaMovida(fila, luis.autor, -1))
        assertNull(filaMovida(fila, yo.autor, -1))
        assertNull(filaMovida(fila, luis.autor, 1))
        assertNull(filaMovida(fila, "desconocido", 1))
    }
}
