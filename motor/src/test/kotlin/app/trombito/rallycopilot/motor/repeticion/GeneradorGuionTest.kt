package app.trombito.rallycopilot.motor.repeticion

import app.trombito.rallycopilot.motor.geo.FuenteAltura
import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Propiedades de § 2.5 de `docs/investigacion/repeticion-3d.md` sobre el guion completo. */
class GeneradorGuionTest {
    private val viaje = viajeSerpenteante()

    private fun generar(
        opciones: OpcionesRepeticion = OpcionesRepeticion(),
        datos: DatosViaje = viaje.datos,
        relieve: FuenteAltura = viaje.relieve,
    ) = GeneradorGuion.generar(datos, opciones, relieve)

    private fun unico(opciones: OpcionesRepeticion = OpcionesRepeticion()) = generar(opciones).single()

    private fun terrenoEn(
        g: GuionRepeticion,
        exageracion: Double,
        x: Double,
        y: Double,
    ): Double {
        val p = g.proyeccion.aPunto(x, y)
        return exageracion * (viaje.relieve.altura(p.lat, p.lon) ?: 0.0)
    }

    private val unaPorFormato =
        listOf(
            OpcionesRepeticion(formato = FormatoVideo.VERTICAL_9_16),
            OpcionesRepeticion(formato = FormatoVideo.HORIZONTAL_16_9),
        )

    // ---- duración y reparto del tiempo

    @Test
    fun `la duracion automatica sale de los kilometros`() {
        assertEquals(30, GeneradorGuion.duracionAutomaticaS(5_000.0))
        assertEquals(49, GeneradorGuion.duracionAutomaticaS(36_300.0))
        assertEquals(60, GeneradorGuion.duracionAutomaticaS(80_000.0))
    }

    @Test
    fun `la duracion elegida sale exacta con un fotograma por instante`() {
        val casos =
            listOf(
                DuracionVideo.CORTA_30 to 30,
                DuracionVideo.NORMAL_60 to 60,
                DuracionVideo.LARGA_120 to 120,
                DuracionVideo.AUTOMATICA to GeneradorGuion.duracionAutomaticaS(largoOriginalM(viaje.datos.puntos)),
            )
        for ((duracion, segundos) in casos) {
            val g = unico(OpcionesRepeticion(duracion = duracion, fps = 10))
            assertEquals(segundos, g.duracionS)
            assertEquals(segundos * 10 + 1, g.fotogramas.size)
            assertEquals(0.0, g.fotogramas.first().tiempoS, 0.0)
            assertEquals(segundos.toDouble(), g.fotogramas.last().tiempoS, 1e-9)
        }
    }

    @Test
    fun `el coche avanza siempre y recorre toda la ruta`() {
        for (o in unaPorFormato) {
            val g = generar(o).single()
            val s = g.fotogramas.map { it.rotulos.distanciaM }
            assertTrue(s.zipWithNext().all { (a, b) -> b > a }, "s(tau) debe ser estrictamente creciente")
            assertEquals(0.0, g.fotogramas.first().progreso, 0.0)
            assertEquals(1.0, g.fotogramas.last().progreso, 1e-9)
            assertTrue(
                g.fotogramas
                    .map { it.progreso }
                    .zipWithNext()
                    .all { (a, b) -> b >= a },
            )
            assertEquals(s.last(), g.ruta.last().distanciaM, 1e-6)
        }
    }

    @Test
    fun `el reloj del viaje cuenta desde el punto de corte`() {
        val g = unico()
        val reloj = g.fotogramas.map { it.rotulos.relojMs }
        assertEquals(0L, reloj.first())
        assertTrue(reloj.zipWithNext().all { (a, b) -> b >= a })
        val total =
            viaje.datos.puntos
                .last()
                .tiempoMs -
                viaje.datos.puntos
                    .first()
                    .tiempoMs
        assertEquals(total.toDouble(), reloj.last().toDouble(), 1_000.0)
        val recortado = unico(OpcionesRepeticion(recorteInicioM = 1_000.0))
        assertEquals(
            0L,
            recortado.fotogramas
                .first()
                .rotulos.relojMs,
        )
        assertTrue(
            recortado.fotogramas
                .last()
                .rotulos.relojMs < total - 40_000L,
        )
    }

