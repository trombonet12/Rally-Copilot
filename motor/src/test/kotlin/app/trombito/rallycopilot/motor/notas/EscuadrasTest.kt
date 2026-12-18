package app.trombito.rallycopilot.motor.notas

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.longitudMetros
import app.trombito.rallycopilot.motor.vias.DatosNotasVias
import app.trombito.rallycopilot.motor.vias.EtiquetasVia
import app.trombito.rallycopilot.motor.vias.GrafoVias
import app.trombito.rallycopilot.motor.vias.IndiceVias
import app.trombito.rallycopilot.motor.vias.NodoAviso
import app.trombito.rallycopilot.motor.vias.SentidoUnico
import app.trombito.rallycopilot.motor.vias.Via
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * La escuadra de punta a punta: geometría (suavizada y medida por [DetectorCurvas]) y nota de [GeneradorNotas].
 * Regresión de «horquillas sí, escuadras ninguna»: con el suavizado de sigma 10 m una esquina de 90° nunca medía
 * 30 m de arco ni 15 m de radio, así que la regla antigua era inalcanzable.
 */
class EscuadrasTest {
    private companion object {
        /** ~0,2 m de latitud: las coordenadas de la fixture están en millonésimas de grado. */
        const val TOLERANCIA_VERTICE_GRADOS = 2e-6
    }

    private val detector = DetectorCurvas()
    private val generador = GeneradorNotas()

    private fun notas(puntos: List<PuntoGeo>): List<Nota> = generador.generar(detector.detectar(puntos))

    /** La nota de la curva de mayor ángulo de [puntos] (la esquina que se prueba). */
    private fun notaPrincipal(puntos: List<PuntoGeo>): Nota {
        val curvas = detector.detectar(puntos)
        val principal = curvas.maxByOrNull { it.anguloGrados }
        assertNotNull("no hay curvas", principal)
        return generador.generar(curvas).single { it.posicionM == principal!!.inicioM }
    }

    /** Recta, arco de [radioM] y [anguloGrados] y recta, con un punto por metro en el arco. */
    private fun esquina(
        radioM: Double,
        anguloGrados: Double,
        izquierda: Boolean = true,
    ): List<PuntoGeo> =
        TrazasDePrueba.enPlano(
            TrazasDePrueba.arcoEnMetros(radioM, anguloGrados, izquierda, 200.0, 200.0, pasoM = 1.0),
        )

    // --- Esquinas reales: vías de la Serra del recorte de test (OSM, ODbL) -----------------------------------------

    /**
     * Vértice [indice] de la vía [viaId] con ±100 m de vía a cada lado. Son esquinas de unos 90° (84° a 92°) entre
     * tramos rectos. El recorte de test es un fichero fijo, pero el caso se identifica por id e índice: se comprueba
     * que ese vértice esté en [lat], [lon] (a ~0,2 m) y que su giro caiga en [giroVertice], de modo que un recorte
     * regenerado falle aquí con un mensaje claro en vez de probar en silencio otra esquina.
     */
    private fun esquinaReal(
        viaId: Long,
        indice: Int,
        lat: Double,
        lon: Double,
        giroVertice: ClosedFloatingPointRange<Double> = 75.0..105.0,
    ): List<PuntoGeo> {
        val vias = FixturesVias.contexto.indice.vias
        val via = vias.single { it.id == viaId }
        val p = via.puntos
        assertTrue("esquina de la vía $viaId: ${p.size} puntos", indice in 1 until p.size - 1)
        assertTrue(
            "el vértice $indice de la vía $viaId ya no está en $lat, $lon: el recorte de test ha cambiado",
            abs(p[indice].lat - lat) < TOLERANCIA_VERTICE_GRADOS &&
                abs(p[indice].lon - lon) < TOLERANCIA_VERTICE_GRADOS,
        )
        val giro = abs(giroEn(p[indice - 1], p[indice], p[indice + 1]))
        assertTrue("giro del vértice $indice de la vía $viaId: $giro", giro in giroVertice)
        val enVentana =
            p.indices.filter {
                val tramo = p.subList(minOf(it, indice), maxOf(it, indice) + 1)
                tramo.zipWithNext { a, b -> a.distanciaA(b) }.sum() <= 100.0
            }
        return p.subList(maxOf(0, enVentana.first() - 1), minOf(p.size, enVentana.last() + 2))
    }

