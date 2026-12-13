package app.trombito.rallycopilot.data.repeticion.audio

import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.repeticion.Camara
import app.trombito.rallycopilot.motor.repeticion.Destacado
import app.trombito.rallycopilot.motor.repeticion.EspecificacionVideo
import app.trombito.rallycopilot.motor.repeticion.EstadoRotulos
import app.trombito.rallycopilot.motor.repeticion.FormatoRender
import app.trombito.rallycopilot.motor.repeticion.Fotograma
import app.trombito.rallycopilot.motor.repeticion.GuionRepeticion
import app.trombito.rallycopilot.motor.repeticion.NotaViaje
import app.trombito.rallycopilot.motor.repeticion.TipoDestacado
import app.trombito.rallycopilot.motor.repeticion.TipoPlano
import app.trombito.rallycopilot.motor.repeticion.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanVozTest {
    private val fps = 10

    /** Un guion de [duracionS] s con destacados de curva en las ventanas [ventanas] (inicio s, fin s, etiqueta). */
    private fun guion(
        duracionS: Int,
        ventanas: List<Triple<Double, Double, String>>,
        tipo: TipoDestacado = TipoDestacado.CURVA_CERRADA,
    ): GuionRepeticion {
        val cero = Vec3(0.0, 0.0, 0.0)
        val camara = Camara(cero, cero, 0.0, 40.0)
        val fotogramas =
            List(duracionS * fps + 1) { i ->
                val t = i.toDouble() / fps
                val v = ventanas.firstOrNull { t >= it.first && t <= it.second }
                Fotograma(
                    i,
                    t,
                    camara,
                    t / duracionS,
                    cero,
                    0.0,
                    TipoPlano.PERSECUCION,
                    EstadoRotulos(0, 0.0, null, 0.0, null, null, v?.let { Destacado(tipo, it.third, null) }, true),
                )
            }
        return GuionRepeticion(
            EspecificacionVideo(FormatoRender.VERTICAL_9_16, fps, duracionS, null),
            ProyeccionPlana(PuntoGeo(39.7, 2.9)),
            emptyList(),
            fotogramas,
        )
    }

    private fun nota(texto: String) = NotaViaje(0L, texto, 1)

    @Test
    fun `canta la nota del destacado con las cifras en palabras poco antes de la curva`() {
        val g = guion(30, listOf(Triple(10.0, 13.0, "izquierda 3 larga")))
        val frases = PlanVoz.frases(g, listOf(nota("izquierda 3 larga")))
        assertEquals(listOf("izquierda tres larga"), frases.map { it.texto })
        assertEquals(10.3, frases.single().instanteS, 0.001)
    }

    @Test
    fun `no canta destacados que no son curvas ni curvas sin nota`() {
        val ventanas = listOf(Triple(10.0, 13.0, "CURVA CERRADA"))
        assertTrue(PlanVoz.frases(guion(30, ventanas), listOf(nota("izquierda 3"))).isEmpty())
        val otro = guion(30, listOf(Triple(10.0, 13.0, "izquierda 3")), TipoDestacado.CUMBRE)
        assertTrue(PlanVoz.frases(otro, listOf(nota("izquierda 3"))).isEmpty())
    }

    @Test
    fun `como mucho una frase cada siete segundos`() {
        val ventanas =
            listOf(Triple(5.0, 8.0, "derecha 1"), Triple(9.0, 12.0, "izquierda 2"), Triple(15.0, 18.0, "derecha 4"))
        val notas = listOf(nota("derecha 1"), nota("izquierda 2"), nota("derecha 4"))
        val frases = PlanVoz.frases(guion(40, ventanas), notas)
        assertEquals(listOf("derecha uno", "derecha cuatro"), frases.map { it.texto })
        assertTrue(frases.zipWithNext().all { (a, b) -> b.instanteS - a.instanteS >= PlanVoz.SEPARACION_MIN_S })
    }

    @Test
    fun `no empieza frases pegadas al final del video`() {
        val frases = PlanVoz.frases(guion(30, listOf(Triple(28.0, 30.0, "derecha 2"))), listOf(nota("derecha 2")))
        assertTrue(frases.isEmpty())
    }

    @Test
    fun `una ventana continua da una sola frase`() {
        val frases = PlanVoz.frases(guion(30, listOf(Triple(10.0, 13.0, "derecha 2"))), listOf(nota("derecha 2")))
        assertEquals(1, frases.size)
    }

    @Test
    fun `convierte las cifras sueltas y deja el resto igual`() {
        assertEquals("horquilla derecha", PlanVoz.paraHablar("horquilla derecha"))
        assertEquals("derecha uno", PlanVoz.paraHablar("derecha 1"))
        assertEquals("izquierda cuatro abre", PlanVoz.paraHablar("izquierda 4 abre"))
    }
}