    // ---- cámara y relieve

    @Test
    fun `la camara nunca queda bajo el terreno`() {
        for (o in unaPorFormato) {
            val g = generar(o).single()
            for (f in g.fotogramas) {
                val c = f.camara.posicion
                val suelo = terrenoEn(g, o.exageracionVertical, c.x, c.y)
                assertTrue(c.z >= suelo + 20.0, "fotograma ${f.indice}: camara a ${c.z}, terreno a $suelo")
            }
        }
    }

    @Test
    fun `la camara respeta el suelo libre con la exageracion maxima`() {
        val o = OpcionesRepeticion(exageracionVertical = 1.5, duracion = DuracionVideo.CORTA_30)
        val g = unico(o)
        for (f in g.fotogramas) {
            val c = f.camara.posicion
            assertTrue(c.z >= terrenoEn(g, 1.5, c.x, c.y) + 20.0, "fotograma ${f.indice}")
        }
        val inicio = g.ruta.first()
        assertEquals(terrenoEn(g, 1.5, inicio.x, inicio.y) + 1.5, inicio.z, 1.0)
    }

    @Test
    fun `el coche no queda tapado mas de medio segundo seguido`() {
        for (o in unaPorFormato) {
            val g = generar(o).single()
            var racha = 0
            var peor = 0
            for (f in g.fotogramas) {
                racha = if (tapado(g, o.exageracionVertical, f)) racha + 1 else 0
                peor = maxOf(peor, racha)
            }
            assertTrue(peor <= o.fps / 2, "el coche queda tapado $peor fotogramas seguidos")
        }
    }

    private fun tapado(
        g: GuionRepeticion,
        exageracion: Double,
        f: Fotograma,
        relieve: FuenteAltura = viaje.relieve,
    ): Boolean {
        val a = f.camara.posicion
        val b = f.coche
        return (1..MUESTRAS_TAPADO).any { k ->
            val t = 0.9 * k / MUESTRAS_TAPADO
            val x = a.x + (b.x - a.x) * t
            val y = a.y + (b.y - a.y) * t
            val z = a.z + (b.z - a.z) * t
            val p = g.proyeccion.aPunto(x, y)
            exageracion * (relieve.altura(p.lat, p.lon) ?: 0.0) > z
        }
    }

    @Test
    fun `se respetan los limites angulares y de alabeo`() {
        for (o in unaPorFormato) {
            val g = generar(o).single()
            val fps = o.fps.toDouble()
            for ((a, b) in g.fotogramas.zipWithNext()) {
                val giro = diferenciaAngular(b.camara.acimutGrados, a.camara.acimutGrados) * fps
                val inclinacion = abs(b.camara.elevacionGrados - a.camara.elevacionGrados) * fps
                assertTrue(giro <= GIRO_MAX_GRADOS_S + 0.5, "giro de $giro grados/s en el fotograma ${b.indice}")
                assertTrue(inclinacion <= INCLINACION_MAX_GRADOS_S + 0.5, "inclinacion de $inclinacion grados/s")
            }
            val alabeoMax = ALABEO_MAX_GRADOS + BALANCEO_GRADOS + 1e-9
            assertTrue(g.fotogramas.all { abs(it.camara.alabeoGrados) <= alabeoMax })
            assertTrue(g.fotogramas.all { it.camara.campoVisionGrados in 20.0..80.0 })
            assertTrue(g.fotogramas.all { it.camara.distanciaM >= 100.0 })
        }
    }

    private fun diferenciaAngular(
        a: Double,
        b: Double,
    ): Double {
        val d = abs(a - b) % 360.0
        return if (d > 180.0) 360.0 - d else d
    }

