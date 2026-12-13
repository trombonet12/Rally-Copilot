package app.trombito.rallycopilot.motor.repeticion

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** El guion de planos y la cámara sobre unos destacados a mano, para cubrir todos los planos. */
class PlanificadorTest {
    private val viaje = viajeSerpenteante()
    private val ruta = assertNotNull(LimpiezaTraza.limpiar(viaje.datos.puntos, OpcionesRepeticion())).ruta
    private val escena = Escena.crear(ruta, viaje.relieve, OpcionesRepeticion())
    private val terreno = escena.terreno
    private val reparto = RepartoTiempo.crear(ruta.s, DoubleArray(ruta.n) { 1.0 }, 100.0)

    private fun candidato(
        fraccion: Double,
        tipo: TipoDestacado,
    ) = Candidato(ruta.largoM * fraccion, 5.0, tipo, tipo.name, null)

    private val destacados =
        listOf(
            candidato(0.18, TipoDestacado.PICO_G),
            candidato(0.24, TipoDestacado.SALIDA_TRAMO),
            candidato(0.35, TipoDestacado.VELOCIDAD_MAXIMA),
            candidato(0.53, TipoDestacado.PICO_G),
            candidato(0.61, TipoDestacado.PICO_G),
            candidato(0.82, TipoDestacado.CUMBRE),
        )

    private fun planificar(opciones: OpcionesRepeticion = OpcionesRepeticion()) =
        Planificador(escena, reparto, opciones, Random(5)).planificar(destacados)

    @Test
    fun `reglas del guion de planos`() {
        val ventanas = planificar()
        val planos = ventanas.map { it.plano }
        val sinGenerales = planos.filter { it != TipoPlano.GENERAL }
        assertEquals(
            listOf(
                TipoPlano.DESPEGUE,
                TipoPlano.ORBITA,
                TipoPlano.LATERAL,
                TipoPlano.ORBITA,
                TipoPlano.CENITAL,
                TipoPlano.ORBITA,
                TipoPlano.LLEGADA,
            ),
            sinGenerales,
            "la segunda orbita seguida pasa a cenital y la salida de tramo no tiene plano propio",
        )
        val cerrados = setOf(TipoPlano.DESPEGUE, TipoPlano.ORBITA, TipoPlano.LATERAL, TipoPlano.LLEGADA)
        val seguidos = planos.zipWithNext().any { (a, b) -> a in cerrados && b in cerrados }
        assertTrue(!seguidos, "siempre un plano abierto: $planos")
        assertEquals(4, planos.count { it == TipoPlano.GENERAL })
        assertEquals(TipoPlano.DESPEGUE, planos.first())
        assertEquals(TipoPlano.LLEGADA, planos.last())
        assertTrue(ventanas.zipWithNext().all { (a, b) -> a.hasta <= b.desde + 1e-9 }, "sin solapes")
        assertTrue(ventanas.all { it.desde >= 0.0 && it.hasta <= 100.0 && it.hasta > it.desde })
    }

    @Test
    fun `sin intensidad de orbitas las orbitas pasan a laterales`() {
        val planos = planificar(OpcionesRepeticion(intensidadOrbitas = 0.0)).map { it.plano }
        assertTrue(TipoPlano.ORBITA !in planos)
        assertTrue(TipoPlano.LATERAL in planos)
    }

    @Test
    fun `el barrido de una orbita cabe en la velocidad angular maxima`() {
        val orbitas = planificar(OpcionesRepeticion(intensidadOrbitas = 2.0)).filter { it.plano == TipoPlano.ORBITA }
        assertTrue(orbitas.isNotEmpty())
        for (o in orbitas) assertTrue(o.barrido <= BARRIDO_MAX_POR_S * (o.hasta - o.desde) + 1e-9)
        val llegada = planificar().last()
        assertTrue(llegada.barrido <= BARRIDO_MAX_POR_S * (llegada.hasta - llegada.desde) + 1e-9)
    }

    @Test
    fun `la intensidad de las orbitas cambia el barrido`() {
        fun barrido(intensidad: Double) =
            planificar(OpcionesRepeticion(intensidadOrbitas = intensidad))
                .first { it.plano == TipoPlano.ORBITA }
                .barrido
        assertTrue(barrido(2.0) > barrido(0.5), "${barrido(2.0)} frente a ${barrido(0.5)}")
    }

