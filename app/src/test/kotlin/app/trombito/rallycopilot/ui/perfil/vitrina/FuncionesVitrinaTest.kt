package app.trombito.rallycopilot.ui.perfil.vitrina

import app.trombito.rallycopilot.motor.perfil.Baremos
import app.trombito.rallycopilot.motor.perfil.CategoriaVitrina
import app.trombito.rallycopilot.motor.perfil.EstadoMedalla
import app.trombito.rallycopilot.motor.perfil.Medallas
import app.trombito.rallycopilot.motor.perfil.NivelMedalla
import app.trombito.rallycopilot.motor.perfil.ResumenConduccion
import app.trombito.rallycopilot.motor.perfil.SentidoMedalla
import app.trombito.rallycopilot.motor.perfil.VitrinaMedallas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Las funciones puras de la vitrina: aspecto de los trofeos, números en español, escalera y filtros. */
class FuncionesVitrinaTest {
    private val baremos = Baremos(100.0, 500.0, 2_000.0)

    @Test
    fun `un trofeo bloqueado sale como silueta con candado`() {
        val aspecto = aspectoDe(estadosPrueba().con("senor_de_la_autovia"))
        assertEquals(AspectoTrofeo.Silueta(escudo = true, progreso = 0f, candado = true), aspecto)
    }

    @Test
    fun `un trofeo por niveles conseguido es metalico del nivel que toca`() {
        assertEquals(AspectoTrofeo.Metalico(NivelMedalla.PLATA), aspectoDe(estadosPrueba().con("kilometros")))
    }

    @Test
    fun `una etiqueta conseguida es un escudo y las picantes lo llevan con franja`() {
        val normal = Medallas.todas.first { !it.picante && !it.porNiveles }
        val picante = Medallas.todas.first { it.picante }
        assertEquals(AspectoTrofeo.Escudo(false), aspectoDe(EstadoMedalla(normal, conseguida = true)))
        assertEquals(AspectoTrofeo.Escudo(true), aspectoDe(EstadoMedalla(picante, conseguida = true)))
    }

    @Test
    fun `lo que aun no se ha conseguido es una silueta que se llena con el progreso`() {
        val poco = Medallas.evaluar(ResumenConduccion(0.0, 0, 0.0, curvas = 100)).con("cazacurvas")
        val esperado = AspectoTrofeo.Silueta(escudo = false, progreso = poco.progreso.toFloat(), candado = false)
        assertEquals(esperado, aspectoDe(poco))
        assertTrue(poco.progreso > 0.3 && poco.progreso < 0.4)
    }

    @Test
    fun `los numeros salen en espanol con coma decimal y punto de millar desde cinco cifras`() {
        assertEquals("1360", numeroEs(1_360.0, 0))
        assertEquals("12.345", numeroEs(12_345.0, 0))
        assertEquals("0,43", numeroEs(0.43, 2))
        assertEquals("1234,5", numeroEs(1_234.5, 1))
        assertEquals("-1.234.567", numeroEs(-1_234_567.0, 0))
        assertEquals("0", numeroEs(0.0, 0))
    }

    @Test
    fun `la linea de un degradado css va de arriba abajo a 180 grados y de izquierda a derecha a 90`() {
        val (arriba, abajo) = lineaCss(180f, 100f, 50f)
        assertEquals(50f, arriba.x, 1e-3f)
        assertEquals(0f, arriba.y, 1e-3f)
        assertEquals(50f, abajo.x, 1e-3f)
        assertEquals(50f, abajo.y, 1e-3f)
        val (izquierda, derecha) = lineaCss(90f, 100f, 50f)
        assertEquals(0f, izquierda.x, 1e-3f)
        assertEquals(25f, izquierda.y, 1e-3f)
        assertEquals(100f, derecha.x, 1e-3f)
        assertEquals(25f, derecha.y, 1e-3f)
    }