    @Test
    fun `la cobertura de planos es completa y empieza en despegue y acaba en llegada`() {
        val g = unico()
        assertEquals(TipoPlano.DESPEGUE, g.fotogramas.first().plano)
        assertEquals(TipoPlano.LLEGADA, g.fotogramas.last().plano)
        val planos = g.fotogramas.map { it.plano }.toSet()
        assertTrue(TipoPlano.PERSECUCION in planos)
        assertTrue(TipoPlano.ORBITA in planos || TipoPlano.LATERAL in planos || TipoPlano.CENITAL in planos)
    }

    @Test
    fun `nunca hay dos orbitas seguidas`() {
        val o = OpcionesRepeticion(duracion = DuracionVideo.LARGA_120, fps = 10, intensidadDestacados = 2.0)
        val g = unico(o)
        val secuencia = g.fotogramas.map { it.plano }.filter { it != TipoPlano.PERSECUCION }
        val compacta = secuencia.filterIndexed { i, p -> i == 0 || p != secuencia[i - 1] }
        assertTrue(compacta.zipWithNext().none { (a, b) -> a == TipoPlano.ORBITA && b == TipoPlano.ORBITA })
    }

    @Test
    fun `sin intensidad de orbitas no hay orbitas y sin destacados no hay momentos`() {
        val sinOrbitas = unico(OpcionesRepeticion(intensidadOrbitas = 0.0))
        assertTrue(sinOrbitas.fotogramas.none { it.plano == TipoPlano.ORBITA })
        val sinDestacados = unico(OpcionesRepeticion(intensidadDestacados = 0.0))
        assertTrue(sinDestacados.fotogramas.all { it.rotulos.destacado == null })
        val conVentana = setOf(TipoPlano.ORBITA, TipoPlano.LATERAL, TipoPlano.CENITAL)
        assertTrue(sinDestacados.fotogramas.none { it.plano in conVentana })
    }

    @Test
    fun `una sierra sobre la propia ruta no se atraviesa ni tapa al coche`() {
        val proyeccion = ProyeccionPlana(ORIGEN_PRUEBA)
        val medio = viaje.datos.puntos[viaje.datos.puntos.size / 2]
        val sierra = SierraGaussiana(proyeccion.xDeLon(medio.lon), proyeccion.yDeLat(medio.lat), 900.0, 500.0, 0.0)
        val o = OpcionesRepeticion(exageracionVertical = 1.5, duracion = DuracionVideo.LARGA_120, fps = 10)
        val g = generar(o, relieve = sierra).single()
        var racha = 0
        var peor = 0
        for (f in g.fotogramas) {
            val c = f.camara.posicion
            val p = g.proyeccion.aPunto(c.x, c.y)
            assertTrue(c.z >= 1.5 * sierra.altura(p.lat, p.lon) + 20.0, "fotograma ${f.indice} bajo el terreno")
            racha = if (tapado(g, 1.5, f, sierra)) racha + 1 else 0
            peor = maxOf(peor, racha)
        }
        assertTrue(peor <= o.fps / 2, "el coche queda tapado $peor fotogramas seguidos")
    }

    @Test
    fun `el relieve levanta la camara respecto a una llanura`() {
        val o = OpcionesRepeticion(duracion = DuracionVideo.LARGA_120, fps = 10)
        val sierra = generar(o).single().fotogramas.map { it.camara.elevacionGrados }
        val llano = generar(o, relieve = LlanuraPlana(0.0)).single().fotogramas.map { it.camara.elevacionGrados }
        assertTrue(sierra.average() > llano.average() + 1.0, "${sierra.average()} frente a ${llano.average()}")
    }

    @Test
    fun `una llanura no necesita levantar la camara mas de lo cinematografico`() {
        val g = generar(relieve = LlanuraPlana(0.0)).single()
        assertTrue(g.fotogramas.all { it.camara.elevacionGrados >= ELEVACION_MIN_GRADOS - 1e-6 })
    }

    // ---- determinismo y formatos

