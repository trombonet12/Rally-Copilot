package app.trombito.rallycopilot.data.region

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.data.datosmapa.EntornoDatosMapa
import app.trombito.rallycopilot.data.db.AjustesMapasEntity
import app.trombito.rallycopilot.data.db.RallyDatabase
import app.trombito.rallycopilot.data.detalle.AlmacenDetalle
import app.trombito.rallycopilot.data.detalle.FuenteFalsa
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.region.EstimacionSatelite
import app.trombito.rallycopilot.motor.region.NivelSatelite
import app.trombito.rallycopilot.motor.region.Region
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** El satélite de una comunidad: qué teselas pide, dónde las guarda y cuándo da el nivel por completo. */
@RunWith(RobolectricTestRunner::class)
class EjecutorSateliteRegionTest {
    @get:Rule val carpeta = TemporaryFolder()

    private lateinit var entorno: EntornoDatosMapa
    private lateinit var base: RallyDatabase

    private val caja = Rectangulo(oeste = 2.90, sur = 39.60, este = 2.93, norte = 39.62)
    private val region = Region("es-xx", "Región de prueba", caja)

    @Before
    fun preparar() {
        val contexto = ApplicationProvider.getApplicationContext<Context>()
        entorno = EntornoDatosMapa(carpeta.newFolder("e"))
        base = Room.inMemoryDatabaseBuilder(contexto, RallyDatabase::class.java).allowMainThreadQueries().build()
        entorno.mapa.mkdirs()
        File(entorno.mapa, "regiones.json").writeText(
            """{"v":1,"regiones":[{"id":"es-xx","nombre":"Región de prueba","bbox":[2.90,39.60,2.93,39.62]}]}""",
        )
    }

    @After
    fun cerrar() {
        base.close()
        entorno.close()
    }

    private fun ejecutor(fuente: FuenteFalsa) =
        EjecutorSateliteRegion(entorno.config, base.ajustesMapasDao(), fuente, RegionActiva(entorno.mapa))

    private fun teselasGuardadas(): Long =
        AlmacenDetalle(SateliteRegionArchivos.mbtiles(entorno.mapa, "es-xx")).use { it.contarTeselas() }

    private fun esperadas(
        desde: Int,
        hasta: Int,
    ) = (desde..hasta).sumOf { EstimacionSatelite.teselasDeZoom(region, it).size }

    @Test
    fun `el general pide las teselas de z8 a z14 de la comunidad y anota el nivel`() =
        runBlocking {
            val fuente = FuenteFalsa()

            val resultado = ejecutor(fuente).ejecutar("es-xx", NivelSatelite.GENERAL)

            assertEquals(ResultadoSateliteRegion.HECHO, resultado)
            assertEquals(esperadas(8, 14), fuente.pedidas.size)
            assertEquals((8..14).toSet(), fuente.pedidas.map { it.z }.toSet())
            assertEquals(esperadas(8, 14).toLong(), teselasGuardadas())
            assertEquals(NivelSatelite.GENERAL, SateliteRegionArchivos.nivelInstalado(entorno.mapa, "es-xx"))
        }

    @Test
    fun `subir de general a detallado solo pide z15 y z16 y no repite teselas`() =
        runBlocking {
            ejecutor(FuenteFalsa()).ejecutar("es-xx", NivelSatelite.GENERAL)
            val fuente = FuenteFalsa()

            val resultado = ejecutor(fuente).ejecutar("es-xx", NivelSatelite.DETALLADO)

            assertEquals(ResultadoSateliteRegion.HECHO, resultado)
            assertEquals(setOf(15, 16), fuente.pedidas.map { it.z }.toSet())
            assertEquals(esperadas(15, 16), fuente.pedidas.size)
            assertEquals(NivelSatelite.DETALLADO, SateliteRegionArchivos.nivelInstalado(entorno.mapa, "es-xx"))
            assertEquals(esperadas(8, 16).toLong(), teselasGuardadas())
        }