    private fun giroEn(
        a: PuntoGeo,
        b: PuntoGeo,
        c: PuntoGeo,
    ): Double {
        val k = cos(Math.toRadians(b.lat))
        val r1 = atan2(b.lat - a.lat, (b.lon - a.lon) * k)
        val r2 = atan2(c.lat - b.lat, (c.lon - b.lon) * k)
        return Math.toDegrees((r2 - r1 + 3 * PI) % (2 * PI) - PI)
    }

    private fun assertEsEscuadra(
        viaId: Long,
        indice: Int,
        lat: Double,
        lon: Double,
    ) {
        val nota = notaPrincipal(esquinaReal(viaId, indice, lat, lon))
        assertEquals("vía $viaId vértice $indice: $nota", setOf(Modificador.ESCUADRA), nota.modificadores)
        assertEquals(3, nota.grado)
    }

    @Test
    fun `una esquina de 90 grados de una pista de la Serra es una escuadra`() =
        assertEsEscuadra(53562793L, 6, 39.745995, 2.928156)

    @Test
    fun `un giro en L de una pista con curva suave despues es una escuadra`() =
        assertEsEscuadra(144079176L, 8, 39.751742, 2.920497)

    @Test
    fun `una esquina cerca del inicio de una pista es una escuadra`() =
        assertEsEscuadra(163596887L, 2, 39.758407, 2.873001)

    @Test
    fun `una esquina a derechas es una escuadra`() = assertEsEscuadra(514820488L, 10, 39.756232, 2.91519)

    @Test
    fun `una esquina de 91 grados repartida en dos vertices es una escuadra`() =
        assertEsEscuadra(514860601L, 1, 39.736281, 2.893321)

    @Test
    fun `una esquina de 84 grados sigue siendo una escuadra`() = assertEsEscuadra(32660445L, 13, 39.756105, 2.9308)

    // --- Esquinas sintéticas -------------------------------------------------------------------------------------

    @Test
    fun `una esquina casi sin radio a izquierda y a derecha es una escuadra`() {
        for (izquierda in listOf(true, false)) {
            val nota = notaPrincipal(esquina(radioM = 2.0, anguloGrados = 90.0, izquierda = izquierda))
            assertEquals(setOf(Modificador.ESCUADRA), nota.modificadores)
            assertEquals(if (izquierda) Direccion.IZQUIERDA else Direccion.DERECHA, nota.direccion)
            assertEquals("${if (izquierda) "izquierda" else "derecha"} escuadra", FrasesNota.frase(nota))
        }
    }

    @Test
    fun `una esquina de radio 5 m es una escuadra`() {
        assertEquals(setOf(Modificador.ESCUADRA), notaPrincipal(esquina(5.0, 90.0)).modificadores)
    }

    @Test
    fun `una curva de 90 grados de radio real 15 m es una escuadra`() {
        val nota = notaPrincipal(esquina(15.0, 90.0))
        assertEquals(setOf(Modificador.ESCUADRA), nota.modificadores)
        assertEquals(3, nota.grado)
    }

    @Test
    fun `una curva de 90 grados redondeada de 20 a 25 m de radio no es una escuadra`() {
        listOf(20.0, 25.0).forEach { radio ->
            val nota = notaPrincipal(esquina(radio, 90.0))
            assertFalse("R $radio: $nota", Modificador.ESCUADRA in nota.modificadores)
            assertTrue("R $radio: grado ${nota.grado}", nota.grado in 3..4)
        }
    }

    @Test
    fun `una curva abierta de 40 m de radio no es una escuadra`() {
        val nota = notaPrincipal(esquina(40.0, 90.0))
        assertFalse(Modificador.ESCUADRA in nota.modificadores)
    }

    @Test
    fun `una curva cerrada de 150 a 170 grados con R 20 m sigue siendo un uno o un dos y no una escuadra`() {
        listOf(150.0, 170.0).forEach { angulo ->
            val nota = notaPrincipal(esquina(20.0, angulo))
            assertFalse(Modificador.ESCUADRA in nota.modificadores)
            assertTrue("$angulo°: grado ${nota.grado}", nota.grado in 1..2)
        }
    }