    @Test
    fun `mismo viaje y mismas opciones dan los mismos fotogramas`() {
        for (o in unaPorFormato + OpcionesRepeticion(formato = FormatoVideo.LOS_DOS)) {
            assertEquals(generar(o), generar(o))
        }
        assertEquals(generar().single().fotogramas, generar().single().fotogramas)
    }

    @Test
    fun `otro viaje con otro id cambia la vida de la camara pero no el recorrido`() {
        val otro = generar(datos = viaje.datos.copy(id = 99L)).single()
        val base = generar().single()
        val alabeoBase = base.fotogramas.map { it.camara.alabeoGrados }
        assertNotEquals(alabeoBase, otro.fotogramas.map { it.camara.alabeoGrados })
        assertEquals(base.fotogramas.map { it.rotulos.distanciaM }, otro.fotogramas.map { it.rotulos.distanciaM })
    }

    @Test
    fun `los dos formatos dan un guion cada uno y el vertical es el mismo de siempre`() {
        val dos = generar(OpcionesRepeticion(formato = FormatoVideo.LOS_DOS))
        assertEquals(listOf(FormatoRender.VERTICAL_9_16, FormatoRender.HORIZONTAL_16_9), dos.map { it.formato })
        val vertical = generar(OpcionesRepeticion(formato = FormatoVideo.VERTICAL_9_16)).single()
        val horizontal = generar(OpcionesRepeticion(formato = FormatoVideo.HORIZONTAL_16_9)).single()
        assertEquals(vertical, dos[0])
        assertEquals(horizontal, dos[1])
        assertEquals(vertical.fotogramas.size, horizontal.fotogramas.size)
        val fovVertical =
            vertical.fotogramas
                .first()
                .camara.campoVisionGrados
        assertTrue(
            fovVertical >
                horizontal.fotogramas
                    .first()
                    .camara.campoVisionGrados,
        )
        assertEquals(vertical.fotogramas.map { it.plano }, horizontal.fotogramas.map { it.plano })
    }

    @Test
    fun `cada formato tiene su resolucion de referencia`() {
        assertEquals(1080 to 1920, FormatoRender.VERTICAL_9_16.ancho to FormatoRender.VERTICAL_9_16.alto)
        assertEquals(1920 to 1080, FormatoRender.HORIZONTAL_16_9.ancho to FormatoRender.HORIZONTAL_16_9.alto)
        assertEquals(1, FormatoVideo.VERTICAL_9_16.formatos().size)
        assertEquals(1, FormatoVideo.HORIZONTAL_16_9.formatos().size)
        assertEquals(2, FormatoVideo.LOS_DOS.formatos().size)
    }

    // ---- recorte, privacidad y opciones

    @Test
    fun `el recorte de inicio y de fin se cumple en el guion`() {
        val total = largoOriginalM(viaje.datos.puntos)
        val g = unico(OpcionesRepeticion(recorteInicioM = 600.0, recorteFinM = 900.0))
        val esperado = total - 1_500.0
        val largo = g.ruta.last().distanciaM
        assertTrue(largo in esperado * 0.9..esperado * 1.01, "largo $largo, esperado ~$esperado")
        val primero = g.ruta.first()
        val origen = viaje.datos.puntos.first()
        val dx = primero.x - g.proyeccion.xDeLon(origen.lon)
        val dy = primero.y - g.proyeccion.yDeLat(origen.lat)
        assertTrue(hypot(dx, dy) > 300.0, "el vuelo empieza a ${hypot(dx, dy)} m de la salida")
        assertTrue(
            g.fotogramas
                .first()
                .rotulos.relojMs == 0L,
        )
    }

    @Test
    fun `por defecto no se recorta nada`() {
        val g = unico()
        val origen = viaje.datos.puntos.first()
        val dx = g.ruta.first().x - g.proyeccion.xDeLon(origen.lon)
        val dy = g.ruta.first().y - g.proyeccion.yDeLat(origen.lat)
        assertTrue(hypot(dx, dy) < 20.0)
    }

