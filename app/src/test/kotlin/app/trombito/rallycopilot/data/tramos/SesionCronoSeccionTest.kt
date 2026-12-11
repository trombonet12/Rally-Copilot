package app.trombito.rallycopilot.data.tramos

import app.trombito.rallycopilot.data.recorridos.PuntoRecorrido
import app.trombito.rallycopilot.data.recorridos.Recorrido
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.tramos.OrigenPasada
import app.trombito.rallycopilot.domain.tramos.PasadaDeSeccion
import app.trombito.rallycopilot.domain.tramos.PasadaDeSector
import app.trombito.rallycopilot.domain.tramos.RepositorioTramos
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.domain.tramos.TipoTramo
import app.trombito.rallycopilot.domain.tramos.TramoCronometrable
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.MarcaTiempo
import app.trombito.rallycopilot.motor.tramos.Pasada
import app.trombito.rallycopilot.motor.tramos.Tramo
import app.trombito.rallycopilot.motor.velocidad.Fijacion
import app.trombito.rallycopilot.motor.voz.Frase
import app.trombito.rallycopilot.ui.comun.FalsoRepositorioTramos
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

private val ORIGEN = PuntoGeo(39.70, 2.70)

private fun alEste(metros: Double): PuntoGeo {
    val grados = Math.toDegrees(metros / (PuntoGeo.RADIO_TIERRA_M * Math.cos(Math.toRadians(ORIGEN.lat))))
    return PuntoGeo(ORIGEN.lat, ORIGEN.lon + grados)
}

/** Tramo recto hacia el este: empieza a [desdeM] metros del origen y mide [largoM]. */
private fun recto(
    id: String,
    desdeM: Double,
    largoM: Double,
) = Tramo(id, listOf(alEste(desdeM), alEste(desdeM + largoM)), largoM)

/** Pasada de [totalMs] por un tramo de [largoM] (acaba en su meta, 10 m antes del final de la traza). */
private fun pasada(
    id: String,
    largoM: Double,
    totalMs: Long,
) = Pasada(id, listOf(MarcaTiempo(0.0, 0L), MarcaTiempo(largoM - 10.0, totalMs)), totalMs)

/** La ruta guiada: una recta hacia el este de [largoM] que empieza 100 m antes del origen. */
private fun ruta(largoM: Double) = listOf(alEste(-100.0), alEste(largoM))

/**
 * Coche hacia el este a 20 m/s con una fijación por segundo, de unos 100 m antes del origen a [hastaM]. Ninguna
 * fijación cae justo en el origen: allí el tramo de vía y la sección empiezan en el mismo punto y, con el coche
 * clavado encima, uno entra una fijación antes que el otro (un empate de la geometría que no pasa conduciendo).
 */
private fun conduccion(hastaM: Double): List<Fijacion> =
    (0..((hastaM + 100.0) / 20.0).toInt()).map {
        Fijacion(alEste(-97.0 + it * 20.0), 5_000_000L + it * 1_000L, 20.0, null, 5.0)
    }

/** Repositorio que anota lo guardado y da las pasadas de sector, los viajes y sus pasadas indicados. */
private class RepoDeSecciones(
    private val base: FalsoRepositorioTramos,
    private val sectores: Map<String, List<PasadaDeSector>> = emptyMap(),
    private val viajes: List<Tramo> = emptyList(),
    private val pasadasPorTramo: Map<String, List<Pasada>> = emptyMap(),
    private val reales: Map<String, List<PasadaDeSeccion>> = emptyMap(),
) : RepositorioTramos by base {
    val guardadas = mutableListOf<Pasada>()
    val creados = mutableListOf<Tramo>()

    /** Lo que tarda en guardarse una pasada de sección (tiempo virtual). */
    var retrasoGuardadoMs = 0L

    /** La lectura de las pasadas de sección falla. */
    var falla = false

    /** Las pasadas reales de sección que se han guardado, con su salida epoch. */
    val seccionesGuardadas = mutableListOf<Pair<PasadaDeSeccion, Long>>()

    override suspend fun pasadasDeSeccion(): Map<String, List<PasadaDeSeccion>> {
        require(!falla) { "lectura de pasadas de sección fallida" }
        return reales
    }

    override suspend fun guardarPasadaDeSeccion(
        seccion: PasadaDeSeccion,
        inicioMs: Long,
    ) {
        delay(retrasoGuardadoMs)
        seccionesGuardadas += seccion to inicioMs
    }

    override suspend fun viajes(): List<Tramo> = viajes

    override suspend fun pasadasParaSubtramos(): Map<String, List<Pasada>> = pasadasPorTramo

    override suspend fun crear(
        tramo: Tramo,
        nombre: String?,
        nombreAutomatico: String?,
        creadoEnMs: Long,
        primera: Pasada,
        origen: OrigenPasada,
    ) {
        creados += tramo
    }

    override suspend fun guardarPasada(
        pasada: Pasada,
        origen: OrigenPasada,
    ): Long {
        guardadas += pasada
        return guardadas.size.toLong()
    }

    override suspend fun pasadasDeSector(tramoId: String): List<PasadaDeSector> = sectores[tramoId].orEmpty()
}

