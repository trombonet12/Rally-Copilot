package app.trombito.rallycopilot.data.rejilla

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.Polyline6
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.zip.GZIPOutputStream

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CargadorRejillaTest {
    @get:Rule val carpeta = TemporaryFolder()

    private val archivo get() = File(carpeta.root, "rejilla-mallorca.tsv.gz")
    private var escrituras = 1
    private val poly = Polyline6.codificar(listOf(PuntoGeo(39.6, 2.9), PuntoGeo(39.61, 2.91)))

    private fun escribir(cabecera: String = "#rejilla-mallorca v1") {
        GZIPOutputStream(archivo.outputStream()).bufferedWriter(Charsets.UTF_8).use { salida ->
            salida.write("$cabecera\n")
            salida.write("es.07.ma-10.c.001\tMa-10\tc\tTramo\t1.0\t2.0\t1500.0\tabc\t$poly\n")
            salida.write("linea rota\n")
        }
        // Que dos escrituras seguidas no coincidan en fecha y tamaño.
        archivo.setLastModified(archivo.lastModified() + escrituras++ * 5_000)
    }

    @Test
    fun `lee las celdas, salta las rotas y comparte la lectura`() =
        runTest(UnconfinedTestDispatcher()) {
            escribir()
            val cargador = CargadorRejilla(archivo, UnconfinedTestDispatcher())

            val primera = checkNotNull(cargador.datos())
            val segunda = checkNotNull(cargador.datos())

            assertEquals(listOf("es.07.ma-10.c.001"), primera.celdas.map { it.id })
            assertEquals(1, cargador.lecturas)
            assertEquals(primera, segunda)
        }

    @Test
    fun `sin archivo no hay rejilla y no se lee nada`() =
        runTest(UnconfinedTestDispatcher()) {
            val cargador = CargadorRejilla(archivo, UnconfinedTestDispatcher())
            assertNull(cargador.datos())
            assertEquals(0, cargador.lecturas)
        }

    @Test
    fun `un archivo ilegible o de otra version se trata como ausente y se relee al cambiar`() =
        runTest(UnconfinedTestDispatcher()) {
            val cargador = CargadorRejilla(archivo, UnconfinedTestDispatcher())

            archivo.writeText("esto no es gzip")
            assertNull(cargador.datos())
            assertNull(cargador.datos())
            assertEquals(1, cargador.lecturas)

            escribir(cabecera = "#rejilla-mallorca v9")
            assertNull(cargador.datos())
            assertEquals(2, cargador.lecturas)

            escribir()
            assertNotNull(cargador.datos())
            assertEquals(3, cargador.lecturas)
        }
}
