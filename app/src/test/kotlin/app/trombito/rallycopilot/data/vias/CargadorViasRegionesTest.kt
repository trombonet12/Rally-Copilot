package app.trombito.rallycopilot.data.vias

import app.trombito.rallycopilot.data.datosmapa.EsperaDatosSembrados
import app.trombito.rallycopilot.motor.alertas.CajaGeo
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

/** [CargadorVias] con varias regiones instaladas: un archivo por región y solo se abren los que tocan la zona. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CargadorViasRegionesTest {
    @get:Rule val carpeta = TemporaryFolder()

    private var escrituras = 1
    private var ahora = 0L

    private val baleares get() = File(carpeta.root, "vias-es-ib.tsv.gz")
    private val andalucia get() = File(carpeta.root, "vias-es-an.tsv.gz")
    private val cajaBaleares = CajaGeo(latMin = 38.6, lonMin = 1.1, latMax = 40.1, lonMax = 4.4)
    private val cajaAndalucia = CajaGeo(latMin = 36.0, lonMin = -7.6, latMax = 38.7, lonMax = -1.6)

    private val palma = PuntoGeo(39.5502, 2.653)
    private val sevilla = PuntoGeo(37.4002, -5.99)

    private fun linea(
        id: Int,
        lat: Double,
        lon: Double,
    ): String {
        val puntos = (0 until 5).joinToString(";") { "${micro(lat)},${micro(lon + it * 0.002)}" }
        return "$id\tsecondary\t50\t\t\tno\tX-$id\tVia $id\t$puntos"
    }

    private fun micro(grados: Double) = Math.round(grados * 1_000_000.0)

    private fun escribir(
        archivo: File,
        vararg lineas: String,
    ) {
        GZIPOutputStream(archivo.outputStream()).bufferedWriter(Charsets.UTF_8).use { salida ->
            salida.write("#vias-es-ib v1\n")
            lineas.forEach { salida.write(it + "\n") }
        }
        archivo.setLastModified(archivo.lastModified() + escrituras++ * 5_000)
    }

    private fun dosRegiones() {
        escribir(baleares, linea(1, 39.55, 2.65), linea(2, 39.75, 2.65))
        escribir(andalucia, linea(100, 37.40, -5.99), linea(101, 37.60, -5.99))
    }

    private fun cargador(vararg regiones: Pair<File, CajaGeo?>) =
        CargadorVias(
            { regiones.map { (archivo, caja) -> ViasDeRegion(archivo, caja) } },
            UnconfinedTestDispatcher(),
            EsperaDatosSembrados.Ninguna,
            { ahora },
        )

    private fun ambas() = cargador(baleares to cajaBaleares, andalucia to cajaAndalucia)

    @Test
    fun `cerca de un punto solo se abre el archivo de la region que lo contiene`() =
        runTest(UnconfinedTestDispatcher()) {
            dosRegiones()
            val c = ambas()

            val datos = checkNotNull(c.datosCerca(palma, 300.0))

            assertEquals(listOf(1L), datos.vias.map { it.id })
            assertEquals(1, c.lecturasDeLotes)
        }

    @Test
    fun `una ruta entre dos regiones junta las vias de las dos en el orden de las regiones`() =
        runTest(UnconfinedTestDispatcher()) {
            dosRegiones()
            val c = ambas()

            val datos = checkNotNull(c.datosRuta(listOf(sevilla, palma), 300.0))

            assertEquals(listOf(1L, 100L), datos.vias.map { it.id })
            assertEquals(2, c.lecturasDeLotes)
            // Repetir la misma ruta sale de la caché y devuelve el mismo conjunto.
            assertSame(datos, c.datosRuta(listOf(sevilla, palma), 300.0))
            assertEquals(2, c.lecturasDeLotes)
        }

    @Test
    fun `datos junta todas las regiones instaladas`() =
        runTest(UnconfinedTestDispatcher()) {
            dosRegiones()
            val c = ambas()

            val datos = checkNotNull(c.datos())

            assertEquals(listOf(1L, 2L, 100L, 101L), datos.vias.map { it.id })
            assertEquals(2, c.lecturas)
        }

    @Test
    fun `si cambia el archivo de una region solo se releen sus lotes`() =
        runTest(UnconfinedTestDispatcher()) {
            dosRegiones()
            val c = ambas()
            checkNotNull(c.datosRuta(listOf(sevilla, palma), 300.0))
            assertEquals(2, c.lecturasDeLotes)

            escribir(andalucia, linea(100, 37.40, -5.99), linea(101, 37.60, -5.99), linea(102, 37.4003, -5.99))
            val datos = checkNotNull(c.datosRuta(listOf(sevilla, palma), 300.0))

            assertEquals(listOf(1L, 100L, 102L), datos.vias.map { it.id })
            assertEquals(3, c.lecturasDeLotes)
        }

    @Test
    fun `sin archivos no hay datos y con archivos que no tocan hay un conjunto vacio`() =
        runTest(UnconfinedTestDispatcher()) {
            assertNull(ambas().datosCerca(palma, 300.0))

            dosRegiones()
            val lejos = checkNotNull(ambas().datosCerca(PuntoGeo(43.0, -2.0), 500.0))

            assertTrue(lejos.vias.isEmpty())
        }

    @Test
    fun `variasRegiones mira los archivos de vez en cuando`() =
        runTest(UnconfinedTestDispatcher()) {
            escribir(baleares, linea(1, 39.55, 2.65))
            val c = ambas()
            assertFalse(c.variasRegiones())

            escribir(andalucia, linea(100, 37.40, -5.99))
            ahora += 1_000
            assertFalse("todavía no toca volver a mirar", c.variasRegiones())

            ahora += 5_000
            assertTrue(c.variasRegiones())
        }

    @Test
    fun `con varias regiones el seguimiento carga solo lo cercano y lo reutiliza mientras no se aleje`() =
        runTest(UnconfinedTestDispatcher()) {
            dosRegiones()
            val c = ambas()

            val primero = checkNotNull(c.datosParaSeguir(palma))
            assertEquals(1, c.lecturasDeLotes)
            assertTrue("no carga toda la región", primero.vias.none { it.id == 2L })

            // 500 m al norte: sigue dentro de lo cargado, ni consulta ni cambia el conjunto.
            assertSame(primero, c.datosParaSeguir(PuntoGeo(palma.lat + 0.0045, palma.lon)))
            assertEquals(1, c.lecturasDeLotes)

            // En Andalucía se abre el otro archivo.
            val otro = checkNotNull(c.datosParaSeguir(sevilla))
            assertEquals(listOf(100L), otro.vias.map { it.id })
            assertEquals(2, c.lecturasDeLotes)
        }

    @Test
    fun `con una sola region el seguimiento usa todas las vias como siempre`() =
        runTest(UnconfinedTestDispatcher()) {
            dosRegiones()
            val c = cargador(baleares to null)

            val datos = checkNotNull(c.datosParaSeguir(palma))

            assertEquals(listOf(1L, 2L), datos.vias.map { it.id })
            assertEquals(1, c.lecturas)
            assertEquals(0, c.lecturasDeLotes)
            assertNotNull(c.enMemoria())
            assertSame(datos, c.datosParaRuta(listOf(palma), 200.0))
        }

    @Test
    fun `datosParaRuta con varias regiones carga solo las de la ruta`() =
        runTest(UnconfinedTestDispatcher()) {
            dosRegiones()
            val c = ambas()
            assertTrue(c.variasRegiones())

            val datos = checkNotNull(c.datosParaRuta(listOf(palma, PuntoGeo(39.5503, 2.66)), 200.0))

            assertEquals(listOf(1L), datos.vias.map { it.id })
            assertEquals(0, c.lecturas)
        }

    @Test
    fun `una consulta con radio menor no borra la zona de seguir la via`() =
        runTest(UnconfinedTestDispatcher()) {
            dosRegiones()
            val c = ambas()
            // A ~2 km del borde del lote: 4 km toca dos lotes y 1,5 km solo uno.
            val cercaDelBorde = PuntoGeo(39.5802, 2.653)

            val siguiendo = checkNotNull(c.datosParaSeguir(cercaDelBorde))
            c.datosCerca(cercaDelBorde, 1_500.0)

            assertSame(siguiendo, c.datosParaSeguir(cercaDelBorde))
        }
}