private fun viaConPasada(
    id: String,
    desdeM: Double,
    largoM: Double,
    totalMs: Long?,
) = TramoCronometrable(recto(id, desdeM, largoM), totalMs?.let { pasada(id, largoM, it) }, TipoTramo.VIA)

/** Los puntos grabados de la conduccion: una fijacion por segundo, de 100 m antes del origen a [hastaM]. */
private fun grabados(hastaM: Double): List<PuntoRecorrido> =
    conduccion(hastaM).map { PuntoRecorrido(it.punto.lat, it.punto.lon, it.tiempoMs - 5_000_000L, 20.0) }

class SesionCronoSeccionTest {
    private val publicados = mutableListOf<CronoEnCurso?>()

    private val tresTramos =
        listOf(
            viaConPasada("A", 0.0, 1_000.0, 45_000L),
            viaConPasada("B", 1_000.0, 1_000.0, 45_000L),
            viaConPasada("C", 2_000.0, 1_000.0, 45_000L),
        )

    private fun TestScope.sesion(repo: RepositorioTramos) =
        SesionCrono(repo, { publicados += it }, { testScheduler.currentTime })

    /** Conduce [hastaM] metros desde 100 m antes del origen y devuelve las frases dichas. */
    private fun conducir(
        crono: SesionCrono,
        hastaM: Double,
    ): List<Frase> {
        crono.darSalida()
        return conduccion(hastaM).flatMap { crono.alFijar(it) }
    }

    private val estados: List<CronoEnCurso> get() = publicados.filterNotNull()

    @Test
    fun `una seccion de tres tramos es un solo crono y guarda la pasada de cada tramo`() =
        runTest {
            val repo = RepoDeSecciones(FalsoRepositorioTramos(cronometrablesIniciales = tresTramos))
            val crono = sesion(repo)
            crono.arrancar(this)
            runCurrent()
            crono.fijarRuta(ruta(3_100.0))

            val frases = conducir(crono, 3_050.0)
            runCurrent()

            // Un solo crono: el panel nunca enseña un tramo suelto, solo la sección A+B+C.
            assertEquals(setOf("A+B+C"), estados.mapNotNull { it.tramo?.id }.toSet())
            // Un solo «Fin de tramo»: una sola tarjeta de meta, la de la sección, sin pasada guardada que abrir.
            val metas = estados.filter { it.resultado != null }
            assertTrue(metas.isNotEmpty())
            assertTrue(metas.all { it.tramo?.id == "A+B+C" && it.resultado?.tramoId == null })
            // Por debajo se guardan las pasadas de los tres tramos de vía (récords sueltos).
            assertEquals(listOf("A", "B", "C"), repo.guardadas.map { it.tramoId })
            // Delta contra el fantasma ideal y coche fantasma durante la sección.
            val enMarcha = estados.filter { it.tramo != null && it.resultado == null && it.progresoM > 100.0 }
            assertTrue(enMarcha.all { it.hayMejorPasada && it.deltaMs != null })
            assertTrue(enMarcha.any { it.fantasmas.isNotEmpty() })
            // El progreso es el de la sección entera (no se reinicia al pasar de un tramo a otro).
            val progresos = enMarcha.map { it.progresoM }
            assertTrue(progresos.zipWithNext().all { (a, b) -> b >= a - 1.0 })
            assertTrue(progresos.last() > 2_000.0)
            // Los avisos son de la sección: dos parciales y la meta, ninguno de un tramo suelto.
            val deSeccion = frases.filter { it.id.startsWith("crono:A+B+C:") }
            assertEquals(3, deSeccion.size)
            assertTrue(deSeccion.last().id.endsWith(":meta"))
            assertTrue(frases.none { it.id.startsWith("crono:A:") || it.id.startsWith("crono:B:") })
        }

