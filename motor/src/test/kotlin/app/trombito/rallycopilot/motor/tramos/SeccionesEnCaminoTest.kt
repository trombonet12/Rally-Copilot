package app.trombito.rallycopilot.motor.tramos

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeccionesEnCaminoTest {
    private val origen = PuntoGeo(39.7, 2.9)

    /** Trozo de camino de [desdeM] a [hastaM] (no se mira la geometría); por defecto, un tramo entero. */
    @Suppress("LongParameterList") // fixture: cada campo de TramoEnCamino con su valor por defecto
    private fun tramo(
        id: String,
        desdeM: Double,
        hastaM: Double,
        empiezaEnSalida: Boolean = true,
        acabaEnMeta: Boolean = true,
        tramoDesdeM: Double = 0.0,
        tramoHastaM: Double = hastaM - desdeM,
    ) = TramoEnCamino(
        tramoId = id,
        desdeM = desdeM,
        hastaM = hastaM,
        geometria = listOf(origen, origen),
        salida = origen,
        meta = origen,
        empiezaEnSalida = empiezaEnSalida,
        acabaEnMeta = acabaEnMeta,
        tramoDesdeM = tramoDesdeM,
        tramoHastaM = tramoHastaM,
    )

    /** Pasada local de [longitudM] m a [velocidadMs] m/s con una marca cada 100 m. */
    private fun pasada(
        id: String,
        velocidadMs: Double,
        longitudM: Double,
    ): Pasada {
        val distancias = generateSequence(0.0) { it + 100.0 }.takeWhile { it < longitudM }.toList() + longitudM
        val marcas = distancias.map { MarcaTiempo(it, Math.round(it / velocidadMs * 1000.0)) }
        return Pasada(id, marcas, marcas.last().tMs)
    }

    private val a = tramo("a", 0.0, 1_000.0)
    private val b = tramo("b", 1_300.0, 2_300.0)
    private val c = tramo("c", 2_600.0, 3_600.0)

    @Test
    fun `tres tramos con huecos de 300 m forman una sola seccion`() {
        val secciones = secciones(listOf(a, b, c))
        assertEquals(1, secciones.size)
        val s = secciones.single()
        assertEquals(listOf(a, b, c), s.tramos)
        assertEquals(0.0, s.desdeM, 0.0)
        assertEquals(3_600.0, s.hastaM, 0.0)
        assertEquals(3_600.0, s.longitudM, 0.0)
        assertEquals(listOf(1_000.0 to 1_300.0, 2_300.0 to 2_600.0), s.huecos.map { it.desdeM to it.hastaM })
    }

    @Test
    fun `un hueco de 700 m parte la ruta en dos secciones`() {
        val lejano = tramo("c", 3_000.0, 4_000.0) // hueco de 700 m tras b
        val secciones = secciones(listOf(a, b, lejano))
        assertEquals(2, secciones.size)
        assertEquals(listOf(a, b), secciones[0].tramos)
        assertEquals(listOf(lejano), secciones[1].tramos)
        assertEquals(3_000.0, secciones[1].desdeM, 0.0)
        assertTrue(secciones[1].huecos.isEmpty())
    }

    @Test
    fun `un hueco justo de 500 m todavia une`() {
        val justo = tramo("b", 1_500.0, 2_500.0)
        assertEquals(1, secciones(listOf(a, justo)).size)
        val pasado = tramo("b", 1_500.5, 2_500.5)
        assertEquals(2, secciones(listOf(a, pasado)).size)
    }

    @Test
    fun `el hueco maximo es parametrizable`() {
        assertEquals(2, secciones(listOf(a, b), huecoMaxM = 200.0).size)
        assertEquals(1, secciones(listOf(a, b), huecoMaxM = 300.0).size)
    }

    @Test
    fun `un tramo desconocido al principio queda fuera de la seccion`() {
        // Antes del primer tramo conocido hay 2 km de carretera sin tramo: no forman parte de ninguna seccion.
        val primero = tramo("a", 2_000.0, 3_000.0)
        val segundo = tramo("b", 3_200.0, 4_200.0)
        val s = secciones(listOf(primero, segundo)).single()
        assertEquals(2_000.0, s.desdeM, 0.0)
        assertEquals(4_200.0, s.hastaM, 0.0)
        assertEquals(2_200.0, s.longitudM, 0.0) // sin contar los 2 km iniciales
    }

    @Test
    fun `tramos solapados no se unen`() {
        val solapado = tramo("b", 900.0, 1_900.0) // empieza 100 m antes de la meta de a
        val secciones = secciones(listOf(a, solapado))
        assertEquals(2, secciones.size)
        assertEquals(listOf(a), secciones[0].tramos)
        assertEquals(listOf(solapado), secciones[1].tramos)
    }

    @Test
    fun `un solape de unos metros por el muestreo se tolera`() {
        val casiPegado = tramo("b", 990.0, 1_900.0) // 10 m de solape con la meta de a
        assertEquals(1, secciones(listOf(a, casiPegado)).size)
    }

    @Test
    fun `tramos pegados sin hueco se unen`() {
        val pegado = tramo("b", 1_000.0, 2_000.0)
        val s = secciones(listOf(a, pegado)).single()
        assertTrue(s.huecos.isEmpty())
        assertEquals(2_000.0, s.longitudM, 0.0)
    }

    @Test
    fun `no une si el anterior no acaba en su meta o el siguiente no empieza en su salida`() {
        val cortadoAlFinal = tramo("a", 0.0, 1_000.0, acabaEnMeta = false)
        assertEquals(2, secciones(listOf(cortadoAlFinal, b)).size)
        val cortadoAlPrincipio = tramo("b", 1_300.0, 2_300.0, empiezaEnSalida = false)
        assertEquals(2, secciones(listOf(a, cortadoAlPrincipio)).size)
    }

    @Test
    fun `el primero puede no empezar en su salida y el ultimo no acabar en su meta`() {
        val primero = tramo("a", 0.0, 1_000.0, empiezaEnSalida = false)
        val ultimo = tramo("c", 2_600.0, 3_600.0, acabaEnMeta = false)
        val s = secciones(listOf(primero, b, ultimo)).single()
        assertEquals(3, s.tramos.size)
    }

    @Test
    fun `un tramo intermedio recortado rompe la cadena`() {
        val medioCortado = tramo("b", 1_300.0, 2_300.0, empiezaEnSalida = false, acabaEnMeta = false)
        val secciones = secciones(listOf(a, medioCortado, c))
        assertEquals(3, secciones.size)
    }

    @Test
    fun `un tramo solo es una seccion valida`() {
        val s = secciones(listOf(a)).single()
        assertEquals(listOf(a), s.tramos)
        assertEquals("a", s.id)
        assertTrue(s.huecos.isEmpty())
    }

    @Test
    fun `sin tramos no hay secciones`() {
        assertTrue(secciones(emptyList()).isEmpty())
    }

    @Test
    fun `ordena por distancia aunque lleguen desordenados`() {
        val s = secciones(listOf(c, a, b)).single()
        assertEquals(listOf(a, b, c), s.tramos)
    }

    @Test
    fun `el id de la seccion une los ids de sus tramos con mas`() {
        assertEquals("a+b+c", secciones(listOf(a, b, c)).single().id)
        val lejano = tramo("c", 3_000.0, 4_000.0)
        assertEquals(listOf("a+b", "c"), secciones(listOf(a, b, lejano)).map { it.id })
    }

    @Test
    fun `el id es el mismo con la misma ruta y distinto si cambian los tramos`() {
        assertEquals(secciones(listOf(a, b)).single().id, secciones(listOf(b, a)).single().id)
        // a y c distan 1,6 km (más que el hueco máximo): b y c, 300 m, sí forman una sección.
        assertEquals("b+c", secciones(listOf(b, c)).single().id)
        assertTrue(secciones(listOf(a, b)).single().id != secciones(listOf(b, c)).single().id)
    }

    @Test
    fun `trozos ideales intercalan los huecos sin pasada`() {
        val pa = pasada("a", 10.0, 1_000.0)
        val pb = pasada("b", 20.0, 1_000.0)
        val pc = pasada("c", 25.0, 1_000.0)
        val mejores = mapOf("a" to pa, "b" to pb, "c" to pc)
        val trozos = trozosIdeales(secciones(listOf(a, b, c)).single()) { mejores[it] }
        assertEquals(listOf(1_000.0, 300.0, 1_000.0, 300.0, 1_000.0), trozos.map { it.longitudM })
        assertEquals(listOf(pa, null, pb, null, pc), trozos.map { it.pasada })
        assertTrue(trozos.all { it.desdeM == 0.0 })
    }

    @Test
    fun `trozos ideales con un tramo sin mejor pasada lo dejan sin pasada`() {
        val pa = pasada("a", 10.0, 1_000.0)
        val trozos = trozosIdeales(secciones(listOf(a, b)).single()) { if (it == "a") pa else null }
        assertEquals(listOf(pa, null, null), trozos.map { it.pasada })
        assertEquals(listOf(1_000.0, 300.0, 1_000.0), trozos.map { it.longitudM })
    }

    @Test
    fun `trozos ideales de un tramo recortado usan el trozo recorrido de su pasada`() {
        // La ruta solo recorre del metro 200 al 800 del tramo.
        val parcial = tramo("a", 0.0, 600.0, empiezaEnSalida = false, tramoDesdeM = 200.0, tramoHastaM = 800.0)
        val pa = pasada("a", 10.0, 1_000.0)
        val t = trozosIdeales(secciones(listOf(parcial)).single()) { pa }.single()
        assertEquals(600.0, t.longitudM, 0.0)
        assertEquals(200.0, t.desdeM, 0.0)
        assertEquals(pa, t.pasada)
    }

    @Test
    fun `trozos ideales alimentan el fantasma ideal con la distancia de la seccion`() {
        val mejores =
            mapOf(
                "a" to pasada("a", 10.0, 1_000.0), // 100 s
                "b" to pasada("b", 20.0, 1_000.0), // 50 s
                "c" to pasada("c", 25.0, 1_000.0), // 40 s
            )
        val s = secciones(listOf(a, b, c)).single()
        val ideal = FantasmaIdeal.de(s.id, trozosIdeales(s) { mejores[it] })
        assertNotNull(ideal)
        assertEquals("a+b+c", ideal!!.tramoId)
        assertEquals(s.longitudM, ideal.tiempos.last().distanciaM, 1e-6)
        // Huecos de 300 m a la velocidad de sus vecinos (15 m/s de media entre a y b, etc.): total > suma de tramos.
        assertTrue(ideal.totalMs > 190_000L)
    }

    @Test
    fun `un hueco mayor que el maximo del fantasma no se rellena asi que no hay ideal`() {
        val s = secciones(listOf(a, tramo("b", 1_900.0, 2_900.0)), huecoMaxM = 1_000.0).single()
        val ideal = FantasmaIdeal.de(s.id, trozosIdeales(s) { pasada(it, 10.0, 1_000.0) })
        assertNull(ideal) // 900 m sin pasada > FantasmaIdeal.HUECO_MAX_M
    }
}