    @Test
    fun `pedir un nivel menor del instalado no pide nada ni baja el nivel anotado`() =
        runBlocking {
            ejecutor(FuenteFalsa()).ejecutar("es-xx", NivelSatelite.DETALLADO)
            val fuente = FuenteFalsa()

            ejecutor(fuente).ejecutar("es-xx", NivelSatelite.GENERAL)

            assertTrue(fuente.pedidas.isEmpty())
            assertEquals(NivelSatelite.DETALLADO, SateliteRegionArchivos.nivelInstalado(entorno.mapa, "es-xx"))
        }

    @Test
    fun `una descarga a medias no cuenta como instalada y al repetirla se reanuda`() {
        val cortada = FuenteFalsa(fallan = { it.z == 12 })
        val primera = runCatching { runBlocking { ejecutor(cortada).ejecutar("es-xx", NivelSatelite.GENERAL) } }
        assertTrue("el corte de red se propaga para que el trabajo reintente", primera.isFailure)
        assertEquals(NivelSatelite.NINGUNO, SateliteRegionArchivos.nivelInstalado(entorno.mapa, "es-xx"))
        assertTrue(SateliteRegionArchivos.instalados(entorno.mapa).isEmpty())

        val fuente = FuenteFalsa()
        runBlocking { ejecutor(fuente).ejecutar("es-xx", NivelSatelite.GENERAL) }

        assertTrue("no repite lo ya bajado", fuente.pedidas.size < esperadas(8, 14))
        assertEquals(NivelSatelite.GENERAL, SateliteRegionArchivos.nivelInstalado(entorno.mapa, "es-xx"))
        assertEquals(esperadas(8, 14).toLong(), teselasGuardadas())
    }

    @Test
    fun `las teselas de mar no se guardan pero cuentan como resueltas`() =
        runBlocking {
            val fuente = FuenteFalsa(mar = { it.z <= 10 })

            ejecutor(fuente).ejecutar("es-xx", NivelSatelite.GENERAL)

            assertEquals(esperadas(11, 14).toLong(), teselasGuardadas())
            val segunda = FuenteFalsa()
            ejecutor(segunda).ejecutar("es-xx", NivelSatelite.GENERAL)
            assertTrue(segunda.pedidas.isEmpty())
        }

    @Test
    fun `al llegar al limite de espacio se para sin dar el nivel por completo`() =
        runBlocking {
            base.ajustesMapasDao().guardarAjustes(AjustesMapasEntity(soloWifi = true, limiteBytes = 1_000L))
            val fuente = FuenteFalsa()

            val resultado = ejecutor(fuente).ejecutar("es-xx", NivelSatelite.GENERAL)

            assertEquals(ResultadoSateliteRegion.LIMITE, resultado)
            assertTrue(fuente.pedidas.isEmpty())
            assertEquals(NivelSatelite.NINGUNO, SateliteRegionArchivos.nivelInstalado(entorno.mapa, "es-xx"))
        }

    @Test
    fun `lo que ocupa el resto de la carpeta cuenta contra el limite`() =
        runBlocking {
            File(entorno.mapa, "mapa-es-xx.pmtiles").writeBytes(ByteArray(50_000))
            base.ajustesMapasDao().guardarAjustes(AjustesMapasEntity(soloWifi = true, limiteBytes = 40_000L))

            val resultado = ejecutor(FuenteFalsa()).ejecutar("es-xx", NivelSatelite.GENERAL)

            assertEquals(ResultadoSateliteRegion.LIMITE, resultado)
        }

    @Test
    fun `una comunidad que ya no esta en el indice no descarga nada`() =
        runBlocking {
            val fuente = FuenteFalsa()

            assertEquals(ResultadoSateliteRegion.SIN_REGION, ejecutor(fuente).ejecutar("es-yy", NivelSatelite.GENERAL))
            assertTrue(fuente.pedidas.isEmpty())
            assertFalse(SateliteRegionArchivos.mbtiles(entorno.mapa, "es-yy").exists())
        }

    @Test
    fun `sin nivel no hay nada que bajar`() =
        runBlocking {
            val fuente = FuenteFalsa()

            assertEquals(ResultadoSateliteRegion.HECHO, ejecutor(fuente).ejecutar("es-xx", NivelSatelite.NINGUNO))
            assertTrue(fuente.pedidas.isEmpty())
        }
}