    /** Conduce la ruta de los tres tramos entera con las pasadas reales de sección [reales] ya guardadas. */
    private fun TestScope.correrSeccion(reales: Map<String, List<PasadaDeSeccion>> = emptyMap()): RepoDeSecciones {
        val repo = RepoDeSecciones(FalsoRepositorioTramos(cronometrablesIniciales = tresTramos), reales = reales)
        val crono = sesion(repo)
        crono.arrancar(this)
        runCurrent()
        crono.fijarRuta(ruta(3_100.0))
        conducir(crono, 3_050.0)
        runCurrent()
        return repo
    }

    /** La tarjeta de meta de la sección de la última conducción y su referencia (ms). */
    private fun metaSeccion() = checkNotNull(estados.last { it.resultado != null }.resultado)

    private fun referenciaMs() = checkNotNull(metaSeccion().mejorAnteriorMs)

    /** La misma pasada de sección, [factor] veces más rápida (o lenta) en todas sus marcas. */
    private fun escalada(
        base: PasadaDeSeccion,
        factor: Double,
    ): PasadaDeSeccion {
        val marcas = base.pasada.tiempos.map { MarcaTiempo(it.distanciaM, Math.round(it.tMs * factor)) }
        return base.copy(pasada = Pasada(base.clave, marcas, Math.round(base.pasada.totalMs * factor)))
    }

    @Test
    fun `una seccion cerrada guarda su pasada real aparte de las de sus tramos`() =
        runTest {
            val repo = correrSeccion()

            val (seccion, _) = repo.seccionesGuardadas.single()
            assertEquals("A+B+C", seccion.clave)
            assertEquals("A+B+C", seccion.pasada.tramoId)
            assertEquals(3_000.0, seccion.longitudM, 60.0)
            // A 20 m/s los ~3 km de la sección son unos 150 s.
            assertEquals(149_500.0, seccion.pasada.totalMs.toDouble(), 2_500.0)
            // La pasada de la sección no sustituye a las de los tramos de vía: siguen guardándose una a una.
            assertEquals(listOf("A", "B", "C"), repo.guardadas.map { it.tramoId })
        }

    @Test
    fun `sin pasada real de la seccion el fantasma es el ideal de sus tramos`() =
        runTest {
            correrSeccion()

            // Ideal: 3 x 45 s más dos huecos de 10 m; la conducción de prueba, más lenta, va 13 s por detrás.
            assertEquals(136_000.0, referenciaMs().toDouble(), 6_000.0)
            val meta = metaSeccion()
            assertTrue(checkNotNull(meta.deltaMs) > 5_000L)
            assertFalse(meta.nuevoMejor)
        }

    @Test
    fun `la siguiente vez el fantasma de la seccion es su pasada real`() =
        runTest {
            val primera = correrSeccion().seccionesGuardadas.single().first
            val idealMs = referenciaMs()
            publicados.clear()

            correrSeccion(mapOf(primera.clave to listOf(primera)))

            val meta = metaSeccion()
            assertEquals(primera.pasada.totalMs.toDouble(), referenciaMs().toDouble(), 1_000.0)
            assertTrue(abs(referenciaMs() - idealMs) > 5_000L)
            // Misma conducción contra su propia pasada: delta casi cero en la meta.
            assertEquals(0.0, checkNotNull(meta.deltaMs).toDouble(), 1_500.0)
        }

    @Test
    fun `de varias pasadas reales de la seccion manda la mas rapida y el delta es contra ella`() =
        runTest {
            val lenta = correrSeccion().seccionesGuardadas.single().first
            val rapida = escalada(lenta, 0.9)
            publicados.clear()

            correrSeccion(mapOf(lenta.clave to listOf(lenta, rapida)))

            val meta = metaSeccion()
            assertEquals(rapida.pasada.totalMs.toDouble(), referenciaMs().toDouble(), 1_000.0)
            assertTrue(checkNotNull(meta.deltaMs) > 10_000L)
            assertFalse(meta.nuevoMejor)
        }

