package app.trombito.rallycopilot.motor.repeticion

import app.trombito.rallycopilot.motor.geo.FuenteAltura
import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Casos límite del guion: trazas cortas, ida y vuelta, ruido de GPS, relieve sin datos y vídeos largos. */
class RobustezGuionTest {
    private fun generar(
        puntos: List<PuntoViaje>,
        opciones: OpcionesRepeticion = OpcionesRepeticion(duracion = DuracionVideo.CORTA_30, fps = 10),
        relieve: FuenteAltura = LlanuraPlana(0.0),
    ) = GeneradorGuion.generar(DatosViaje(5L, puntos), opciones, relieve)

    private fun comprobarBasico(g: GuionRepeticion) {
        val s = g.fotogramas.map { it.rotulos.distanciaM }
        assertTrue(s.zipWithNext().all { (a, b) -> b > a }, "s(tau) estrictamente creciente")
        assertTrue(
            g.fotogramas.all { f ->
                listOf(f.camara.posicion.x, f.camara.posicion.y, f.camara.posicion.z, f.camara.alabeoGrados)
                    .all(Double::isFinite)
            },
        )
        assertEquals(g.duracionS * g.fps + 1, g.fotogramas.size)
    }

    @Test
    fun `una traza de menos de 50 m no da video`() {
        val corta = (0..3).map { puntoLocal(it * 10.0, 0.0, it * 1_000L) }
        assertTrue(generar(corta).isEmpty())
    }

    @Test
    fun `una traza corta de 120 y de 300 m da un guion completo`() {
        for (largo in listOf(120.0, 300.0)) {
            val traza = (0..(largo / 10.0).toInt()).map { puntoLocal(it * 10.0, 0.0, it * 1_000L) }
            val g = generar(traza).single()
            comprobarBasico(g)
            assertEquals(1.0, g.fotogramas.last().progreso, 1e-9)
        }
    }

    @Test
    fun `una ida y vuelta por la misma carretera no rompe el reparto`() {
        val ida = rectaOndulada(1_500.0)
        val vuelta = ida.reversed().mapIndexed { i, p -> p.copy(tiempoMs = ida.last().tiempoMs + (i + 1) * 1_000L) }
        val g = generar(ida + vuelta).single()
        comprobarBasico(g)
        val simetrica = (0..60).map { puntoLocal(it * 10.0, 0.0, it * 1_000L) }
        val vuelta2 = simetrica.reversed().mapIndexed { i, p -> p.copy(tiempoMs = 61_000L + i * 1_000L) }
        comprobarBasico(generar(simetrica + vuelta2).single())
    }

    @Test
    fun `una parada con ruido de GPS no infla la ruta ni el arco`() {
        val azar = Random(1)
        val antes = rectaOndulada(1_000.0)
        val x0 = 1_000.0
        val ruido =
            (1..120).map {
                val t = antes.last().tiempoMs + it * 1_000L
                puntoLocal(x0 + azar.nextDouble(-3.0, 3.0), azar.nextDouble(-3.0, 3.0), t, 0.4)
            }
        val despues =
            (1..66).map { puntoLocal(x0 + it * 15.0, 0.0, antes.last().tiempoMs + 121_000L + it * 1_000L) }
        val traza = assertNotNull(LimpiezaTraza.limpiar(antes + ruido + despues, OpcionesRepeticion()))
        val esperado = 2_000.0
        assertTrue(traza.ruta.largoM in esperado * 0.95..esperado * 1.12, "largo ${traza.ruta.largoM}")
    }

    @Test
    fun `sin velocidades fiables no se descarta la traza entera`() {
        val sinVelocidad = rectaOndulada(1_000.0).map { it.copy(velocidadMs = 0.0) }
        val traza = assertNotNull(LimpiezaTraza.limpiar(sinVelocidad, OpcionesRepeticion()))
        assertTrue(traza.ruta.largoM > 900.0)
    }