    @Test
    fun `una zona privada deja el coche fuera de su circulo`() {
        val c = viaje.datos.puntos[viaje.datos.puntos.size / 5]
        val g = unico(OpcionesRepeticion(zonasPrivadas = listOf(ZonaPrivada(c.lat, c.lon, 400.0))))
        val cx = g.proyeccion.xDeLon(c.lon)
        val cy = g.proyeccion.yDeLat(c.lat)
        assertTrue(g.fotogramas.all { hypot(it.coche.x - cx, it.coche.y - cy) > 400.0 })
        assertTrue(g.ruta.all { hypot(it.x - cx, it.y - cy) > 400.0 })
    }

    @Test
    fun `sin ruta utilizable no hay guiones`() {
        assertTrue(generar(OpcionesRepeticion(recorteInicioM = 1e9)).isEmpty())
        assertTrue(GeneradorGuion.generar(DatosViaje(1L, emptyList()), OpcionesRepeticion(), LlanuraPlana()).isEmpty())
    }

    @Test
    fun `las opciones de rotulos llegan a los fotogramas`() {
        val g = unico(OpcionesRepeticion(mostrarVelocidad = false, logo = false, musicaId = "pista-1"))
        assertTrue(g.fotogramas.all { it.rotulos.velocidadMs == null && !it.rotulos.mostrarLogo })
        assertEquals("pista-1", g.musicaId)
        val normal = unico()
        assertTrue(normal.fotogramas.all { it.rotulos.velocidadMs != null && it.rotulos.mostrarLogo })
        assertEquals(null, normal.musicaId)
        assertTrue(g.fotogramas.none { it.rotulos.destacado?.tipo == TipoDestacado.VELOCIDAD_MAXIMA })
    }

    @Test
    fun `las opciones invalidas se rechazan`() {
        val invalidas =
            listOf<() -> Any>(
                { OpcionesRepeticion(fps = 0) },
                { OpcionesRepeticion(recorteInicioM = -1.0) },
                { OpcionesRepeticion(exageracionVertical = 2.0) },
                { OpcionesRepeticion(intensidadOrbitas = 3.0) },
                { OpcionesRepeticion(intensidadDestacados = -1.0) },
                { ZonaPrivada(0.0, 0.0, 0.0) },
                { ZonaPrivada(95.0, 0.0, 10.0) },
            )
        for (crear in invalidas) {
            val fallo = runCatching { crear() }.exceptionOrNull()
            assertTrue(fallo is IllegalArgumentException, "debia rechazarse: $fallo")
        }
    }

    // ---- rótulos

    @Test
    fun `el tramo enseña crono delta record y se mantiene al cruzar la meta`() {
        val g = unico(OpcionesRepeticion(duracion = DuracionVideo.NORMAL_60))
        val activos = g.fotogramas.mapNotNull { it.rotulos.tramo }.filter { !it.terminado }
        assertTrue(activos.isNotEmpty())
        assertTrue(activos.all { it.nombre == "Tramo 1" && it.esRecord && it.deltaMs != null })
        assertTrue(activos.map { it.cronoMs }.zipWithNext().all { (a, b) -> b >= a })
        val terminados = g.fotogramas.mapNotNull { it.rotulos.tramo }.filter { it.terminado }
        assertTrue(terminados.isNotEmpty())
        assertEquals(-3_100L, terminados.first().deltaMs)
        assertTrue(activos.minOf { it.deltaMs!! } <= 0L)
    }

    @Test
    fun `los destacados y las notas de curva salen en los rotulos`() {
        val g = unico(OpcionesRepeticion(duracion = DuracionVideo.LARGA_120, fps = 10))
        val destacados = g.fotogramas.mapNotNull { it.rotulos.destacado }
        assertTrue(destacados.any { it.tipo == TipoDestacado.PICO_G && it.valor == 0.62 })
        val notas =
            g.fotogramas
                .mapNotNull { it.rotulos.nota }
                .map { it.texto }
                .toSet()
        assertTrue(notas.all { it != "I5" }, "una nota de grado 5 no sale: $notas")
        assertTrue(notas.isNotEmpty() && notas.all { it == "I3 cierra" || it == "D2" })
    }