    @Test
    fun `una pasada real de otra longitud con la misma clave no es la de esta seccion y se usa el ideal`() =
        runTest {
            val real = correrSeccion().seccionesGuardadas.single().first
            val idealMs = referenciaMs()
            publicados.clear()

            correrSeccion(mapOf(real.clave to listOf(real.copy(longitudM = real.longitudM + 500.0))))

            assertEquals(idealMs.toDouble(), referenciaMs().toDouble(), 1.0)
        }

    /** Conduce la ruta con el viaje [viajeId] (de 0 a 1.000 m, en [viajeMs] ms) y la vía C (de 2.500 a 3.500 m). */
    private fun TestScope.correrSeccionConViaje(
        viajeId: String,
        viajeMs: Long,
        reales: Map<String, List<PasadaDeSeccion>> = emptyMap(),
    ): RepoDeSecciones {
        val via = viaConPasada("C", 2_500.0, 1_000.0, 45_000L)
        val repo =
            RepoDeSecciones(
                FalsoRepositorioTramos(cronometrablesIniciales = listOf(via)),
                viajes = listOf(recto(viajeId, 0.0, 1_000.0)),
                pasadasPorTramo = mapOf(viajeId to listOf(pasada(viajeId, 1_000.0, viajeMs))),
                reales = reales,
            )
        val crono = sesion(repo)
        crono.arrancar(this)
        runCurrent()
        crono.fijarRuta(ruta(3_600.0))
        conducir(crono, 3_550.0)
        runCurrent()
        return repo
    }

    @Test
    fun `la clave de la seccion no cambia cuando otro viaje pasa a ser la fuente del fantasma`() =
        runTest {
            val primera = correrSeccionConViaje("V1", 50_000L).seccionesGuardadas.single().first
            // Sin viajes en la clave: solo cuenta la vía C, no el viaje que da el trozo (el id de la sección es V1+C).
            assertEquals("C", primera.clave)
            assertEquals("C", primera.pasada.tramoId)
            val idealMs = referenciaMs()
            publicados.clear()

            // Un viaje nuevo más rápido pasa a ser la fuente: la sección se llama W+C pero la clave sigue siendo C.
            correrSeccionConViaje("W", 40_000L, mapOf(primera.clave to listOf(primera)))

            assertTrue(estados.any { it.tramo?.id == "W+C" })
            assertEquals(primera.pasada.totalMs.toDouble(), referenciaMs().toDouble(), 1_000.0)
            assertTrue(abs(referenciaMs() - idealMs) > 3_000L)
        }

    @Test
    fun `sin tramos de via la clave es la geometria de la seccion y no depende del viaje`() =
        runTest {
            val clave = { id: String ->
                val repo =
                    RepoDeSecciones(
                        FalsoRepositorioTramos(),
                        viajes = listOf(recto(id, 1_000.0, 2_000.0)),
                        pasadasPorTramo = mapOf(id to listOf(pasada(id, 2_000.0, 99_500L))),
                    )
                val crono = sesion(repo)
                crono.arrancar(this)
                runCurrent()
                crono.fijarRuta(ruta(3_100.0))
                conducir(crono, 3_050.0)
                runCurrent()
                repo.seccionesGuardadas
                    .single()
                    .first.clave
            }

            val deV = clave("V")
            publicados.clear()
            val deW = clave("W")

            assertTrue(deV.startsWith("g:"))
            assertEquals(deV, deW)
        }

    @Test
    fun `cerrar espera a que se guarde la pasada de la seccion`() =
        runTest {
            val repo =
                RepoDeSecciones(FalsoRepositorioTramos(cronometrablesIniciales = tresTramos)).apply {
                    retrasoGuardadoMs = 5_000L
                }
            val crono = sesion(repo)
            crono.arrancar(this)
            runCurrent()
            crono.fijarRuta(ruta(3_100.0))
            conducir(crono, 3_050.0)
            runCurrent()
            // El guardado sigue en marcha (tarda 5 s de tiempo virtual) cuando acaba la conducción.
            assertTrue(repo.seccionesGuardadas.isEmpty())

            crono.cerrar(null) { emptyList() }

            assertEquals(1, repo.seccionesGuardadas.size)
        }