    @Test
    fun `una horquilla de mas de 180 grados sigue siendo horquilla y no escuadra`() {
        val nota = notaPrincipal(esquina(8.0, 200.0))
        assertEquals(null, nota.grado)
        assertTrue(nota.modificadores.none { it == Modificador.ESCUADRA })
        assertTrue(FrasesNota.frase(nota).startsWith("horquilla"))
    }

    @Test
    fun `una esquina de 60, 70 o 125 grados no es una escuadra aunque sea cerrada`() {
        listOf(60.0, 70.0, 125.0).forEach { angulo ->
            assertFalse(Modificador.ESCUADRA in notaPrincipal(esquina(3.0, angulo)).modificadores)
        }
    }

    @Test
    fun `una rotonda de 15 m de radio recorrida entera no da una escuadra`() {
        val vuelta = TrazasDePrueba.arcoEnMetros(15.0, 360.0, entradaM = 150.0, salidaM = 150.0, pasoM = 1.0)
        assertTrue(notas(TrazasDePrueba.enPlano(vuelta)).none { Modificador.ESCUADRA in it.modificadores })
    }

    // --- Ruido del GPS ---------------------------------------------------------------------------------------------

    @Test
    fun `el ruido del GPS en una recta no genera escuadras ni curvas cerradas`() {
        repeat(20) { semilla ->
            val azar = Random(semilla)
            val recta =
                (0 until 80).map { i ->
                    (i * 14.0 + azar.nextDouble(-3.0, 3.0)) to azar.nextDouble(-3.0, 3.0)
                }
            val notas = notas(TrazasDePrueba.enPlano(recta))
            assertTrue("semilla $semilla: $notas", notas.none { Modificador.ESCUADRA in it.modificadores })
            assertTrue("semilla $semilla: $notas", notas.all { (it.grado ?: 0) >= 5 })
        }
    }

    @Test
    fun `un punto suelto del GPS a 25 m del eje se descarta y no genera curvas`() {
        val recta = (0 until 40).map { it * 14.0 to 0.0 }
        val conPico = recta.mapIndexed { i, (x, y) -> if (i == 20) x to 25.0 else x to y }
        assertTrue(detector.detectar(TrazasDePrueba.enPlano(conPico)).isEmpty())
        assertTrue(notas(TrazasDePrueba.enPlano(conPico)).isEmpty())
    }

    @Test
    fun `un pico del GPS no desplaza las distancias de la traza`() {
        val recta = (0 until 60).map { it * 14.0 to 0.0 }
        val puntos = TrazasDePrueba.enPlano(recta.mapIndexed { i, (x, y) -> if (i == 20) x to 25.0 else x to y })
        val traza = Remuestreo.remuestrear(puntos)
        assertEquals(puntos.longitudMetros(), traza.s.last(), Remuestreo.PASO_M + 0.5)
    }

    @Test
    fun `un pico del GPS en mitad de una esquina real no la estropea`() {
        val base = TrazasDePrueba.arcoEnMetros(5.0, 90.0, entradaM = 280.0, salidaM = 280.0, pasoM = 14.0)
        val conPico = base.mapIndexed { i, (x, y) -> if (i == 5) (x + 25.0) to y else x to y }
        val nota = notaPrincipal(TrazasDePrueba.enPlano(conPico))
        assertEquals(setOf(Modificador.ESCUADRA), nota.modificadores)
    }

    @Test
    fun `una esquina o una horquilla de pocos puntos no se toman por picos`() {
        listOf(90.0, 175.0).forEach { angulo ->
            val puntos = TrazasDePrueba.enPlano(TrazasDePrueba.arcoEnMetros(2.0, angulo, pasoM = 14.0))
            val curva = detector.detectar(puntos).maxByOrNull { it.anguloGrados }!!
            assertEquals("$angulo°", angulo, curva.anguloGrados, 8.0)
        }
    }

    @Test
    fun `una traza sin picos conserva sus distancias exactas`() {
        val puntos = TrazasDePrueba.enPlano(TrazasDePrueba.arcoEnMetros(40.0, 90.0))
        val traza = Remuestreo.remuestrear(puntos)
        assertEquals(traza.s.indices.map { it * Remuestreo.PASO_M }, traza.s.toList())
    }

    // --- Horquillas --------------------------------------------------------------------------------------------------