    @Test
    fun `la orbita gira por el lado mas bajo del relieve`() {
        val signo =
            Planificador(
                escena,
                reparto,
                OpcionesRepeticion(),
                Random(1),
            ).signoBajo(ruta.largoM / 2, 90.0, 250.0)
        val rumbo = ruta.rumboEn(ruta.largoM / 2)
        val x = ruta.xEn(ruta.largoM / 2)
        val y = ruta.yEn(ruta.largoM / 2)

        fun altura(s: Int): Double {
            val az = Math.toRadians(rumbo + 180.0 + s * 90.0)
            return terreno.altura(x + 250.0 * kotlin.math.sin(az), y + 250.0 * kotlin.math.cos(az))
        }
        assertTrue(altura(signo) <= altura(-signo))
    }

    @Test
    fun `con el relieve plano el lado se decide con la semilla y es estable`() {
        val llano = Escena.crear(ruta, LlanuraPlana(), OpcionesRepeticion())
        val a = Planificador(llano, reparto, OpcionesRepeticion(), Random(3)).signoBajo(1_000.0, 90.0, 250.0)
        val b = Planificador(llano, reparto, OpcionesRepeticion(), Random(3)).signoBajo(1_000.0, 90.0, 250.0)
        assertEquals(a, b)
        assertTrue(a == 1 || a == -1)
    }

    @Test
    fun `la camara cumple las propiedades en todos los planos y en los dos formatos`() {
        val ventanas = planificar()
        val pesos = PesosTiempo.calcular(ruta, emptyList(), destacados, 1.0)
        for (perfil in PerfilFormato.entries) {
            val t = ConstructorCamara(escena, PlanGuion(reparto, pesos, ventanas), perfil, 10, Random(9)).construir()
            assertEquals(1_001, t.camaras.size)
            assertEquals(TipoPlano.entries.toSet(), t.planos.toSet(), "salen todos los planos")
            for ((i, c) in t.camaras.withIndex()) {
                val p = c.posicion
                assertTrue(p.z >= terreno.altura(p.x, p.y) + 20.0, "fotograma $i bajo el terreno")
            }
            for ((a, b) in t.camaras.zipWithNext()) {
                var giro = abs(b.acimutGrados - a.acimutGrados) % 360.0
                if (giro > 180.0) giro = 360.0 - giro
                assertTrue(giro * 10 <= GIRO_MAX_GRADOS_S + 0.5)
                assertTrue(abs(b.elevacionGrados - a.elevacionGrados) * 10 <= INCLINACION_MAX_GRADOS_S + 0.5)
            }
        }
    }

    @Test
    fun `los cortes de plano caen en un golpe de la musica a menos de 0,4 s`() {
        val golpes = List(200) { 0.37 + it * 0.5 }
        val sin = planificar()
        val con = Planificador(escena, reparto, OpcionesRepeticion(), Random(5), golpes).planificar(destacados)
        assertEquals(sin.map { it.plano }, con.map { it.plano }, "alinear no cambia los planos")
        val cortes = con.flatMap { listOf(it.desde, it.hasta) }.filter { it > 1e-9 && it < 100.0 - 1e-9 }
        for (c in cortes) assertTrue(golpes.any { abs(it - c) < 1e-9 }, "el corte $c no cae en un golpe")
        for ((a, b) in sin.zip(con)) {
            assertTrue(abs(a.desde - b.desde) <= 0.4 + 1e-9 && abs(a.hasta - b.hasta) <= 0.4 + 1e-9)
        }
        assertTrue(con.zipWithNext().all { (a, b) -> a.hasta <= b.desde + 1e-9 }, "sin solapes")
        for (o in con.filter { it.plano == TipoPlano.ORBITA }) {
            assertTrue(o.barrido <= BARRIDO_MAX_POR_S * (o.hasta - o.desde) + 1e-9)
        }
    }

    @Test
    fun `sin golpes cercanos los cortes no se mueven`() {
        val lejos = listOf(0.01)
        val con = Planificador(escena, reparto, OpcionesRepeticion(), Random(5), lejos).planificar(destacados)
        val sin = planificar()
        assertEquals(sin.map { it.desde to it.hasta }, con.map { it.desde to it.hasta })
    }
}
