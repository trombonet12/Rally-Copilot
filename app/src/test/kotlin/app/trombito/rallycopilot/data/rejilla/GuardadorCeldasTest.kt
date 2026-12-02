package app.trombito.rallycopilot.data.rejilla

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.data.db.PasadaCeldaEntity
import app.trombito.rallycopilot.data.db.RallyDatabase
import app.trombito.rallycopilot.data.db.RecorridoEntity
import app.trombito.rallycopilot.data.recorridos.PuntoRecorrido
import app.trombito.rallycopilot.data.tramos.CodecTramos
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.longitudMetros
import app.trombito.rallycopilot.motor.rejilla.CeldaRejilla
import app.trombito.rallycopilot.motor.rejilla.SentidoCelda
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Pasadas por celda de la rejilla al cerrar un viaje (H37) y su consulta del mejor por celda. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class GuardadorCeldasTest {
    private lateinit var base: RallyDatabase
    private var datos: DatosRejilla? = null

    private val fuente =
        object : FuenteRejilla {
            override suspend fun datos(): DatosRejilla? = datos
        }

    private val metrosPorGrado = Math.toRadians(PuntoGeo.RADIO_TIERRA_M)
    private val inicioEpoch = 1_700_000_000_000L

    @Before
    fun preparar() {
        val contexto = ApplicationProvider.getApplicationContext<Context>()
        base = Room.inMemoryDatabaseBuilder(contexto, RallyDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun cerrar() = base.close()

    private fun guardador() = GuardadorCeldas(fuente, base.rejillaDao(), UnconfinedTestDispatcher())

    /** Punto de la carretera recta hacia el norte a [metros] de su origen. */
    private fun enCarretera(metros: Double) = PuntoGeo(39.5 + metros / metrosPorGrado, 2.6)

    private fun celda(
        id: String,
        desdeM: Double,
        hastaM: Double,
        huella: String = "h1",
    ): CeldaRejilla {
        val traza = (0..((hastaM - desdeM) / PASO_M).toInt()).map { enCarretera(desdeM + it * PASO_M) }
        val longitud = traza.longitudMetros()
        return CeldaRejilla(id, "Ma-10", SentidoCelda.CRECIENTE, null, null, null, longitud, huella, traza)
    }

    /** Viaje a [mps] m/s por la carretera entre [desdeM] y [hastaM], un punto por segundo desde [t0Ms]. */
    private fun viaje(
        desdeM: Double,
        hastaM: Double,
        mps: Double = 20.0,
        t0Ms: Long = inicioEpoch,
    ): List<PuntoRecorrido> =
        (0..((hastaM - desdeM) / mps).toInt()).map {
            PuntoRecorrido(enCarretera(desdeM + it * mps).lat, 2.6, t0Ms + it * 1000L, mps)
        }

    private fun primeraCelda() = celda(ID_1, 0.0, 2_000.0)

    private fun segundaCelda() = celda(ID_2, 2_000.0, 4_000.0)

    private suspend fun nuevoRecorrido(): Long =
        base.recorridosDao().insertar(
            RecorridoEntity(
                inicioMs = inicioEpoch,
                finMs = inicioEpoch + 200_000,
                distanciaM = 2_000.0,
                destinoNombre = null,
            ),
        )

    @Test
    fun `sin rejilla descargada no guarda nada y no falla`() =
        runBlocking {
            val id = nuevoRecorrido()
            assertEquals(0, guardador().guardar(id, viaje(0.0, 2_100.0)))
            assertEquals(0, base.rejillaDao().contar())
        }

    @Test
    fun `guarda una pasada por cada celda recorrida entera con sus marcas`() =
        runBlocking {
            datos = DatosRejilla(listOf(primeraCelda(), segundaCelda()))
            val id = nuevoRecorrido()

            val nuevas = guardador().guardar(id, viaje(0.0, 4_100.0))

            assertEquals(2, nuevas)
            val dao = base.rejillaDao()
            val primera = checkNotNull(dao.mejorDeCelda(ID_1, "h1"))
            assertEquals(99_500.0, primera.totalMs.toDouble(), 2.0)
            assertEquals(id, primera.recorridoId)
            assertEquals(inicioEpoch.toDouble(), primera.inicio.toDouble(), 2.0)
            val marcas = CodecTramos.decodificarMarcas(primera.marcas)
            assertEquals(0.0, marcas.first().distanciaM, 1e-9)
            assertTrue(marcas.last().tMs >= 99_000)
            assertEquals(listOf(ID_1, ID_2), dao.pasadasDeRecorrido(id).map { it.celdaId })
        }

    @Test
    fun `una celda a medias no se guarda y guardar dos veces no duplica`() =
        runBlocking {
            datos = DatosRejilla(listOf(primeraCelda(), segundaCelda()))
            val id = nuevoRecorrido()
            val recorrido = viaje(0.0, 3_000.0)

            assertEquals(1, guardador().guardar(id, recorrido))
            assertEquals(0, guardador().guardar(id, recorrido))

            assertEquals(1, base.rejillaDao().contar())
            assertNull(base.rejillaDao().mejorDeCelda(ID_2, "h1"))
        }

    @Test
    fun `el mejor por celda es el mas rapido de la huella pedida`() =
        runBlocking {
            datos = DatosRejilla(listOf(primeraCelda()))
            val id = nuevoRecorrido()
            val g = guardador()
            g.guardar(id, viaje(0.0, 2_100.0, mps = 15.0))
            g.guardar(id, viaje(0.0, 2_100.0, mps = 25.0, t0Ms = inicioEpoch + 1_000_000))
            g.guardar(id, viaje(0.0, 2_100.0, mps = 20.0, t0Ms = inicioEpoch + 2_000_000))
            val dao = base.rejillaDao()
            dao.insertar(
                PasadaCeldaEntity(celdaId = ID_1, huella = "vieja", inicio = 1, totalMs = 10_000, marcas = "0:0"),
            )

            val mejor = checkNotNull(dao.mejorDeCelda(ID_1, "h1"))
            assertEquals(79_600.0, mejor.totalMs.toDouble(), 3.0) // 1990 m a 25 m/s
            assertEquals(4, dao.pasadasDeCelda(ID_1).size)
            assertEquals(10_000L, dao.pasadasDeCelda(ID_1).first().totalMs)
            // Por celda, el mejor de cualquier huella.
            assertEquals(listOf(10_000L), dao.mejoresPorCelda().map { it.totalMs })
            assertNotNull(dao.mejorDeCelda(ID_1, "vieja"))
        }

    @Test
    fun `borrar el viaje conserva las pasadas de celda sin viaje`() =
        runBlocking {
            datos = DatosRejilla(listOf(primeraCelda()))
            val id = nuevoRecorrido()
            guardador().guardar(id, viaje(0.0, 2_100.0))

            base.recorridosDao().borrar(id)

            val pasada = checkNotNull(base.rejillaDao().mejorDeCelda(ID_1, "h1"))
            assertNull(pasada.recorridoId)
        }

    private companion object {
        const val PASO_M = 20.0
        const val ID_1 = "es.07.ma-10.c.001"
        const val ID_2 = "es.07.ma-10.c.002"
    }
}
