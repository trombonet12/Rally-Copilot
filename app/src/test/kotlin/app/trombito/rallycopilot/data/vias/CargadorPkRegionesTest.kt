package app.trombito.rallycopilot.data.vias

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.region.Region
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

/** [CargadorPk.indiceDe]: los hitos de cada región, de su propio archivo, juntos para una ruta que las cruza. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CargadorPkRegionesTest {
    @get:Rule val carpeta = TemporaryFolder()

    private var escrituras = 1
    private val ib = Region("es-ib", "Illes Balears", Rectangulo(oeste = 1.1, sur = 38.6, este = 4.4, norte = 40.1))
    private val an = Region("es-an", "Andalucía", Rectangulo(oeste = -7.6, sur = 36.0, este = -1.6, norte = 38.7))
    private val palma = PuntoGeo(39.7, 2.7)
    private val sevilla = PuntoGeo(37.4, -5.99)

    private fun archivo(region: Region) = File(carpeta.root, "pk-${region.id}.tsv")

    private fun escribir(
        region: Region,
        vararg lineas: String,
    ) {
        val f = archivo(region)
        f.writeText((listOf("#pk v1") + lineas).joinToString("\n") + "\n")
        f.setLastModified(f.lastModified() + escrituras++ * 5_000)
    }

    private fun cargador() = CargadorPk({ archivo(ib) }, ::archivo, UnconfinedTestDispatcher())

    @Test
    fun `junta los hitos de las regiones pedidas y cada archivo se lee una vez`() =
        runTest(UnconfinedTestDispatcher()) {
            escribir(ib, "Ma-10\t23\t39.7001\t2.7")
            escribir(an, "A-92\t10\t37.4001\t-5.99")
            val c = cargador()

            val indice = checkNotNull(c.indiceDe(listOf(ib, an)))

            assertEquals(2, indice.tamano)
            assertEquals(23.0, checkNotNull(indice.buscar("Ma-10", palma)).km, 1e-9)
            assertEquals(10.0, checkNotNull(indice.buscar("A-92", sevilla)).km, 1e-9)
            assertSame(indice, c.indiceDe(listOf(ib, an)))
            assertEquals(2, c.lecturas)
        }

    @Test
    fun `una sola region distinta de la activa usa su archivo`() =
        runTest(UnconfinedTestDispatcher()) {
            escribir(ib, "Ma-10\t23\t39.7001\t2.7")
            escribir(an, "A-92\t10\t37.4001\t-5.99")

            val indice = checkNotNull(cargador().indiceDe(listOf(an)))

            assertEquals(1, indice.tamano)
            assertNull(indice.buscar("Ma-10", palma))
        }

    @Test
    fun `si cambia el archivo de una region solo se relee ese`() =
        runTest(UnconfinedTestDispatcher()) {
            escribir(ib, "Ma-10\t23\t39.7001\t2.7")
            escribir(an, "A-92\t10\t37.4001\t-5.99")
            val c = cargador()
            c.indiceDe(listOf(ib, an))

            escribir(an, "A-92\t10\t37.4001\t-5.99", "A-92\t11\t37.401\t-5.99")
            val indice = checkNotNull(c.indiceDe(listOf(ib, an)))

            assertEquals(3, indice.tamano)
            assertEquals(3, c.lecturas)
        }

    @Test
    fun `sin regiones da el de la region activa y sin archivos no hay indice`() =
        runTest(UnconfinedTestDispatcher()) {
            assertNull(cargador().indiceDe(listOf(an)))
            escribir(ib, "Ma-10\t23\t39.7001\t2.7")

            assertNotNull(cargador().indiceDe(emptyList()))
        }
}
