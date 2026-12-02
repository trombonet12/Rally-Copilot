package app.trombito.rallycopilot.data.vias

import app.trombito.rallycopilot.data.datosmapa.EsperaDatosSembrados
import app.trombito.rallycopilot.data.region.RegionActiva
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.zip.GZIPOutputStream

/** Carga por lotes de [CargadorVias]: con Mallorca el resultado es el mismo que cargarlo todo. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CargadorViasLotesTest {
    @get:Rule val carpeta = TemporaryFolder()

    private var escrituras = 1

    /** Una vía recta de [n] puntos desde (lat, lon) hacia el este (0,002° por punto). */
    private fun linea(
        id: Int,
        lat: Double,
        lon: Double,
        n: Int = 5,
        ref: String = "Ma-$id",
    ): String {
        val puntos = (0 until n).joinToString(";") { "${micro(lat)},${micro(lon + it * 0.002)}" }
        return "$id\tsecondary\t50\t\t\tno\t$ref\tVia $id\t$puntos"
    }

    private fun micro(grados: Double) = Math.round(grados * 1_000_000.0)

    private fun escribir(
        archivo: File,
        cabecera: String = "#vias-mallorca v1",
        lineas: List<String>,
    ) {
        GZIPOutputStream(archivo.outputStream()).bufferedWriter(Charsets.UTF_8).use { salida ->
            salida.write("$cabecera\n")
            lineas.forEach { salida.write(it + "\n") }
        }
        archivo.setLastModified(archivo.lastModified() + escrituras++ * 5_000)
    }

    /**
     * Mallorca en miniatura: vías en cuatro lotes distintos (lat 39,55 / 39,75 y lon 2,65 / 3,05) más una larga que
     * cruza varios lotes y otra que cruza el borde de lote de la longitud 3,0.
     */
    private val mallorca =
        listOf(
            linea(1, 39.55, 2.65),
            linea(2, 39.5505, 2.652),
            linea(3, 39.75, 2.65),
            linea(4, 39.55, 3.05),
            linea(5, 39.75, 3.05),
            linea(6, 39.62, 2.60, n = 120), // cruza varios lotes en longitud
            linea(7, 39.6999, 2.99, n = 30), // cruza el borde de lote en longitud 3,0
        )

    private val archivo get() = File(carpeta.root, "vias-mallorca.tsv.gz")

    private fun cargador(origen: File = archivo) = CargadorVias(origen, UnconfinedTestDispatcher())

    private val todosLosPuntos
        get() =
            mallorca.flatMap { l ->
                l.substringAfterLast('\t').split(';').map {
                    val (lat, lon) = it.split(',')
                    PuntoGeo(lat.toLong() / 1e6, lon.toLong() / 1e6)
                }
            }

    @Test
    fun `los lotes que cubren todo dan las mismas vias en el mismo orden que cargar todo`() =
        runTest(UnconfinedTestDispatcher()) {
            escribir(archivo, lineas = mallorca)
            val c = cargador()

            val todo = checkNotNull(c.datos())
            val porLotes = checkNotNull(c.datosRuta(todosLosPuntos, 50.0))

            assertEquals(todo.vias.map { it.id }, porLotes.vias.map { it.id })
            assertEquals(todo.vias, porLotes.vias)
            assertEquals(todo.indice.latReferencia, porLotes.indice.latReferencia, 0.0)
        }

    @Test
    fun `el indice por lotes responde igual que el de todo en Mallorca`() =
        runTest(UnconfinedTestDispatcher()) {
            escribir(archivo, lineas = mallorca)
            val c = cargador()
            val todo = checkNotNull(c.datos())
            val porLotes = checkNotNull(c.datosRuta(todosLosPuntos, 50.0))

            for (p in todosLosPuntos.filterIndexed { i, _ -> i % 7 == 0 }) {
                val cerca = PuntoGeo(p.lat + 0.00005, p.lon + 0.00005)
                for (rumbo in listOf(null, 90.0, 270.0)) {
                    val a = todo.indice.cercana(cerca, rumbo)
                    val b = porLotes.indice.cercana(cerca, rumbo)
                    assertEquals(a?.via?.id, b?.via?.id)
                    assertEquals(a?.distanciaMetros ?: -1.0, b?.distanciaMetros ?: -1.0, 0.0)
                    assertEquals(a?.adelante, b?.adelante)
                    assertEquals(a?.posicionEnViaM ?: -1.0, b?.posicionEnViaM ?: -1.0, 0.0)
                }
            }
        }

    @Test
    fun `cerca de un punto solo se cargan las vias de su lote y de los vecinos`() =
        runTest(UnconfinedTestDispatcher()) {
            escribir(archivo, lineas = mallorca)
            val c = cargador()

            val cerca = checkNotNull(c.datosCerca(PuntoGeo(39.5502, 2.653), 300.0))
            val ids = cerca.vias.map { it.id }

            assertTrue(1L in ids && 2L in ids)
            assertFalse("la de otro lote no entra", 3L in ids || 4L in ids || 5L in ids)
            assertEquals(ids.sorted(), ids) // en el orden del archivo
            assertEquals(1, c.lecturasDeLotes)
            // Y la consulta cercana funciona con el subconjunto.
            assertEquals(
                1L,
                cerca.indice
                    .cercana(PuntoGeo(39.55001, 2.653), null)
                    ?.via
                    ?.id,
            )
            assertNull(cerca.indice.cercana(PuntoGeo(39.75, 2.65), null))
        }

    @Test
    fun `una via que cruza lotes aparece una sola vez`() =
        runTest(UnconfinedTestDispatcher()) {
            escribir(archivo, lineas = mallorca)
            val c = cargador()

            val datos = checkNotNull(c.datosRuta(listOf(PuntoGeo(39.62, 2.60), PuntoGeo(39.62, 2.80)), 100.0))

            assertEquals(1, datos.vias.count { it.id == 6L })
        }

    @Test
    fun `la cache evita releer y un lote nuevo lee solo lo que falta`() =
        runTest(UnconfinedTestDispatcher()) {
            escribir(archivo, lineas = mallorca)
            val c = cargador()
            val sur = PuntoGeo(39.5502, 2.653)
            val norte = PuntoGeo(39.7502, 2.653)

            val primero = checkNotNull(c.datosCerca(sur, 300.0))
            assertSame(primero, c.datosCerca(sur, 300.0))
            assertEquals(1, c.lecturasDeLotes)

            checkNotNull(c.datosCerca(norte, 300.0))
            assertEquals(2, c.lecturasDeLotes)

            // Volver al primero sale de la caché: ni lee ni cambia el resultado.
            assertEquals(primero.vias, checkNotNull(c.datosCerca(sur, 300.0)).vias)
            assertEquals(2, c.lecturasDeLotes)
        }

    @Test
    fun `si el archivo cambia los lotes se releen`() =
        runTest(UnconfinedTestDispatcher()) {
            escribir(archivo, lineas = mallorca)
            val c = cargador()
            val sur = PuntoGeo(39.5502, 2.653)
            assertEquals(2, checkNotNull(c.datosCerca(sur, 300.0)).vias.size)

            escribir(archivo, lineas = mallorca + linea(8, 39.5503, 2.654))

            assertEquals(3, checkNotNull(c.datosCerca(sur, 300.0)).vias.size)
            assertEquals(2, c.lecturasDeLotes)
        }

    @Test
    fun `sin archivo o con archivo roto no hay datos y no revienta`() =
        runTest(UnconfinedTestDispatcher()) {
            val c = cargador()
            assertNull(c.datosCerca(PuntoGeo(39.55, 2.65), 300.0))
            assertNull(c.datosRuta(listOf(PuntoGeo(39.55, 2.65)), 300.0))

            archivo.writeText("esto no es gzip")
            assertNull(c.datosCerca(PuntoGeo(39.55, 2.65), 300.0))

            escribir(archivo, cabecera = "#otra cosa v9", lineas = mallorca)
            assertNull(c.datosCerca(PuntoGeo(39.55, 2.65), 300.0))
        }

    @Test
    fun `una ruta lejos de todo da un conjunto vacio no nulo`() =
        runTest(UnconfinedTestDispatcher()) {
            escribir(archivo, lineas = mallorca)
            val datos = checkNotNull(cargador().datosCerca(PuntoGeo(43.0, -2.0), 500.0))
            assertTrue(datos.vias.isEmpty())
        }

    @Test
    fun `lee el archivo con nombre de region y cabecera de region`() =
        runTest(UnconfinedTestDispatcher()) {
            val nuevo = File(carpeta.root, "vias-es-ib.tsv.gz")
            escribir(nuevo, cabecera = "#vias-es-ib v1", lineas = mallorca)
            val c = CargadorVias(RegionActiva(carpeta.root), UnconfinedTestDispatcher(), EsperaNinguna)

            assertEquals(mallorca.size, checkNotNull(c.datos()).vias.size)
            assertNotNull(c.datosCerca(PuntoGeo(39.5502, 2.653), 300.0))
        }

    @Test
    fun `con datos de Mallorca ya descargados la migracion es silenciosa`() =
        runTest(UnconfinedTestDispatcher()) {
            escribir(archivo, lineas = mallorca) // vias-mallorca.tsv.gz con su cabecera de siempre
            val c = CargadorVias(RegionActiva(carpeta.root), UnconfinedTestDispatcher(), EsperaNinguna)

            val datos = checkNotNull(c.datos())

            assertEquals(mallorca.size, datos.vias.size)
            assertEquals(1, c.lecturas)
            assertEquals(
                1L,
                datos.indice
                    .cercana(PuntoGeo(39.55001, 2.653), null)
                    ?.via
                    ?.id,
            )
        }

    private companion object {
        val EsperaNinguna = EsperaDatosSembrados.Ninguna
    }
}
