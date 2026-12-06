package app.trombito.rallycopilot.motor.comunidad.vivo

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiderazgoSesionTest {
    private val reloj = RelojFalso()

    private fun liderazgo(inicial: String = "ana") = LiderazgoSesion(reloj::invoke, inicial)

    private fun coche(
        autor: String,
        edadMs: Long = 1_000,
        congelada: Boolean = false,
        orden: Int? = null,
    ) = CocheMostrado(
        autor = autor,
        posicion = PuntoGeo(39.6, 2.9),
        rumboGrados = 0,
        kmh = 72,
        edadMs = edadMs,
        estimada = false,
        congelada = congelada,
        progresoM = null,
        orden = orden,
        intervaloMs = null,
        retrasoAlLiderMs = null,
    )

    @Test
    fun `el lider cede y cambia el lider`() {
        val l = liderazgo()
        assertTrue(l.ceder("ana", "beto"))
        assertEquals("beto", l.lider)
    }

    @Test
    fun `una cesion que no hace el lider actual se ignora`() {
        val l = liderazgo()
        assertFalse(l.ceder("beto", "carla"))
        assertEquals("ana", l.lider)
    }

    @Test
    fun `ceder a uno mismo o repetir la cesion no cambia nada`() {
        val l = liderazgo()
        assertFalse(l.ceder("ana", "ana"))
        assertTrue(l.ceder("ana", "beto"))
        assertFalse(l.ceder("ana", "beto"))
        assertEquals("beto", l.lider)
    }

    @Test
    fun `se puede ceder en cadena`() {
        val l = liderazgo()
        l.ceder("ana", "beto")
        assertTrue(l.ceder("beto", "ana"))
        assertEquals("ana", l.lider)
    }

    @Test
    fun `dos tomas desde el mismo lider convergen en el menor autor se reciban en el orden que se reciban`() {
        val primero = liderazgo()
        primero.ceder("ana", "carla")
        primero.ceder("ana", "beto")
        val segundo = liderazgo()
        segundo.ceder("ana", "beto")
        segundo.ceder("ana", "carla")
        assertEquals("beto", primero.lider)
        assertEquals("beto", segundo.lider)
    }

    @Test
    fun `una afirmacion pone al dia a quien perdio la cesion`() {
        val l = liderazgo()
        assertTrue(l.afirmar("beto"))
        assertEquals("beto", l.lider)
        assertFalse(l.afirmar("beto"))
    }

    @Test
    fun `una afirmacion vieja de quien ya cedio no devuelve el liderazgo`() {
        val l = liderazgo()
        l.ceder("ana", "beto")
        assertFalse(l.afirmar("ana"))
        assertEquals("beto", l.lider)
    }

    @Test
    fun `una afirmacion vieja no vale tras varias cesiones`() {
        val l = liderazgo()
        l.ceder("ana", "beto")
        l.ceder("beto", "carla")
        assertFalse(l.afirmar("ana"))
        assertFalse(l.afirmar("beto"))
        assertEquals("carla", l.lider)
    }

    @Test
    fun `quien vuelve a ser lider por cesion lo es y su afirmacion no cambia nada`() {
        val l = liderazgo()
        l.ceder("ana", "beto")
        l.ceder("beto", "ana")
        assertEquals("ana", l.lider)
        assertFalse(l.afirmar("ana"))
    }

    @Test
    fun `con el lider con datos no hay toma automatica`() {
        val l = liderazgo()
        assertNull(l.evaluar(listOf(coche("ana", edadMs = LiderazgoSesion.SIN_SENAL_MS), coche("beto"))))
    }

    @Test
    fun `pasados 2 minutos sin datos del lider toma el primero de la fila`() {
        val l = liderazgo()
        val fila =
            listOf(
                coche("beto", orden = 1),
                coche("ana", edadMs = LiderazgoSesion.SIN_SENAL_MS + 1, congelada = true, orden = 2),
                coche("carla", orden = 3),
            )
        assertEquals("beto", l.evaluar(fila))
    }

    @Test
    fun `la toma salta a los congelados y al propio lider`() {
        val l = liderazgo()
        val fila =
            listOf(
                coche("ana", edadMs = 200_000, congelada = true, orden = 1),
                coche("beto", edadMs = 90_000, congelada = true, orden = 2),
                coche("carla", orden = 3),
            )
        assertEquals("carla", l.evaluar(fila))
    }

    @Test
    fun `sin nadie con datos no hay quien tome`() {
        val l = liderazgo()
        val fila = listOf(coche("ana", edadMs = 200_000, congelada = true), coche("beto", 90_000, congelada = true))
        assertNull(l.evaluar(fila))
    }

    @Test
    fun `si el lider ni aparece cuenta desde que es lider`() {
        val l = liderazgo()
        val fila = listOf(coche("beto"))
        reloj.avanzar(LiderazgoSesion.SIN_SENAL_MS)
        assertNull(l.evaluar(fila))
        reloj.avanzar(1)
        assertEquals("beto", l.evaluar(fila))
    }

    @Test
    fun `un lider nuevo tiene sus 2 minutos de margen`() {
        val l = liderazgo()
        reloj.avanzar(LiderazgoSesion.SIN_SENAL_MS + 1)
        l.ceder("ana", "beto")
        assertNull(l.evaluar(listOf(coche("ana"), coche("carla"))))
        reloj.avanzar(LiderazgoSesion.SIN_SENAL_MS + 1)
        assertEquals("ana", l.evaluar(listOf(coche("ana"), coche("carla"))))
    }

    @Test
    fun `tras una toma automatica el nuevo lider es el que salio elegido en todos los moviles`() {
        val fila =
            listOf(
                coche("carla", orden = 1),
                coche("ana", edadMs = 130_000, congelada = true, orden = 2),
                coche("beto", orden = 3),
            )
        val moviles = List(3) { liderazgo() }
        val elegido = checkNotNull(moviles[0].evaluar(fila))
        moviles.forEach { it.ceder("ana", elegido) }
        assertEquals(listOf("carla", "carla", "carla"), moviles.map { it.lider })
    }

    @Test
    fun `siguiente respeta el orden de la fila`() {
        val l = liderazgo()
        assertEquals("carla", l.siguiente(listOf(coche("beto", congelada = true), coche("carla")), excluir = "ana"))
        assertNull(l.siguiente(listOf(coche("ana")), excluir = "ana"))
    }
}