    @Test
    fun `una lectura fallida de las pasadas de seccion no impide formar la seccion`() =
        runTest {
            val repo =
                RepoDeSecciones(FalsoRepositorioTramos(cronometrablesIniciales = tresTramos)).apply { falla = true }
            val fallos = mutableListOf<Throwable>()
            val crono =
                SesionCrono(repo, { publicados += it }, { testScheduler.currentTime }, alFallar = { fallos += it })
            crono.arrancar(this)
            runCurrent()
            crono.fijarRuta(ruta(3_100.0))

            conducir(crono, 3_050.0)
            runCurrent()

            assertEquals(1, fallos.size)
            assertEquals(setOf("A+B+C"), estados.mapNotNull { it.tramo?.id }.toSet())
            // Sin reales usa el ideal y la pasada de esta conducción se guarda igual.
            assertEquals(1, repo.seccionesGuardadas.size)
        }

    @Test
    fun `la ruta fijada antes de cargar los tramos tambien forma la seccion`() =
        runTest {
            val repo = RepoDeSecciones(FalsoRepositorioTramos(cronometrablesIniciales = tresTramos))
            val crono = sesion(repo)
            crono.arrancar(this)
            crono.fijarRuta(ruta(3_100.0)) // los tramos aún no se han cargado: las secciones salen al cargarlos
            runCurrent()

            conducir(crono, 3_050.0)
            runCurrent()

            assertEquals(setOf("A+B+C"), estados.mapNotNull { it.tramo?.id }.toSet())
            assertEquals(3, repo.guardadas.size)
        }

    @Test
    fun `en libre cada tramo es su propio crono como hasta ahora`() =
        runTest {
            val repo = RepoDeSecciones(FalsoRepositorioTramos(cronometrablesIniciales = tresTramos))
            val crono = sesion(repo)
            crono.arrancar(this)
            runCurrent()

            val frases = conducir(crono, 3_050.0)
            runCurrent()

            assertEquals(setOf("A", "B", "C"), estados.mapNotNull { it.tramo?.id }.toSet())
            assertEquals(listOf("A", "B", "C"), repo.guardadas.map { it.tramoId }.sorted())
            assertTrue(frases.none { it.id.startsWith("crono:A+B+C") })
            // Al cruzar la meta del último tramo la tarjeta de meta es la del tramo, con su pasada.
            assertEquals("C", estados.last { it.resultado != null }.tramo?.id)
        }

    @Test
    fun `un tramo crecido sin pasada completa usa el fantasma ideal de sus trozos`() =
        runTest {
            val sectores =
                mapOf(
                    "T" to
                        listOf(
                            PasadaDeSector(0.0, 1_000.0, pasada("T", 1_010.0, 60_000L)),
                            PasadaDeSector(0.0, 1_000.0, pasada("T", 1_010.0, 40_000L)),
                            PasadaDeSector(1_000.0, 2_000.0, pasada("T", 1_010.0, 50_000L)),
                        ),
                )
            val base = FalsoRepositorioTramos(cronometrablesIniciales = listOf(viaConPasada("T", 0.0, 2_000.0, null)))
            val crono = sesion(RepoDeSecciones(base, sectores))
            crono.arrancar(this)
            runCurrent()

            conducir(crono, 2_100.0)
            runCurrent()

            val enMarcha = estados.filter { it.tramo?.id == "T" && it.resultado == null && it.progresoM > 100.0 }
            assertTrue(enMarcha.isNotEmpty())
            assertTrue(enMarcha.all { it.hayMejorPasada && it.deltaMs != null })
            assertTrue(enMarcha.any { it.fantasmas.isNotEmpty() })
            // Al cruzar la meta se compara con el ideal: 40 s + 50 s.
            val meta = estados.last { it.resultado != null }.resultado
            assertNotNull(meta)
            assertEquals(90_000.0, (meta?.mejorAnteriorMs ?: 0L).toDouble(), 1.0)
        }

