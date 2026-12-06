package app.trombito.rallycopilot.data.tramos

import android.content.Context
import android.util.Log
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.data.db.PasadaEntity
import app.trombito.rallycopilot.data.db.RallyDatabase
import app.trombito.rallycopilot.data.db.RecorridoEntity
import app.trombito.rallycopilot.data.db.RecorridoPuntoEntity
import app.trombito.rallycopilot.data.db.SubtramoEntity
import app.trombito.rallycopilot.data.db.TIPO_VIA
import app.trombito.rallycopilot.data.db.TIPO_VIAJE
import app.trombito.rallycopilot.data.recorridos.PuntoRecorrido
import app.trombito.rallycopilot.domain.busqueda.Buscador
import app.trombito.rallycopilot.domain.busqueda.ResultadoBusqueda
import app.trombito.rallycopilot.domain.tramos.DatosVia
import app.trombito.rallycopilot.domain.tramos.OrigenPasada
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.longitudMetros
import app.trombito.rallycopilot.motor.tramos.MarcaTiempo
import app.trombito.rallycopilot.motor.tramos.Pasada
import app.trombito.rallycopilot.motor.tramos.Tramo
import app.trombito.rallycopilot.motor.vias.HitoKm
import app.trombito.rallycopilot.motor.vias.IndicePuntosKm
import app.trombito.rallycopilot.motor.vias.IndiceVias
import app.trombito.rallycopilot.motor.vias.SentidoUnico
import app.trombito.rallycopilot.motor.vias.SentidoVia
import app.trombito.rallycopilot.motor.vias.Via
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLog

/** Mundo de prueba: carreteras rectas hacia el este desde [BASE]; el viaje las recorre de 0 a 10 km. */
private val BASE = PuntoGeo(39.70, 2.70)

private fun alEste(metros: Double): PuntoGeo {
    val grados = Math.toDegrees(metros / (PuntoGeo.RADIO_TIERRA_M * Math.cos(Math.toRadians(BASE.lat))))
    return PuntoGeo(BASE.lat, BASE.lon + grados)
}

private fun via(
    id: Long,
    ref: String,
    desdeM: Double,
    hastaM: Double,
) = Via(
    id,
    "secondary",
    null,
    null,
    null,
    SentidoUnico.NO,
    ref,
    null,
    (0..10).map { alEste(desdeM + (hastaM - desdeM) * it / 10) },
)

private fun vias() =
    IndiceVias(
        listOf(
            via(1, "Ma-30", 0.0, 3_000.0),
            via(2, "Ma-15", 3_000.0, 7_000.0),
            via(3, "Ma-3220", 7_000.0, 10_000.0),
        ),
    )

private fun hitosMa15() =
    (3_000..7_000 step 500).map { HitoKm("Ma-15", 20.0 + (it - 3_000) / 1000.0, alEste(it.toDouble())) }

/** Un viaje hacia el este a [metrosPorSegundo] con un punto por segundo, de [desdeM] a [hastaM], desde [inicioMs]. */
private fun viaje(
    inicioMs: Long,
    metrosPorSegundo: Double = 20.0,
    desdeM: Double = 0.0,
    hastaM: Double = 10_000.0,
): List<PuntoRecorrido> {
    val pasos = ((hastaM - desdeM) / metrosPorSegundo).toInt()
    return (0..pasos).map {
        val p = alEste(desdeM + it * metrosPorSegundo)
        PuntoRecorrido(p.lat, p.lon, inicioMs + it * 1_000L, metrosPorSegundo)
    }
}

private class BuscadorFalso(
    private val lugares: List<ResultadoBusqueda>,
) : Buscador {
    override suspend fun buscar(
        texto: String,
        cerca: PuntoGeo?,
        limite: Int,
    ): List<ResultadoBusqueda> = emptyList()

    override suspend fun lugaresPoblados(): List<ResultadoBusqueda> = lugares
}

/** Manacor queda 200 m pasada la meta de la Ma-15 (a 7 km) y a 2,8 km de la de la Ma-3220 (a 10 km). */
private fun manacor() = ResultadoBusqueda("Manacor", "pueblo", null, alEste(7_200.0))

@RunWith(RobolectricTestRunner::class)
class TramosViaTest {
    private lateinit var base: RallyDatabase
    private var conIndices = true
    private var ids = 0

    private var fallosDelMotor = 0

    private val fuente =
        FuenteIndicesVias {
            if (fallosDelMotor > 0) {
                fallosDelMotor--
                throw IllegalArgumentException("require del motor")
            }
            if (conIndices) IndicesDeVias(vias(), IndicePuntosKm(hitosMa15())) else null
        }