    @Test
    fun `una horquilla cerrada de 170 a 180 grados es horquilla aunque no pase de 180`() {
        listOf(170.0 to 8.0, 175.0 to 5.0, 180.0 to 6.0, 170.0 to 10.0).forEach { (angulo, radio) ->
            val nota = notaPrincipal(esquina(radio, angulo))
            assertEquals("$angulo° R $radio: $nota", null, nota.grado)
            assertTrue(FrasesNota.frase(nota).startsWith("horquilla"))
        }
    }

    @Test
    fun `una curva de 170 a 180 grados abierta o larga sigue siendo un uno`() {
        listOf(170.0 to 15.0, 175.0 to 20.0, 175.0 to 30.0, 175.0 to 60.0).forEach { (angulo, radio) ->
            val nota = notaPrincipal(esquina(radio, angulo))
            assertEquals("$angulo° R $radio: $nota", 1, nota.grado)
        }
    }

    private fun assertHorquillasReales(
        viaId: Long,
        indice: Int,
        lat: Double,
        lon: Double,
        cuantas: Int,
    ) {
        // El vértice que se localiza es una esquina de ~75° a ~86° dentro de la horquilla: se acota a 60°..120°.
        val puntos = esquinaReal(viaId, indice, lat, lon, giroVertice = 60.0..120.0)
        val curvas = detector.detectar(puntos).filter { it.anguloGrados >= 165.0 }
        val notas = generador.generar(detector.detectar(puntos))
        assertEquals("vía $viaId: curvas de 165° o más", cuantas, curvas.size)
        curvas.forEach { c ->
            assertNull("vía $viaId: $c", notas.single { it.posicionM == c.inicioM }.grado)
        }
    }

    @Test
    fun `una horquilla de 179 grados de una pista de la Serra es horquilla`() =
        assertHorquillasReales(42944937L, 22, 39.759399, 2.71518, 1)

    @Test
    fun `una horquilla de 170 grados de una pista de la Serra es horquilla`() =
        assertHorquillasReales(163691462L, 50, 39.759403, 2.651149, 1)

    @Test
    fun `dos horquillas seguidas de una pista de la Serra son horquillas`() {
        assertHorquillasReales(84207479L, 34, 39.753612, 2.852591, 2)
        assertHorquillasReales(1127721632L, 50, 39.758178, 2.721682, 2)
    }

    @Test
    fun `las curvas uno largas de la Ma-10 siguen siendo un uno y no horquillas`() {
        val ma10 = TrazasDePrueba.cargarGpx("ma-10-soller-lluc.gpx")
        val curvas = detector.detectar(ma10)
        val notas = generador.generar(curvas)
        val abiertas = curvas.filter { it.anguloGrados in 165.0..179.5 }
        assertTrue("sin curvas de 165° a 179° en la Ma-10", abiertas.isNotEmpty())
        abiertas.forEach { c -> assertEquals("curva $c", 1, notas.single { it.posicionM == c.inicioM }.grado) }
    }

    // --- Rotondas ----------------------------------------------------------------------------------------------------

    private fun contextoDe(
        vias: List<Via>,
        etiquetas: Map<Long, EtiquetasVia> = emptyMap(),
        nodos: List<NodoAviso> = emptyList(),
    ) = ContextoVias(IndiceVias(vias), GrafoVias(vias), DatosNotasVias(etiquetas, nodos, emptyMap()))

    private fun via(
        id: Long,
        puntos: List<PuntoGeo>,
        sentido: SentidoUnico = SentidoUnico.NO,
        junction: String? = null,
    ) = Via(id, "secondary", null, null, null, sentido, null, null, puntos, junction = junction)

    private fun hojaPorVia(
        ruta: List<PuntoGeo>,
        junction: String?,
    ): HojaNotas {
        val etiquetas = mapOf(1L to EtiquetasVia(null, null, junction, null, null, null, null))
        return GeneradorHoja(contexto = contextoDe(listOf(via(1L, ruta)), etiquetas)).generar(ruta)
    }

    @Test
    fun `una esquina de 90 grados en una via de rotonda no se canta y en una via normal es escuadra`() {
        val ruta = esquina(radioM = 5.0, anguloGrados = 90.0)
        val normal = hojaPorVia(ruta, junction = null)
        assertEquals(setOf(Modificador.ESCUADRA), normal.notas.single().modificadores)
        listOf("roundabout", "circular").forEach { junction ->
            val rotonda = hojaPorVia(ruta, junction = junction)
            assertTrue("$junction: ${rotonda.notas}", rotonda.notas.isEmpty())
            assertEquals(listOf(TipoAviso.ROTONDA), rotonda.avisos.map { it.tipo })
        }
    }

