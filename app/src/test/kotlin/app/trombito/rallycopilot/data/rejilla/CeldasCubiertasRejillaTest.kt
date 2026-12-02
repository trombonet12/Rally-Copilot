package app.trombito.rallycopilot.data.rejilla

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.data.db.PasadaCeldaEntity
import app.trombito.rallycopilot.data.db.RallyDatabase
import app.trombito.rallycopilot.data.db.RecorridoEntity
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.longitudMetros
import app.trombito.rallycopilot.motor.rejilla.CeldaRejilla
import app.trombito.rallycopilot.motor.rejilla.SentidoCelda
import app.trombito.rallycopilot.motor.tramos.Tramo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Celdas que cubre un tramo guardado (geometría) o un viaje (pasadas propias). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CeldasCubiertasRejillaTest {
    private lateinit var base: RallyDatabase
    private var datos: DatosRejilla? = null
    private val tramos = HashMap<String, Tramo>()

    private val fuente =
        object : FuenteRejilla {
            override suspend fun datos(): DatosRejilla? = datos
        }

    private val metrosPorGrado = Math.toRadians(PuntoGeo.RADIO_TIERRA_M)

    @Before
    fun preparar() {
        val contexto = ApplicationProvider.getApplicationContext<Context>()
        base = Room.inMemoryDatabaseBuilder(contexto, RallyDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun cerrar() = base.close()

    private fun cubiertas() =
        CeldasCubiertasRejilla(
            fuente,
            base.rejillaDao(),
            { id -> tramos[id] },
            UnconfinedTestDispatcher(),
        )

    private fun enCarretera(metros: Double) = PuntoGeo(39.5 + metros / metrosPorGrado, 2.6)

    private fun traza(
        desdeM: Double,
        hastaM: Double,
    ) = (0..((hastaM - desdeM) / PASO_M).toInt()).map { enCarretera(desdeM + it * PASO_M) }

    private fun celda(
        id: String,
        desdeM: Double,
        hastaM: Double,
    ): CeldaRejilla {
        val t = traza(desdeM, hastaM)
        return CeldaRejilla(id, "Ma-10", SentidoCelda.CRECIENTE, null, null, null, t.longitudMetros(), "h1", t)
    }

    private fun tramo(
        id: String,
        desdeM: Double,
        hastaM: Double,
    ): Tramo {
        val t = traza(desdeM, hastaM)
        return Tramo(id, t, t.longitudMetros())
    }

    private fun rejillaDeTres() {
        datos =
            DatosRejilla(
                listOf(
                    celda(ID_1, 0.0, 2_000.0),
                    celda(ID_2, 2_000.0, 4_000.0),
                    celda(ID_3, 4_000.0, 6_000.0),
                ),
            )
    }

    @Test
    fun `sin rejilla descargada no se sabe nada`() =
        runBlocking {
            tramos["t"] = tramo("t", 0.0, 4_000.0)
            assertNull(cubiertas().deTramo("t"))
            assertNull(cubiertas().deViaje(1))
        }

    @Test
    fun `un tramo cubre las celdas que recorre enteras y no las de a medias`() =
        runBlocking {
            rejillaDeTres()
            tramos["t"] = tramo("t", -100.0, 5_000.0)

            assertEquals(listOf(ID_1, ID_2), cubiertas().deTramo("t"))
        }

    @Test
    fun `un tramo corto dentro de una celda no cubre ninguna y uno inexistente tampoco`() =
        runBlocking {
            rejillaDeTres()
            tramos["corto"] = tramo("corto", 500.0, 1_500.0)

            val cubiertas = cubiertas()
            assertEquals(emptyList<String>(), cubiertas.deTramo("corto"))
            assertEquals(emptyList<String>(), cubiertas.deTramo("no-existe"))
        }

    @Test
    fun `un tramo recorrido al reves no cubre las celdas`() =
        runBlocking {
            rejillaDeTres()
            val t = traza(-100.0, 4_100.0).reversed()
            tramos["inverso"] = Tramo("inverso", t, t.longitudMetros())

            assertEquals(emptyList<String>(), cubiertas().deTramo("inverso"))
        }

    @Test
    fun `el resultado de un tramo se guarda mientras no cambie el tramo ni la rejilla`() =
        runBlocking {
            rejillaDeTres()
            tramos["t"] = tramo("t", -100.0, 2_100.0)
            val cubiertas = cubiertas()

            assertEquals(listOf(ID_1), cubiertas.deTramo("t"))
            tramos["t"] = tramo("t", -100.0, 2_100.0)
            assertEquals(listOf(ID_1), cubiertas.deTramo("t"))

            // El tramo crece: se recalcula.
            tramos["t"] = tramo("t", -100.0, 4_100.0)
            assertEquals(listOf(ID_1, ID_2), cubiertas.deTramo("t"))

            // Rejilla nueva: se recalcula.
            datos = DatosRejilla(listOf(celda(ID_3, 0.0, 2_000.0)))
            assertEquals(listOf(ID_3), cubiertas.deTramo("t"))
        }

    @Test
    fun `un viaje cubre las celdas con pasada propia sin repetir`() =
        runBlocking {
            rejillaDeTres()
            val viaje = nuevoRecorrido()
            val otro = nuevoRecorrido()
            val dao = base.rejillaDao()
            dao.insertar(pasada(ID_2, inicio = 1, recorridoId = viaje))
            dao.insertar(pasada(ID_1, inicio = 2, recorridoId = viaje))
            dao.insertar(pasada(ID_1, inicio = 3, recorridoId = viaje))
            dao.insertar(pasada(ID_3, inicio = 4, recorridoId = otro))

            val cubiertas = cubiertas()
            assertEquals(listOf(ID_2, ID_1), cubiertas.deViaje(viaje))
            assertEquals(emptyList<String>(), cubiertas.deViaje(99))
        }

    private suspend fun nuevoRecorrido(): Long =
        base.recorridosDao().insertar(
            RecorridoEntity(inicioMs = 1_000, finMs = 2_000, distanciaM = 2_000.0, destinoNombre = null),
        )

    private fun pasada(
        celdaId: String,
        inicio: Long,
        recorridoId: Long,
    ) = PasadaCeldaEntity(
        celdaId = celdaId,
        huella = "h1",
        inicio = inicio,
        totalMs = 1_000,
        marcas = "0:0",
        recorridoId = recorridoId,
    )

    private companion object {
        const val PASO_M = 20.0
        const val ID_1 = "es.07.ma-10.c.001"
        const val ID_2 = "es.07.ma-10.c.002"
        const val ID_3 = "es.07.ma-10.c.003"
    }
}
