package app.trombito.rallycopilot.data.rejilla

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.data.db.RallyDatabase
import app.trombito.rallycopilot.data.db.RecorridoEntity
import app.trombito.rallycopilot.data.db.RecorridoPuntoEntity
import app.trombito.rallycopilot.domain.diagnostico.NivelRegistro
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.longitudMetros
import app.trombito.rallycopilot.motor.rejilla.CeldaRejilla
import app.trombito.rallycopilot.motor.rejilla.SentidoCelda
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Barrido de los viajes antiguos para que aporten sus pasadas por celda (H37): una vez por versión de rejilla. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class BarridoCeldasTest {
    private lateinit var base: RallyDatabase
    private var datos: DatosRejilla? = null

    private val fuente =
        object : FuenteRejilla {
            override suspend fun datos(): DatosRejilla? = datos
        }

    private val marca =
        object : MarcaBarridoCeldas {
            var version: String? = null

            override fun leer(): String? = version

            override fun guardar(version: String) {
                this.version = version
            }
        }

    private val lineas = mutableListOf<String>()

    private val registro =
        object : RegistroDiagnostico {
            override fun registrar(
                nivel: NivelRegistro,
                etiqueta: String,
                mensaje: String,
            ) {
                lineas += mensaje
            }

            override fun registrarSincrono(
                nivel: NivelRegistro,
                etiqueta: String,
                mensaje: String,
            ) = registrar(nivel, etiqueta, mensaje)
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

    private fun barrido(navegando: () -> Boolean = { false }): BarridoCeldas {
        val dispatcher = UnconfinedTestDispatcher()
        val guardador = GuardadorCeldas(fuente, base.rejillaDao(), dispatcher)
        return BarridoCeldas(
            fuente,
            guardador,
            base.recorridosDao(),
            marca,
            registro,
            dispatcher,
            navegando,
            esperaMs = 0L,
            tamanoLote = 1,
        )
    }

    private fun enCarretera(metros: Double) = PuntoGeo(39.5 + metros / metrosPorGrado, 2.6)

    private fun celda(
        id: String,
        desdeM: Double,
        hastaM: Double,
    ): CeldaRejilla {
        val traza = (0..((hastaM - desdeM) / PASO_M).toInt()).map { enCarretera(desdeM + it * PASO_M) }
        return CeldaRejilla(id, "Ma-10", SentidoCelda.CRECIENTE, null, null, null, traza.longitudMetros(), "h1", traza)
    }

    private fun primeraCelda() = celda(ID_1, 0.0, 2_000.0)

    private fun segundaCelda() = celda(ID_2, 2_000.0, 4_000.0)

    /** Viaje terminado de 0 a 4,1 km a 20 m/s que arranca en [t0Ms]; devuelve su id. */
    private suspend fun nuevoViaje(t0Ms: Long): Long {
        val dao = base.recorridosDao()
        val id =
            dao.insertar(
                RecorridoEntity(inicioMs = t0Ms, finMs = t0Ms + 210_000, distanciaM = 4_100.0, destinoNombre = null),
            )
        dao.insertarPuntos(
            (0..(4_100 / 20)).map {
                RecorridoPuntoEntity(id, it, enCarretera(it * 20.0).lat, 2.6, t0Ms + it * 1000L, 20.0)
            },
        )
        return id
    }

    @Test
    fun `la primera vez barre todos los viajes y guarda sus pasadas`() =
        runBlocking {
            datos = DatosRejilla(listOf(primeraCelda(), segundaCelda()))
            nuevoViaje(inicioEpoch)
            nuevoViaje(inicioEpoch + 1_000_000)

            val resumen = barrido().barrer()

            assertEquals(ResumenBarridoCeldas(viajes = 2, pasadas = 4), resumen)
            assertEquals(4, base.rejillaDao().contar())
            assertEquals(datos?.version, marca.version)
            assertEquals(listOf("Diagnostico rejilla barrido viajes=2 pasadas=4"), lineas)
        }

    @Test
    fun `la segunda vez con la misma rejilla no repite`() =
        runBlocking {
            datos = DatosRejilla(listOf(primeraCelda(), segundaCelda()))
            nuevoViaje(inicioEpoch)

            assertEquals(2, barrido().barrer()?.pasadas)
            assertNull(barrido().barrer())

            assertEquals(2, base.rejillaDao().contar())
            assertEquals(1, lineas.size)
        }

    @Test
    fun `con una rejilla nueva vuelve a barrer sin duplicar lo ya guardado`() =
        runBlocking {
            datos = DatosRejilla(listOf(primeraCelda()))
            nuevoViaje(inicioEpoch)
            assertEquals(1, barrido().barrer()?.pasadas)
            val versionVieja = marca.version

            datos = DatosRejilla(listOf(primeraCelda(), segundaCelda()))
            val resumen = barrido().barrer()

            // Solo la celda nueva suma: la primera ya estaba (mismo inicio) y no se duplica.
            assertEquals(ResumenBarridoCeldas(viajes = 1, pasadas = 1), resumen)
            assertEquals(2, base.rejillaDao().contar())
            assertNotEquals(versionVieja, marca.version)
        }

    @Test
    fun `sin rejilla no hace nada y queda pendiente`() =
        runBlocking {
            nuevoViaje(inicioEpoch)

            assertNull(barrido().barrer())

            assertNull(marca.version)
            assertEquals(0, base.rejillaDao().contar())
            assertTrue(lineas.isEmpty())
        }

    @Test
    fun `no corre mientras hay una sesion de navegacion activa`() =
        runBlocking {
            datos = DatosRejilla(listOf(primeraCelda()))
            nuevoViaje(inicioEpoch)
            var consultas = 0

            barrido { ++consultas <= 3 }.barrer()

            assertEquals(4, consultas) // tres esperas en navegación y la que lo deja pasar
            assertEquals(1, base.rejillaDao().contar())
        }

    @Test
    fun `los viajes sin terminar no se barren`() =
        runBlocking {
            datos = DatosRejilla(listOf(primeraCelda()))
            base.recorridosDao().insertar(
                RecorridoEntity(inicioMs = inicioEpoch, finMs = null, distanciaM = 0.0, destinoNombre = null),
            )

            assertEquals(ResumenBarridoCeldas(viajes = 0, pasadas = 0), barrido().barrer())
        }

    private companion object {
        const val PASO_M = 20.0
        const val ID_1 = "es.07.ma-10.c.001"
        const val ID_2 = "es.07.ma-10.c.002"
    }
}