    private val lugares = LugaresCercanos(BuscadorFalso(listOf(manacor())))

    private fun guardador() =
        GuardadorTramosVia(
            base.tramosDao(),
            base.recorridosDao(),
            fuente,
            lugares,
            Dispatchers.Unconfined,
            { "via-${++ids}" },
            { 1_000L },
        )

    private fun migrador(guardador: GuardadorTramosVia = guardador()) =
        MigradorTramosVia(
            base.recorridosDao(),
            base.tramosDao(),
            base.subtramosDao(),
            guardador,
            fuente,
            lugares,
            Dispatchers.Unconfined,
        )

    @Before
    fun preparar() {
        val contexto = ApplicationProvider.getApplicationContext<Context>()
        base = Room.inMemoryDatabaseBuilder(contexto, RallyDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun cerrar() = base.close()

    private suspend fun recorridoConPuntos(
        puntos: List<PuntoRecorrido>,
        terminado: Boolean = true,
    ): Long {
        val dao = base.recorridosDao()
        val id =
            dao.insertar(
                RecorridoEntity(
                    inicioMs = puntos.first().tiempoMs,
                    finMs = if (terminado) puntos.last().tiempoMs else null,
                    distanciaM = 10_000.0,
                    destinoNombre = null,
                ),
            )
        dao.insertarPuntos(
            puntos.mapIndexed { i, p -> RecorridoPuntoEntity(id, i, p.lat, p.lon, p.tiempoMs, p.velocidadMs) },
        )
        return id
    }

    private suspend fun tramosVia() = base.tramosDao().tramosPorTipo(TIPO_VIA)

    /** Deja un tramo-viaje con una pasada del recorrido: lo que queda de haberlo cronometrado. */
    private suspend fun sembrarCronometrado(
        recorridoId: Long,
        inicioMs: Long,
    ) {
        val tramo = Tramo("viaje-$recorridoId", listOf(alEste(0.0), alEste(10_000.0)), 10_000.0)
        val marcas = Pasada(tramo.id, listOf(MarcaTiempo(0.0, 0L), MarcaTiempo(tramo.metaM, 500_000L)), 500_000L)
        base
            .tramosDao()
            .crear(
                tramo.aEntidad(null, 500L, null),
                marcas.aEntidad(OrigenPasada(inicioMs, recorridoId), tramo.cortesExactosM()),
            )
    }

    @Test
    fun `un viaje por tres carreteras se guarda como tres tramos de via con su pasada`() =
        runBlocking {
            val puntos = viaje(1_000_000L)
            val id = recorridoConPuntos(puntos)

            val resultado = guardador().trocearYMarcar(id, puntos)

            assertEquals(ResultadoTroceado.HECHO, resultado)
            val tramos = tramosVia()
            assertEquals(3, tramos.size)
            assertEquals(listOf("MA30", "MA15", "MA3220"), tramos.map { it.viaRef })
            assertTrue(tramos.all { it.sentido == "CRECIENTE" && it.recorridoOrigenId == id && it.nombre == null })
            for (t in tramos) {
                val pasadas = base.tramosDao().pasadas(t.id)
                assertEquals(1, pasadas.size)
                assertEquals(id, pasadas.single().recorridoId)
                assertTrue(pasadas.single().totalMs > 0)
            }
            assertTrue(base.recorridosDao().recorridosSinTrocear().isEmpty())
        }

    @Test
    fun `el nombre automatico lleva carretera kilometros y destino`() =
        runBlocking {
            val puntos = viaje(1_000_000L)
            guardador().trocear(recorridoConPuntos(puntos), puntos)

            val ma15 = tramosVia().single { it.viaRef == "MA15" }

            val nombre = checkNotNull(ma15.nombreAutomatico)
            assertTrue(nombre, nombre.startsWith("Ma-15 · km 20,"))
            assertTrue(nombre, nombre.endsWith(" · hacia Manacor"))
            assertEquals("Manacor", ma15.destino)
            assertNotNull(ma15.pkDesde)
            assertNotNull(ma15.pkHasta)
            // Las carreteras sin hitos llevan un PK estimado desde el extremo más cercano a Palma.
            val ma30 = tramosVia().single { it.viaRef == "MA30" }
            val nombre30 = checkNotNull(ma30.nombreAutomatico)
            assertTrue(nombre30, nombre30.startsWith("Ma-30 · km ~0,"))
            assertTrue(nombre30, nombre30.contains("→~3,"))
            // Sin ningún pueblo a 3 km de la meta, hacia dónde va se dice con el rumbo (este: Ma-30 va hacia el este).
            assertTrue(nombre30, nombre30.endsWith(" · hacia el este"))
            assertEquals("el este", ma30.destino)
        }

    @Test
    fun `una segunda pasada se anade al mismo tramo de via`() =
        runBlocking {
            val g = guardador()
            val primero = viaje(1_000_000L, 20.0)
            val segundo = viaje(90_000_000L, 25.0)
            g.trocearYMarcar(recorridoConPuntos(primero), primero)
            val id2 = recorridoConPuntos(segundo)

            g.trocearYMarcar(id2, segundo)

            val tramos = tramosVia()
            assertEquals(3, tramos.size)
            for (t in tramos) {
                val pasadas = base.tramosDao().pasadas(t.id)
                assertEquals(2, pasadas.size)
                val nueva = pasadas.first { it.recorridoId == id2 }
                assertTrue(nueva.totalMs < pasadas.first { it.recorridoId != id2 }.totalMs)
            }
        }

    @Test
    fun `trocear dos veces el mismo recorrido no duplica pasadas`() =
        runBlocking {
            val g = guardador()
            val puntos = viaje(1_000_000L)
            val id = recorridoConPuntos(puntos)

            g.trocear(id, puntos)
            g.trocear(id, puntos)

            assertEquals(3, tramosVia().size)
            assertTrue(tramosVia().all { base.tramosDao().pasadas(it.id).size == 1 })
        }

    @Test
    fun `sin vias instaladas no se trocea ni se marca`() =
        runBlocking {
            conIndices = false
            val puntos = viaje(1_000_000L)
            val id = recorridoConPuntos(puntos)

            val resultado = guardador().trocearYMarcar(id, puntos)

            assertEquals(ResultadoTroceado.SIN_DATOS, resultado)
            assertTrue(tramosVia().isEmpty())
            assertEquals(listOf(id), base.recorridosDao().recorridosSinTrocear().map { it.id })
        }

    /** Un tramo-viaje con su pasada y sus subtramos, como lo dejaba la v20. */
    private suspend fun sembrarVieja(recorridoId: Long) {
        val tramo = Tramo("viaje-viejo", listOf(alEste(0.0), alEste(10_000.0)), 10_000.0)
        val marcas = Pasada("viaje-viejo", listOf(MarcaTiempo(0.0, 0L), MarcaTiempo(tramo.metaM, 500_000L)), 500_000L)
        base
            .tramosDao()
            .crear(
                tramo.aEntidad("Mi viaje", 500L, "Ma-30 / Ma-15"),
                marcas.aEntidad(OrigenPasada(1_000_000L, recorridoId), tramo.cortesExactosM()),
            )
        for ((desde, hasta) in listOf(3_500.0 to 6_500.0, 1_000.0 to 5_000.0)) {
            base.subtramosDao().insertar(
                SubtramoEntity(
                    recorridoId = recorridoId,
                    tramoRefId = "viaje-viejo",
                    desdeM = desde,
                    hastaM = hasta,
                    longitudM = hasta - desde,
                    inicio = 1_000_000L,
                    tiempoMs = 100_000L,
                    mejorMs = null,
                    latDesde = BASE.lat,
                    lonDesde = BASE.lon,
                    latHasta = BASE.lat,
                    lonHasta = BASE.lon,
                ),
            )
        }
    }

    @Test
    fun `la migracion trocea lo guardado, es idempotente y no toca los tramos-viaje`() =
        runBlocking {
            val a = viaje(1_000_000L, 20.0)
            val b = viaje(90_000_000L, 25.0)
            val ida = recorridoConPuntos(a)
            val idb = recorridoConPuntos(b)
            recorridoConPuntos(viaje(200_000_000L), terminado = false)
            sembrarVieja(ida)
            sembrarCronometrado(idb, 90_000_000L)
            val viajesAntes = base.tramosDao().tramosPorTipo(TIPO_VIAJE)
            val pasadasViajeAntes = base.tramosDao().pasadas("viaje-viejo")

            val primera = migrador().migrar()
            val vias1 = tramosVia().map { it.id to base.tramosDao().pasadas(it.id).size }
            val segunda = migrador().migrar()
            val vias2 = tramosVia().map { it.id to base.tramosDao().pasadas(it.id).size }

            assertEquals(2, primera.recorridos)
            assertEquals(false, primera.pendiente)
            assertEquals(0, segunda.recorridos)
            assertEquals(vias1, vias2)
            assertEquals(3, vias2.size)
            assertTrue(vias2.all { it.second == 2 })
            // Los tramos-viaje y sus pasadas siguen intactos.
            assertEquals(viajesAntes, base.tramosDao().tramosPorTipo(TIPO_VIAJE))
            assertEquals(pasadasViajeAntes, base.tramosDao().pasadas("viaje-viejo"))
            // El recorrido sin terminar no se trocea.
            assertTrue(base.recorridosDao().recorridosSinTrocear().isEmpty())
            val origenes = tramosVia().flatMap { base.tramosDao().pasadas(it.id) }.mapNotNull { it.recorridoId }
            assertEquals(setOf(ida, idb), origenes.toSet())
        }

    @Test
    fun `la migracion situa los subtramos que caen en una sola carretera`() =
        runBlocking {
            val a = viaje(1_000_000L)
            sembrarVieja(recorridoConPuntos(a))

            val resumen = migrador().migrar()

            val porTramo = base.subtramosDao().observarDeTramo("viaje-viejo").first()
            val enMa15 = porTramo.single { it.desdeM == 3_500.0 }
            assertEquals("MA15", enMa15.viaRef)
            assertEquals("CRECIENTE", enMa15.sentido)
            assertNotNull(enMa15.pkDesde)
            // El que cruza dos carreteras se queda sin situar.
            assertNull(porTramo.single { it.desdeM == 1_000.0 }.viaRef)
            assertEquals(1, resumen.subtramos)
            // Repetirlo no cambia nada: el ya situado no se toca y el otro sigue sin carretera.
            assertEquals(0, migrador().migrar().subtramos)
            val despues = base.subtramosDao().observarDeTramo("viaje-viejo").first()
            assertEquals("MA15", despues.single { it.desdeM == 3_500.0 }.viaRef)
        }

    @Test
    fun `sin vias la migracion queda pendiente y no marca nada`() =
        runBlocking {
            conIndices = false
            val id = recorridoConPuntos(viaje(1_000_000L))
            sembrarCronometrado(id, 1_000_000L)

            val resumen = migrador().migrar()

            assertTrue(resumen.pendiente)
            assertEquals(0, resumen.recorridos)
            assertEquals(listOf(id), base.recorridosDao().recorridosSinTrocear().map { it.id })
            assertTrue(tramosVia().isEmpty())
        }

    @Test
    fun `un fallo del motor en un recorrido no se propaga, lo marca y no impide trocear los demas`() =
        runBlocking {
            val a = viaje(1_000_000L)
            val b = viaje(90_000_000L)
            val ida = recorridoConPuntos(a)
            val idb = recorridoConPuntos(b)
            sembrarCronometrado(ida, 1_000_000L)
            sembrarCronometrado(idb, 90_000_000L)
            fallosDelMotor = 1

            val resumen = migrador().migrar()

            // El primero (ida) falla con una IllegalArgumentException del motor: se marca y no se reintenta.
            assertTrue(base.recorridosDao().recorridosSinTrocear().isEmpty())
            assertEquals(1, resumen.recorridos)
            assertTrue(tramosVia().isNotEmpty())
            val origenes = tramosVia().flatMap { base.tramosDao().pasadas(it.id) }.mapNotNull { it.recorridoId }
            assertEquals(setOf(idb), origenes.toSet())
        }

    @Test
    fun `la migracion no trocea los recorridos que no se cronometraron y los marca`() =
        runBlocking {
            val cronometrado = recorridoConPuntos(viaje(1_000_000L))
            val sinCrono = recorridoConPuntos(viaje(90_000_000L))
            sembrarCronometrado(cronometrado, 1_000_000L)

            val resumen = migrador().migrar()

            assertEquals(1, resumen.recorridos)
            assertTrue(base.recorridosDao().recorridosSinTrocear().isEmpty())
            val origenes = tramosVia().flatMap { base.tramosDao().pasadas(it.id) }.mapNotNull { it.recorridoId }
            assertEquals(setOf(cronometrado), origenes.toSet())
            assertTrue(sinCrono !in origenes)
        }

    @Test
    fun `una segunda pasada mas larga alarga el tramo y la pasada antigua pasa a sector`() =
        runBlocking {
            val g = guardador()
            val corto = viaje(1_000_000L, 20.0, 0.0, 6_000.0)
            val largo = viaje(90_000_000L, 25.0)
            val id1 = recorridoConPuntos(corto)
            g.trocearYMarcar(id1, corto)
            val antes = tramosVia().single { it.viaRef == "MA15" }
            val id2 = recorridoConPuntos(largo)

            g.trocearYMarcar(id2, largo)

            val tramos = tramosVia()
            assertEquals(listOf("MA30", "MA15", "MA3220"), tramos.map { it.viaRef })
            val ma15 = tramos.single { it.viaRef == "MA15" }
            // El tramo es el mismo (conserva su id) y ha crecido hasta cubrir los cuatro kilómetros.
            assertEquals(antes.id, ma15.id)
            assertTrue(ma15.longitudM > antes.longitudM + 900.0)
            // La pasada nueva cubre el tramo unido entero: es la única completa; la antigua queda como de sector.
            assertEquals(listOf(id2), base.tramosDao().pasadas(ma15.id).map { it.recorridoId })
            val sectores = base.tramosDao().pasadasSector(ma15.id)
            assertEquals(listOf(id1), sectores.map { it.recorridoId })
            assertTrue(sectores.single().desdeM < 50.0)
            assertTrue(sectores.single().hastaM in 2_900.0..3_100.0)
            // Dos sectores: el trozo antiguo y el resto.
            assertEquals(1, CodecTramos.decodificarCortes(ma15.sectores).size)
            assertEquals(2, base.tramosDao().pasadas(tramos.single { it.viaRef == "MA30" }.id).size)
        }

    @Test
    fun `un trozo que cae dentro de un tramo se guarda como pasada de sector y no se repite`() =
        runBlocking {
            val g = guardador()
            val completo = viaje(1_000_000L)
            g.trocearYMarcar(recorridoConPuntos(completo), completo)
            val medio = viaje(90_000_000L, 20.0, 4_000.0, 6_000.0)
            val idMedio = recorridoConPuntos(medio)

            g.trocearYMarcar(idMedio, medio)
            g.trocear(idMedio, medio)

            val tramos = tramosVia()
            assertEquals(3, tramos.size)
            // Ninguna pasada completa nueva: el medio tramo no es una pasada del tramo entero.
            assertTrue(tramos.all { base.tramosDao().pasadas(it.id).size == 1 })
            val ma15 = tramos.single { it.viaRef == "MA15" }
            val sectores = base.tramosDao().pasadasSector(ma15.id)
            assertEquals(1, sectores.size)
            assertEquals(idMedio, sectores.single().recorridoId)
            assertTrue(sectores.single().desdeM in 900.0..1_100.0)
            assertTrue(sectores.single().hastaM in 2_900.0..3_100.0)
            assertTrue(tramos.filter { it.id != ma15.id }.all { base.tramosDao().pasadasSector(it.id).isEmpty() })
        }

    /** Lo que se siembra de un tramo de vía: ver [sembrarTramoVia]. */
    private data class SemillaVia(
        val id: String,
        val desdeM: Double,
        val hastaM: Double,
        val nombre: String,
        val pk: Pair<Double, Double>,
        val pasadas: Int,
        val creadoEn: Long,
    )

    /** Un tramo de vía DECRECIENTE de la Ma-15 sobre la recta del mundo de prueba, con [pasadas] pasadas completas. */
    private suspend fun sembrarTramoVia(semilla: SemillaVia) {
        val id = semilla.id
        val traza = (0..20).map { alEste(semilla.desdeM + (semilla.hastaM - semilla.desdeM) * it / 20) }
        val tramo = Tramo(id, traza, traza.longitudMetros())
        val via = DatosVia("MA15", semilla.pk.first, semilla.pk.second, SentidoVia.DECRECIENTE, "Palma", null)

        fun pasada(i: Int): PasadaEntity {
            val total = 300_000L + i * 1_000L
            val marcas = Pasada(id, listOf(MarcaTiempo(0.0, 0L), MarcaTiempo(tramo.metaM, total)), total)
            // La salida difiere entre tramos: el índice único no admite dos pasadas iguales (tramo, salida,
            // tiempo) y al fundir todas caen en el mismo tramo.
            val salida = 1_000L * (i + 1) + 1_000_000L * semilla.creadoEn
            return marcas.aEntidad(OrigenPasada(salida), tramo.cortesExactosM())
        }
        base.tramosDao().crear(tramo.aEntidad(null, semilla.creadoEn, semilla.nombre, via), pasada(0))
        for (i in 1 until semilla.pasadas) base.tramosDao().anadirPasada(pasada(i))
    }

    @Test
    fun `la migracion une los tres tramos de la Ma-15 en uno con tres sectores y conserva las 18 pasadas`() =
        runBlocking {
            // Como los de Joan: 27,3 a 17,6 / 17,3 a 9,1 / 8,8 a 3,0 con 6, 7 y 5 pasadas y huecos de 300 m.
            sembrarTramoVia(SemillaVia("a", 0.0, 9_700.0, "Ma-15 · km 27,3→17,6 · hacia Palma", 27.3 to 17.6, 6, 1))
            sembrarTramoVia(SemillaVia("b", 10_000.0, 18_200.0, "Ma-15 · km 17,3→9,1 · hacia Palma", 17.3 to 9.1, 7, 2))
            sembrarTramoVia(SemillaVia("c", 18_500.0, 24_300.0, "Ma-15 · km 8,8→3,0 · hacia Palma", 8.8 to 3.0, 5, 3))
            val viaje = Tramo("viaje-x", listOf(alEste(0.0), alEste(10_000.0)), 10_000.0)
            val unaPasada = Pasada("viaje-x", listOf(MarcaTiempo(0.0, 0L), MarcaTiempo(viaje.metaM, 1L)), 1L)
            base.tramosDao().crear(
                viaje.aEntidad("Un viaje", 4L, null),
                unaPasada.aEntidad(OrigenPasada(1L), viaje.cortesExactosM()),
            )

            val resumen = migrador().migrar()

            assertEquals(2, resumen.fundidos)
            val unido = tramosVia().single()
            // Sobrevive el que más pasadas tenía y conserva su id; el resto se funde en él.
            assertEquals("b", unido.id)
            assertTrue(unido.longitudM in 24_000.0..24_500.0)
            assertEquals(27.3, unido.pkDesde ?: 0.0, 1e-9)
            assertEquals(3.0, unido.pkHasta ?: 0.0, 1e-9)
            val nombre = unido.nombreAutomatico.orEmpty()
            assertTrue(nombre, nombre.startsWith("Ma-15 · km 27,3→3,0"))
            assertEquals(2, CodecTramos.decodificarCortes(unido.sectores).size)
            // Ninguna es pasada del tramo entero: el récord total empieza cuando se complete.
            assertTrue(base.tramosDao().pasadas(unido.id).isEmpty())
            assertNull(base.tramosDao().mejorPasada(unido.id))
            assertTrue(base.tramosDao().mejoresPasadas().none { it.tramoId == unido.id })
            // Las 18, como pasadas de sector en su sitio de la traza unida.
            val sectores = base.tramosDao().pasadasSector(unido.id)
            assertEquals(18, sectores.size)
            assertEquals(6, sectores.count { it.desdeM < 5_000.0 })
            assertEquals(7, sectores.count { it.desdeM in 5_000.0..15_000.0 })
            assertEquals(5, sectores.count { it.desdeM > 15_000.0 })
            assertTrue(sectores.all { it.hastaM > it.desdeM && it.totalMs >= 300_000L })
            // El viaje no se toca y no entra en la fusión.
            assertEquals(1, base.tramosDao().tramosPorTipo(TIPO_VIAJE).size)
            assertEquals(1, base.tramosDao().pasadas("viaje-x").size)

            // Idempotente: repetirlo no cambia nada.
            val segunda = migrador().migrar()
            assertEquals(0, segunda.fundidos)
            assertEquals(unido, tramosVia().single())
            assertEquals(sectores, base.tramosDao().pasadasSector(unido.id))
        }

    @Test
    fun `fundir otra vez reubica las pasadas de sector de un tramo ya unido y no pierde ninguna`() =
        runBlocking {
            sembrarTramoVia(SemillaVia("a", 0.0, 4_000.0, "Ma-15 · km 27,3→23,3 · hacia Palma", 27.3 to 23.3, 2, 1))
            sembrarTramoVia(SemillaVia("b", 4_100.0, 8_000.0, "Ma-15 · km 23,2→19,3 · hacia Palma", 23.2 to 19.3, 1, 2))
            migrador().migrar()
            val unido = tramosVia().single()
            assertEquals(3, base.tramosDao().pasadasSector(unido.id).size)
            // Un tramo nuevo a continuación del ya unido: se vuelve a fundir y las pasadas de sector se reubican.
            sembrarTramoVia(
                SemillaVia("c", 8_300.0, 12_000.0, "Ma-15 · km 19,0→15,3 · hacia Palma", 19.0 to 15.3, 1, 3),
            )

            val resumen = migrador().migrar()

            assertEquals(1, resumen.fundidos)
            val total = tramosVia().single()
            assertEquals(4, base.tramosDao().pasadasSector(total.id).size)
            assertTrue(base.tramosDao().pasadas(total.id).isEmpty())
            assertEquals(2, CodecTramos.decodificarCortes(total.sectores).size)
            assertTrue(base.tramosDao().pasadasSector(total.id).maxOf { it.hastaM } in 11_800.0..12_100.0)
        }

    @Test
    fun `la pasada llega a todos los tramos de via solapados que se cubren entero`() =
        runBlocking {
            val g = guardador()
            val primero = viaje(1_000_000L)
            g.trocearYMarcar(recorridoConPuntos(primero), primero)
            // Un duplicado heredado: otro tramo de vía de la misma carretera y sentido, con su pasada.
            val ma15 = tramosVia().single { it.viaRef == "MA15" }
            val pasada = base.tramosDao().pasadas(ma15.id).single()
            base.tramosDao().crear(ma15.copy(id = "duplicado"), pasada.copy(id = 0, tramoId = "duplicado"))
            val segundo = viaje(90_000_000L, 25.0)
            val id2 = recorridoConPuntos(segundo)

            g.trocearYMarcar(id2, segundo)

            for (id in listOf(ma15.id, "duplicado")) {
                assertTrue(id, base.tramosDao().pasadas(id).any { it.recorridoId == id2 })
            }
        }

    @Test
    fun `dos pasadas por el mismo trozo en un viaje guardan las dos`() =
        runBlocking {
            val g = guardador()
            // Ida por las tres carreteras, vuelta al principio sin recorrerlas (salto) y segunda ida más tarde.
            val primera = viaje(1_000_000L, 20.0)
            val segunda = viaje(5_000_000L, 25.0)
            val puntos = primera + segunda
            val id = recorridoConPuntos(puntos)

            g.trocearYMarcar(id, puntos)

            val crecientes = tramosVia().filter { it.sentido == "CRECIENTE" }
            assertEquals(listOf("MA30", "MA15", "MA3220"), crecientes.map { it.viaRef })
            for (t in crecientes) {
                val pasadas = base.tramosDao().pasadas(t.id)
                assertEquals(t.viaRef, 2, pasadas.size)
                assertTrue(pasadas.all { it.recorridoId == id })
                assertEquals(2, pasadas.map { it.puntosDesdeMs }.toSet().size)
            }
        }

    @Test
    fun `una pasada ya guardada por la conduccion en vivo no se repite al trocear`() =
        runBlocking {
            val g = guardador()
            val puntos = viaje(1_000_000L)
            val id = recorridoConPuntos(puntos)
            g.trocear(id, puntos)
            // La misma pasada con un intervalo que solapa casi todo (la detección en vivo no empieza justo ahí).
            val ma15 = tramosVia().single { it.viaRef == "MA15" }
            val vivo = base.tramosDao().pasadas(ma15.id).single()
            val desde = checkNotNull(vivo.puntosDesdeMs) + 1_000
            val hasta = checkNotNull(vivo.puntosHastaMs) + 1_000
            // Otra salida y otro tiempo por unos ms (el índice único no admite dos pasadas iguales) y el intervalo
            // corrido.
            val otra =
                vivo.copy(
                    id = 0,
                    inicio = vivo.inicio + 300,
                    totalMs = vivo.totalMs + 200,
                    puntosDesdeMs = desde,
                    puntosHastaMs = hasta,
                )
            base.tramosDao().insertarPasada(otra)

            g.trocear(id, puntos)

            assertEquals(2, base.tramosDao().pasadas(ma15.id).size)
        }

    @Test
    fun `un trozo dentro de un tramo guardado ya no se pierde ni deja coordenadas en el registro`() =
        runBlocking {
            val g = guardador()
            val completo = viaje(1_000_000L)
            g.trocearYMarcar(recorridoConPuntos(completo), completo)
            ShadowLog.clear()
            val medio = viaje(90_000_000L, 20.0, 4_000.0, 6_000.0)

            g.trocearYMarcar(recorridoConPuntos(medio), medio)

            val avisos = ShadowLog.getLogsForTag("GuardadorTramosVia").filter { it.type == Log.WARN }
            assertTrue(avisos.toString(), avisos.isEmpty())
            assertEquals(1, base.tramosDao().pasadasSector(tramosVia().single { it.viaRef == "MA15" }.id).size)
            assertTrue(ShadowLog.getLogs().none { Regex("""\d+\.\d{3,}""").containsMatchIn(it.msg) })
        }

    @Test
    fun `los subtramos que no se pueden situar se marcan y no se reintentan en cada arranque`() =
        runBlocking {
            sembrarVieja(recorridoConPuntos(viaje(1_000_000L)))

            val primera = migrador().migrar()

            assertEquals(1, primera.subtramos)
            assertTrue("el no situable ya está intentado", base.subtramosDao().sinVia().isEmpty())
            val subtramos = base.subtramosDao().observarDeTramo("viaje-viejo").first()
            val intentado = subtramos.single { it.desdeM == 1_000.0 }
            assertNull(intentado.viaRef)
            assertEquals(0, migrador().migrar().subtramos)
        }

    /** El mismo viaje que [viaje] pero hacia el oeste (de [hastaM] a [desdeM]). */
    private fun viajeAlOeste(
        inicioMs: Long,
        metrosPorSegundo: Double = 20.0,
    ): List<PuntoRecorrido> =
        viaje(inicioMs, metrosPorSegundo).let { ida ->
            ida.reversed().mapIndexed { i, p -> p.copy(tiempoMs = inicioMs + i * 1_000L) }
        }

    @Test
    fun `un trozo con el eje invertido se anade al tramo existente con su sentido`() =
        runBlocking {
            val g = guardador()
            val primero = viaje(1_000_000L)
            g.trocearYMarcar(recorridoConPuntos(primero), primero)
            // El eje de OSM cambió: lo guardado como CRECIENTE ahora sería DECRECIENTE; se simula guardándolo así.
            base.openHelper.writableDatabase.execSQL("UPDATE tramo SET sentido = 'DECRECIENTE' WHERE tipo = 'VIA'")
            val segundo = viaje(90_000_000L, 25.0)
            val id2 = recorridoConPuntos(segundo)

            g.trocearYMarcar(id2, segundo)

            val tramos = tramosVia()
            assertEquals(3, tramos.size)
            assertTrue(tramos.all { it.sentido == "DECRECIENTE" })
            for (t in tramos) {
                assertTrue(t.viaRef, base.tramosDao().pasadas(t.id).any { it.recorridoId == id2 })
            }
        }

    @Test
    fun `el sentido contrario real crea un tramo nuevo con el sentido opuesto`() =
        runBlocking {
            val g = guardador()
            val ida = viaje(1_000_000L)
            g.trocearYMarcar(recorridoConPuntos(ida), ida)
            val vuelta = viajeAlOeste(90_000_000L)
            val id2 = recorridoConPuntos(vuelta)

            g.trocearYMarcar(id2, vuelta)

            val ma15 = tramosVia().filter { it.viaRef == "MA15" }
            assertEquals(2, ma15.size)
            assertEquals(setOf("CRECIENTE", "DECRECIENTE"), ma15.map { it.sentido }.toSet())
            val contrario = ma15.single { it.sentido == "DECRECIENTE" }
            assertEquals(listOf(id2), base.tramosDao().pasadas(contrario.id).map { it.recorridoId })
            assertEquals(1, base.tramosDao().pasadas(ma15.single { it.sentido == "CRECIENTE" }.id).size)
        }

    /** Deja los tramos de vía como los de antes de H31: sin destino y con el nombre automático sin «hacia …». */
    private suspend fun dejarSinDestino(vararg viaRefs: String) {
        val sql = base.openHelper.writableDatabase
        for (ref in viaRefs) {
            sql.execSQL("UPDATE tramo SET destino = NULL, nombreAutomatico = 'Via $ref · 3,0 km' WHERE viaRef = '$ref'")
        }
    }

    @Test
    fun `la migracion pone pueblo o rumbo a los tramos sin destino y no toca el nombre propio`() =
        runBlocking {
            val puntos = viaje(1_000_000L)
            guardador().trocearYMarcar(recorridoConPuntos(puntos), puntos)
            dejarSinDestino("MA30", "MA15", "MA3220")
            base.tramosDao().renombrar(tramosVia().single { it.viaRef == "MA15" }.id, "Mi subida")

            val resumen = migrador().migrar()

            assertEquals(false, resumen.pendiente)
            val ma15 = tramosVia().single { it.viaRef == "MA15" }
            assertEquals("Mi subida", ma15.nombre)
            assertEquals("Manacor", ma15.destino)
            val ma3220 = tramosVia().single { it.viaRef == "MA3220" }
            assertNull(ma3220.nombre)
            assertEquals("Manacor", ma3220.destino)
            assertEquals("Via MA3220 · 3,0 km · hacia Manacor", ma3220.nombreAutomatico)
            val ma30 = tramosVia().single { it.viaRef == "MA30" }
            assertEquals("el este", ma30.destino)
            assertEquals("Via MA30 · 3,0 km · hacia el este", ma30.nombreAutomatico)
        }

    @Test
    fun `la migracion no cambia un destino ya guardado y es idempotente`() =
        runBlocking {
            val puntos = viaje(1_000_000L)
            guardador().trocearYMarcar(recorridoConPuntos(puntos), puntos)
            dejarSinDestino("MA30")
            val antes = tramosVia().filter { it.viaRef != "MA30" }

            migrador().migrar()
            val primera = tramosVia()
            migrador().migrar()

            assertEquals(antes, primera.filter { it.viaRef != "MA30" })
            assertEquals(primera, tramosVia())
            assertEquals("el este", primera.single { it.viaRef == "MA30" }.destino)
        }
}