    @Test
    fun `sin pasadas de sector un tramo sin pasada completa no tiene referencia`() =
        runTest {
            val base = FalsoRepositorioTramos(cronometrablesIniciales = listOf(viaConPasada("T", 0.0, 2_000.0, null)))
            val crono = sesion(RepoDeSecciones(base))
            crono.arrancar(this)
            runCurrent()

            conducir(crono, 2_100.0)

            val enMarcha = estados.filter { it.tramo?.id == "T" && it.resultado == null }
            assertTrue(enMarcha.isNotEmpty())
            assertTrue(enMarcha.none { it.hayMejorPasada })
            assertNull(enMarcha.last().deltaMs)
        }

    /** Un viaje anterior que cubre de 1000 a 3000 m, con dos pasadas (la mejor a 20 m/s y otra mas lenta). */
    private val viajeAnterior = recto("V", 1_000.0, 2_000.0)
    private val pasadasDelViaje =
        mapOf("V" to listOf(pasada("V", 2_000.0, 99_500L), pasada("V", 2_000.0, 120_000L)))

    private fun repoConViajeAnterior() =
        RepoDeSecciones(FalsoRepositorioTramos(), viajes = listOf(viajeAnterior), pasadasPorTramo = pasadasDelViaje)

    @Test
    fun `en guiado un viaje anterior da fantasma desde donde empieza lo conocido y dos fantasmas`() =
        runTest {
            val repo = repoConViajeAnterior()
            val crono = sesion(repo)
            crono.arrancar(this)
            runCurrent()
            crono.fijarRuta(ruta(3_100.0))

            val frases = conducir(crono, 3_050.0)
            runCurrent()

            val enSeccion = estados.filter { it.tramo != null && it.resultado == null }
            assertTrue(enSeccion.isNotEmpty())
            // La seccion es la del viaje y empieza donde empieza lo conocido: ni un metro de ruta antes.
            assertEquals(setOf("V"), enSeccion.mapNotNull { it.tramo?.id }.toSet())
            assertTrue(enSeccion.first().transcurridoMs < 3_000L)
            assertTrue(enSeccion.first().progresoM < 100.0)
            // Desde el principio hay fantasma de record y de media, con delta contra los dos.
            val tipos =
                enSeccion
                    .first()
                    .fantasmas
                    .map { it.tipo }
                    .toSet()
            assertEquals(setOf(TipoFantasma.RECORD, TipoFantasma.MEDIA), tipos)
            val avanzados = enSeccion.filter { it.progresoM > 200.0 }
            assertTrue(avanzados.isNotEmpty())
            assertTrue(avanzados.all { it.hayMejorPasada && it.deltaMs != null && it.deltaMediaMs != null })
            // Una sola tarjeta de meta, la de la seccion; el tramo virtual no se guarda como pasada.
            val metas = estados.filter { it.resultado != null }
            assertTrue(metas.isNotEmpty())
            assertTrue(metas.all { it.tramo?.id == "V" && it.resultado?.tramoId == null })
            assertTrue(repo.guardadas.isEmpty())
            assertEquals(1, frases.count { it.id.startsWith("crono:V:") && it.id.endsWith(":meta") })
        }

    @Test
    fun `en guiado el viaje y los tramos de via se combinan y el hueco entre conocidos no rompe la seccion`() =
        runTest {
            val via = viaConPasada("C", 2_500.0, 1_000.0, 45_000L)
            val base = FalsoRepositorioTramos(cronometrablesIniciales = listOf(via))
            val repo =
                RepoDeSecciones(
                    base,
                    viajes = listOf(recto("V", 0.0, 1_000.0)),
                    pasadasPorTramo = mapOf("V" to listOf(pasada("V", 1_000.0, 50_000L))),
                )
            val crono = sesion(repo)
            crono.arrancar(this)
            runCurrent()
            crono.fijarRuta(ruta(3_600.0))

            val frases = conducir(crono, 3_550.0)
            runCurrent()

            // Un solo crono de 0 a 3500 m con 1500 m sin conocer en medio (mas que los 500 m de un hueco corriente).
            assertEquals(setOf("V+C"), estados.mapNotNull { it.tramo?.id }.toSet())
            val enMarcha = estados.filter { it.tramo != null && it.resultado == null && it.progresoM > 100.0 }
            assertTrue(enMarcha.all { it.hayMejorPasada && it.deltaMs != null })
            val enElHueco = enMarcha.filter { it.progresoM in 1_200.0..2_300.0 }
            assertTrue(enElHueco.isNotEmpty())
            assertTrue(enElHueco.all { it.fantasmas.isNotEmpty() })
            assertTrue(estados.any { it.resultado != null && it.tramo?.id == "V+C" })
            // El tramo de via sigue guardando su pasada; el viaje no se cronometra por su cuenta.
            assertEquals(listOf("C"), repo.guardadas.map { it.tramoId })
            assertEquals(1, frases.count { it.id.startsWith("crono:V+C:") && it.id.endsWith(":meta") })
        }

