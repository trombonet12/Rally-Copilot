package app.trombito.rallycopilot.data.tramos

import app.trombito.rallycopilot.data.datosmapa.EsperaDatosSembrados
import app.trombito.rallycopilot.data.region.ManifestRegiones
import app.trombito.rallycopilot.data.region.RegionActiva
import app.trombito.rallycopilot.data.region.RegionRegistrada
import app.trombito.rallycopilot.data.region.RegistroRegiones
import app.trombito.rallycopilot.data.vias.CargadorPk
import app.trombito.rallycopilot.data.vias.CargadorVias
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.zip.GZIPOutputStream

/** Los índices de una ruta con varias regiones instaladas: solo sus vías, sus hitos y la capital de su región. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class FuenteIndicesViasRegionesTest {
    @get:Rule val carpeta = TemporaryFolder()

    private val mapa get() = carpeta.root
    private val palma = PuntoGeo(39.5502, 2.653)
    private val sevilla = PuntoGeo(37.4002, -5.99)

    private fun micro(grados: Double) = Math.round(grados * 1_000_000.0)

    private fun escribirVias(
        region: String,
        id: Int,
        lat: Double,
        lon: Double,
    ) {
        val puntos = (0 until 5).joinToString(";") { "${micro(lat)},${micro(lon + it * 0.002)}" }
        GZIPOutputStream(File(mapa, "vias-$region.tsv.gz").outputStream()).bufferedWriter().use {
            it.write("#vias-$region v1\n$id\tsecondary\t50\t\t\tno\tX-$id\tVia $id\t$puntos\n")
        }
    }

    private fun instalar(vararg ids: String) {
        File(mapa, ManifestRegiones.NOMBRE).writeText(
            """{"v":1,"regiones":[
            {"id":"es-ib","nombre":"Illes Balears","bbox":[1.1,38.6,4.4,40.1]},
            {"id":"es-an","nombre":"Andalucía","bbox":[-7.6,36.0,-1.6,38.7]}]}""",
        )
        RegistroRegiones(File(mapa, RegistroRegiones.NOMBRE))
            .guardar(ids.associateWith { RegionRegistrada(emptyList(), 1L) })
    }

    private fun fuente(): FuenteIndicesViasOsm {
        val activa = RegionActiva(mapa)
        val vias = CargadorVias(activa, UnconfinedTestDispatcher(), EsperaDatosSembrados.Ninguna)
        val pk = CargadorPk(activa, UnconfinedTestDispatcher(), EsperaDatosSembrados.Ninguna)
        return FuenteIndicesViasOsm(vias, pk, activa)
    }

    private fun dosRegiones() {
        escribirVias("es-ib", 1, 39.55, 2.65)
        escribirVias("es-an", 100, 37.40, -5.99)
        File(mapa, "pk-es-ib.tsv").writeText("#pk v1\nMa-10\t23\t39.5501\t2.65\n")
        File(mapa, "pk-es-an.tsv").writeText("#pk v1\nA-92\t10\t37.4001\t-5.99\n")
        instalar("es-ib", "es-an")
    }

    @Test
    fun `una ruta de otra region que la activa usa sus vias, sus hitos y su capital`() =
        runTest(UnconfinedTestDispatcher()) {
            dosRegiones()

            val indices = checkNotNull(fuente().indicesParaRuta(listOf(sevilla)))

            assertEquals(listOf(100L), indices.vias.vias.map { it.id })
            assertEquals(1, checkNotNull(indices.pk).tamano)
            assertNotNull(checkNotNull(indices.pk).buscar("A-92", sevilla))
            assertEquals(PuntoGeo(37.3891, -5.9845), indices.origenPk)
        }

    @Test
    fun `una ruta que cruza dos regiones junta las dos y toma la capital de la primera`() =
        runTest(UnconfinedTestDispatcher()) {
            dosRegiones()

            val indices = checkNotNull(fuente().indicesParaRuta(listOf(palma, sevilla)))

            assertEquals(
                setOf(1L, 100L),
                indices.vias.vias
                    .map { it.id }
                    .toSet(),
            )
            assertEquals(2, checkNotNull(indices.pk).tamano)
            assertEquals(PuntoGeo(39.5696, 2.6502), indices.origenPk)
        }

    @Test
    fun `repetir la misma ruta devuelve los mismos indices y sus ejes`() =
        runTest(UnconfinedTestDispatcher()) {
            dosRegiones()
            val fuente = fuente()

            val primero = checkNotNull(fuente.indicesParaRuta(listOf(sevilla)))
            val segundo = checkNotNull(fuente.indicesParaRuta(listOf(sevilla)))

            assertSame(primero, segundo)
        }

    @Test
    fun `con una sola region se comporta como siempre y carga todas sus vias`() =
        runTest(UnconfinedTestDispatcher()) {
            escribirVias("es-ib", 1, 39.55, 2.65)
            instalar("es-ib")
            val fuente = fuente()

            val porRuta = checkNotNull(fuente.indicesParaRuta(listOf(sevilla)))

            assertEquals(listOf(1L), porRuta.vias.vias.map { it.id })
            assertSame(fuente.indices(), porRuta)
            assertNull(porRuta.pk)
        }
}