    @Test
    fun `una velocidad NaN o infinita no contamina el guion`() {
        val sucia =
            rectaOndulada(2_000.0).mapIndexed { i, p ->
                when {
                    i % 7 == 0 -> p.copy(velocidadMs = Double.NaN)
                    i % 11 == 0 -> p.copy(velocidadMs = Double.POSITIVE_INFINITY)
                    else -> p
                }
            }
        val g = generar(sucia).single()
        comprobarBasico(g)
        assertTrue(g.fotogramas.all { it.rotulos.velocidadMs!!.isFinite() })
    }

    @Test
    fun `un relieve sin datos no rompe nada`() {
        val g = generar(rectaOndulada(2_000.0), relieve = { _, _ -> null }).single()
        comprobarBasico(g)
        assertTrue(g.fotogramas.all { it.rotulos.alturaM == 0.0 })
    }

    @Test
    fun `120 segundos a 30 fps dan 3601 fotogramas correctos sobre relieve`() {
        val viaje = viajeSerpenteante()
        val o = OpcionesRepeticion(duracion = DuracionVideo.LARGA_120, fps = 30)
        val t0 = System.nanoTime()
        val g = GeneradorGuion.generar(viaje.datos, o, viaje.relieve).single()
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertEquals(3_601, g.fotogramas.size)
        comprobarBasico(g)
        val proy: ProyeccionPlana = g.proyeccion
        for (f in g.fotogramas) {
            val c = f.camara.posicion
            val p = proy.aPunto(c.x, c.y)
            assertTrue(c.z >= o.exageracionVertical * viaje.relieve.altura(p.lat, p.lon)!! + 20.0)
        }
        assertTrue(ms < 60_000, "tardo $ms ms")
    }

    @Test
    fun `el suelo libre de 60 m sobre el maximo del entorno se cumple`() {
        val viaje = viajeSerpenteante()
        val o = OpcionesRepeticion(duracion = DuracionVideo.NORMAL_60, fps = 10, exageracionVertical = 1.5)
        val g = GeneradorGuion.generar(viaje.datos, o, viaje.relieve).single()
        for (f in g.fotogramas) {
            val c = f.camara.posicion
            val maximo =
                (0..8).maxOf { k ->
                    val a = if (k == 8) 0.0 else Math.PI * k / 4
                    val r = if (k == 8) 0.0 else 100.0
                    val p = g.proyeccion.aPunto(c.x + r * kotlin.math.sin(a), c.y + r * kotlin.math.cos(a))
                    1.5 * viaje.relieve.altura(p.lat, p.lon)!!
                }
            assertTrue(c.z >= maximo + 60.0 - 1.0, "fotograma ${f.indice}: ${c.z} frente a ${maximo + 60.0}")
        }
    }

    @Test
    fun `la camara empieza a subir antes de la sierra y no de golpe`() {
        val viaje = viajeSerpenteante()
        val proyeccion = ProyeccionPlana(ORIGEN_PRUEBA)
        val medio = viaje.datos.puntos[viaje.datos.puntos.size / 2]
        val sierra = SierraGaussiana(proyeccion.xDeLon(medio.lon), proyeccion.yDeLat(medio.lat), 900.0, 450.0, 0.0)
        val o = OpcionesRepeticion(duracion = DuracionVideo.NORMAL_60, fps = 10, intensidadDestacados = 0.0)
        val con =
            GeneradorGuion
                .generar(viaje.datos, o, sierra)
                .single()
                .fotogramas
                .map { it.camara.elevacionGrados }
        val llano = GeneradorGuion.generar(viaje.datos, o, LlanuraPlana(0.0)).single()
        val sin = llano.fotogramas.map { it.camara.elevacionGrados }
        val dif = con.indices.map { con[it] - sin[it] }
        val pico = dif.indices.maxBy { dif[it] }
        val primero = dif.indexOfFirst { it > 1.0 }
        assertTrue(dif[pico] > 5.0, "la sierra debe levantar la camara: ${dif[pico]}")
        assertTrue(primero in 0 until pico - 5, "empieza a subir en $primero y el maximo es en $pico")
        assertTrue(dif.zipWithNext().all { (a, b) -> abs(b - a) <= 3.0 }, "sin saltos bruscos")
    }
}