    @Test
    fun `en libre un viaje anterior no se cronometra`() =
        runTest {
            val repo = repoConViajeAnterior()
            val crono = sesion(repo)
            crono.arrancar(this)
            runCurrent()

            conducir(crono, 3_050.0)
            runCurrent()

            assertTrue(estados.none { it.tramo != null })
            assertTrue(repo.guardadas.isEmpty())
        }

    @Test
    fun `un viaje guiado que repite uno anterior suma su pasada a ese viaje y no crea otro`() =
        runTest {
            val repo =
                RepoDeSecciones(
                    FalsoRepositorioTramos(),
                    viajes = listOf(recto("V", 0.0, 3_000.0)),
                    pasadasPorTramo = mapOf("V" to listOf(pasada("V", 3_000.0, 149_500L))),
                )
            val crono = sesion(repo)
            crono.arrancar(this)
            runCurrent()
            crono.fijarRuta(ruta(3_100.0))
            conducir(crono, 3_050.0)
            runCurrent()

            crono.cerrar(Recorrido(1L, 0L, 160_000L, 3_150.0, null)) { grabados(3_050.0) }

            assertEquals(listOf("V"), repo.guardadas.map { it.tramoId })
            assertTrue(repo.creados.isEmpty())
        }

    @Test
    fun `un viaje guiado distinto de los anteriores crea su propio viaje`() =
        runTest {
            val otro = Tramo("W", listOf(PuntoGeo(40.50, 2.70), PuntoGeo(40.50, 2.75)), 4_000.0)
            val repo =
                RepoDeSecciones(
                    FalsoRepositorioTramos(),
                    viajes = listOf(otro),
                    pasadasPorTramo = mapOf("W" to listOf(pasada("W", 4_000.0, 200_000L))),
                )
            val crono = sesion(repo)
            crono.arrancar(this)
            runCurrent()
            crono.fijarRuta(ruta(3_100.0))
            conducir(crono, 3_050.0)
            runCurrent()

            crono.cerrar(Recorrido(1L, 0L, 160_000L, 3_150.0, null)) { grabados(3_050.0) }

            assertEquals(1, repo.creados.size)
            assertTrue(repo.guardadas.none { it.tramoId == "W" })
        }

    @Test
    fun `un viaje abortado de menos de 2 km sin llegar al destino no crea tramo viaje`() =
        runTest {
            val repo = RepoDeSecciones(FalsoRepositorioTramos())
            val crono = sesion(repo)
            crono.arrancar(this)
            runCurrent()
            crono.fijarRuta(ruta(3_100.0))
            conducir(crono, 1_500.0)
            runCurrent()

            crono.cerrar(Recorrido(1L, 0L, 160_000L, 1_600.0, null, llegado = false)) { grabados(1_500.0) }

            assertTrue(repo.creados.isEmpty())
        }

    @Test
    fun `un viaje corto que llega al destino si crea su tramo viaje`() =
        runTest {
            val repo = RepoDeSecciones(FalsoRepositorioTramos())
            val crono = sesion(repo)
            crono.arrancar(this)
            runCurrent()
            crono.fijarRuta(ruta(1_600.0))
            conducir(crono, 1_500.0)
            runCurrent()

            crono.cerrar(Recorrido(1L, 0L, 160_000L, 1_600.0, null, llegado = true)) { grabados(1_500.0) }

            assertEquals(1, repo.creados.size)
        }
}