    @Test
    fun `una vuelta de 175 grados en una rotonda no es horquilla ni nada`() {
        val ruta = esquina(radioM = 6.0, anguloGrados = 175.0)
        assertNull(hojaPorVia(ruta, junction = null).notas.single().grado)
        assertTrue(hojaPorVia(ruta, junction = "roundabout").notas.isEmpty())
    }

    @Test
    fun `una curva que solo se solapa en parte con la rotonda tampoco se canta`() {
        val ruta = esquina(radioM = 5.0, anguloGrados = 90.0)
        // Un punto por metro: la rotonda empieza a 215 m, cuando la curva (de ~175 a ~225 m) ya ha empezado.
        val corte = 215
        val normal = via(1L, ruta.subList(0, corte + 1))
        val anillo = via(2L, ruta.subList(corte, ruta.size))
        val etiquetas = mapOf(2L to EtiquetasVia(null, null, "roundabout", null, null, null, null))
        val sinRotonda = GeneradorHoja(contexto = contextoDe(listOf(via(1L, ruta)))).generar(ruta)
        assertEquals(1, sinRotonda.notas.size)
        val conAnillo = GeneradorHoja(contexto = contextoDe(listOf(normal, anillo), etiquetas)).generar(ruta)
        assertTrue(conAnillo.notas.isEmpty())
    }

    @Test
    fun `una mini rotonda de un solo nodo tampoco da escuadra`() {
        val ruta = esquina(radioM = 5.0, anguloGrados = 90.0)
        val vias = listOf(via(1L, ruta))
        val mini = listOf(NodoAviso(ruta[ruta.size / 2], "mini_roundabout"))
        val sinRotonda = GeneradorHoja(contexto = contextoDe(vias)).generar(ruta)
        val con = GeneradorHoja(contexto = contextoDe(vias, nodos = mini)).generar(ruta)
        assertEquals(setOf(Modificador.ESCUADRA), sinRotonda.notas.single().modificadores)
        assertTrue(con.notas.isEmpty())
        assertTrue(con.avisos.any { it.tipo == TipoAviso.ROTONDA })
    }

    @Test
    fun `la rotonda se canta con su salida`() {
        assertEquals("rotonda, tercera salida", Aviso(0.0, TipoAviso.ROTONDA, salidaRotonda = 3).frase)
        assertEquals("rotonda, primera salida", Aviso(0.0, TipoAviso.ROTONDA, salidaRotonda = 1).palabra)
        assertEquals("rotonda", Aviso(0.0, TipoAviso.ROTONDA).frase)
        assertEquals("rotonda", Aviso(0.0, TipoAviso.ROTONDA, salidaRotonda = 11).frase)
        assertEquals("stop", Aviso(0.0, TipoAviso.STOP, salidaRotonda = 3).frase)
    }

    /** Anillo de 8 nodos (R 30 m) con ramales de entrada y salida; la ruta entra por el sur y sale por el oeste. */
    @Test
    fun `una rotonda real del grafo canta la tercera salida y no deja notas de curva`() {
        fun enPolares(
            metros: Double,
            k: Int,
        ) = TrazasDePrueba
            .enPlano(listOf(metros * cos(Math.toRadians(45.0 * k)) to metros * sin(Math.toRadians(45.0 * k))))
            .single()

        fun nodo(k: Int) = enPolares(30.0, k)

        fun lejos(k: Int) = enPolares(100.0, k)
        val anillo = via(100L, (0..8).map { nodo(it % 8) }, junction = "roundabout")
        val ramales = listOf(6, 0, 2, 4).map { via(200L + it, listOf(nodo(it), lejos(it))) }
        val ruta = listOf(lejos(6)) + (6..12).map { nodo(it % 8) } + listOf(lejos(4))
        val hoja = GeneradorHoja(contexto = contextoDe(listOf(anillo) + ramales)).generar(ruta)
        assertEquals(3, hoja.avisos.single { it.tipo == TipoAviso.ROTONDA }.salidaRotonda)
        assertEquals("rotonda, tercera salida", hoja.elementos.first { it is ElementoHoja.DeAviso }.frase)
        assertTrue(hoja.notas.isEmpty())
    }
}
