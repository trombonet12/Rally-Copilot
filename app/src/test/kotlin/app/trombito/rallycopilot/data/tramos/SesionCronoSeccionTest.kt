package app.trombito.rallycopilot.data.tramos

import app.trombito.rallycopilot.data.recorridos.PuntoRecorrido
import app.trombito.rallycopilot.data.recorridos.Recorrido
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.tramos.OrigenPasada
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
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
) : RepositorioTramos by base {
    val guardadas = mutableListOf<Pasada>()
    val creados = mutableListOf<Tramo>()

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