    @Test
    fun `el tu de la escalera por niveles cae entre sus baremos en linea recta`() {
        assertEquals(0.03f, posicionTuNiveles(0.0, baremos), 1e-4f)
        assertEquals(0.075f, posicionTuNiveles(50.0, baremos), 1e-4f)
        assertEquals(POSICION_BRONCE, posicionTuNiveles(100.0, baremos), 1e-4f)
        assertEquals(0.325f, posicionTuNiveles(300.0, baremos), 1e-4f)
        assertEquals(POSICION_PLATA, posicionTuNiveles(500.0, baremos), 1e-4f)
        assertEquals(0.675f, posicionTuNiveles(1_250.0, baremos), 1e-4f)
        assertEquals(POSICION_ORO, posicionTuNiveles(2_000.0, baremos), 1e-4f)
    }

    @Test
    fun `pasado el oro el tu sigue hasta el borde pero nunca se sale`() {
        assertTrue(posicionTuNiveles(2_500.0, baremos) > POSICION_ORO)
        assertEquals(0.97f, posicionTuNiveles(1_000_000.0, baremos), 1e-4f)
    }

    @Test
    fun `la escala de una etiqueta es uno y medio veces el umbral o dos y medio con como mucho`() {
        assertEquals(60.0, escalaEtiqueta(40.0, SentidoMedalla.MAYOR), 1e-9)
        assertEquals(25.0, escalaEtiqueta(10.0, SentidoMedalla.MENOR), 1e-9)
        assertEquals(1.0, escalaEtiqueta(0.0, SentidoMedalla.MAYOR), 1e-9)
    }

    @Test
    fun `el tu de una etiqueta de al menos crece con el valor y su umbral queda a dos tercios`() {
        assertEquals(0.04f, posicionEtiqueta(0.0, 40.0, SentidoMedalla.MAYOR), 1e-4f)
        assertEquals(2f / 3f, posicionEtiqueta(40.0, 40.0, SentidoMedalla.MAYOR), 1e-4f)
        assertEquals(0.96f, posicionEtiqueta(90.0, 40.0, SentidoMedalla.MAYOR), 1e-4f)
    }

    @Test
    fun `con como mucho la escala va invertida y lo bueno queda a la derecha`() {
        assertEquals(0.96f, posicionEtiqueta(0.0, 10.0, SentidoMedalla.MENOR), 1e-4f)
        assertEquals(0.6f, posicionEtiqueta(10.0, 10.0, SentidoMedalla.MENOR), 1e-4f)
        assertEquals(0.04f, posicionEtiqueta(25.0, 10.0, SentidoMedalla.MENOR), 1e-4f)
    }

    @Test
    fun `el filtro de conseguidas y el de cerca dejan solo lo suyo`() {
        val estados = estadosPrueba()
        assertEquals(estados, filtrarVitrina(estados, FiltroVitrina.TODAS))
        val conseguidas = filtrarVitrina(estados, FiltroVitrina.CONSEGUIDAS)
        assertTrue(conseguidas.isNotEmpty() && conseguidas.all { it.conseguida })
        val cerca = filtrarVitrina(estados, FiltroVitrina.CERCA)
        assertTrue(cerca.isNotEmpty() && cerca.all { VitrinaMedallas.cerca(it) })
    }

    @Test
    fun `un piloto nuevo no tiene nada conseguido ni cerca`() {
        val estados = estadosVacios()
        assertTrue(filtrarVitrina(estados, FiltroVitrina.CONSEGUIDAS).isEmpty())
        assertTrue(filtrarVitrina(estados, FiltroVitrina.CERCA).isEmpty())
    }

    @Test
    fun `el orden de la vitrina va estante a estante y en cada uno lo conseguido primero`() {
        val orden = ordenDeVitrina(estadosPrueba().reversed())
        assertEquals(25, orden.size)
        assertEquals(orden.map { it.medalla.categoria.ordinal }, orden.map { it.medalla.categoria.ordinal }.sorted())
        CategoriaVitrina.entries.forEach { categoria ->
            val estante = orden.filter { it.medalla.categoria == categoria }
            val primerSinConseguir = estante.indexOfFirst { !it.conseguida }
            if (primerSinConseguir >= 0) assertTrue(estante.drop(primerSinConseguir).none { it.conseguida })
        }
    }
}