    @Test
    fun `la altura del rotulo es la real sin exagerar`() {
        val g = unico(OpcionesRepeticion(exageracionVertical = 1.5))
        val f = g.fotogramas[g.fotogramas.size / 2]
        val p = g.proyeccion.aPunto(f.coche.x, f.coche.y)
        assertEquals(viaje.relieve.altura(p.lat, p.lon)!!, f.rotulos.alturaM, 1.0)
    }

    // ---- traza real

    @Test
    fun `una traza real de docs rutas da un guion correcto en los dos formatos`() {
        val puntos = trazaGpx("ma-2141-sa-calobra.gpx")
        val centro = puntos[puntos.size / 2]
        val proyeccion = ProyeccionPlana(ORIGEN_PRUEBA)
        val este = proyeccion.xDeLon(centro.lon) + 200.0
        val relieve = SierraGaussiana(este, proyeccion.yDeLat(centro.lat), 500.0, 800.0)
        val datos = DatosViaje(3L, puntos)
        val corta = OpcionesRepeticion(formato = FormatoVideo.LOS_DOS, duracion = DuracionVideo.CORTA_30)
        val guiones = GeneradorGuion.generar(datos, corta, relieve)
        assertEquals(2, guiones.size)
        for (g in guiones) {
            assertEquals(30 * 30 + 1, g.fotogramas.size)
            assertTrue(
                g.fotogramas.all {
                    it.camara.posicion.z
                        .isFinite() && it.camara.campoVisionGrados.isFinite()
                },
            )
            assertTrue(g.ruta.size > 100)
            val s = g.fotogramas.map { it.rotulos.distanciaM }
            assertTrue(s.zipWithNext().all { (a, b) -> b > a })
        }
        val vertical = corta.copy(formato = FormatoVideo.VERTICAL_9_16)
        val solo = GeneradorGuion.generar(datos, vertical, relieve).single()
        assertContentEquals(guiones[0].fotogramas, solo.fotogramas)
    }

    private companion object {
        const val MUESTRAS_TAPADO = 40
    }

    @Test
    fun `el fantasma del record solo sale dentro del tramo, por detras de la pasada si fue record`() {
        val g = generar(OpcionesRepeticion()).single()
        val dentro = g.fotogramas.filter { it.rotulos.tramo?.terminado == false }
        assertTrue(dentro.isNotEmpty())
        assertTrue(dentro.all { it.fantasma != null }, "dentro del tramo siempre hay fantasma")
        assertTrue(
            g.fotogramas.filter { it.rotulos.tramo == null }.all { it.fantasma == null },
            "fuera no hay fantasma",
        )
        // Esta pasada fue record (3,1 s mas rapida): el coche va por delante del fantasma, en el recorrido.
        val tarde = dentro.last { it.rotulos.tramo!!.cronoMs > 10_000L }
        val fantasma = tarde.fantasma!!
        val coche = tarde.coche
        val tramoRuta = g.ruta
        val iCoche = tramoRuta.indices.minByOrNull { hypot(tramoRuta[it].x - coche.x, tramoRuta[it].y - coche.y) }!!
        val iFantasma =
            tramoRuta.indices.minByOrNull { hypot(tramoRuta[it].x - fantasma.x, tramoRuta[it].y - fantasma.y) }!!
        assertTrue(iFantasma < iCoche, "el fantasma ($iFantasma) va por detras del coche ($iCoche)")
    }

    @Test
    fun `los puntos destacados son posiciones del coche en la ruta, una por destacado con plano`() {
        val g = unico()
        val puntos = g.puntosDestacados()
        assertTrue(puntos.isNotEmpty())
        for (p in puntos) {
            assertTrue(g.ruta.any { hypot(it.x - p.x, it.y - p.y) < 30.0 }, "el punto $p no esta en la ruta")
        }
    }
}
