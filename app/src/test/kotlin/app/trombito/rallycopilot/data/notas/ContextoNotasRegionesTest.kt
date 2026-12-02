package app.trombito.rallycopilot.data.notas

import app.trombito.rallycopilot.data.datosmapa.EsperaDatosSembrados
import app.trombito.rallycopilot.data.vias.CargadorVias
import app.trombito.rallycopilot.data.vias.ViasDeRegion
import app.trombito.rallycopilot.motor.alertas.CajaGeo
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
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

/** [ContextoNotasRepositorio] con varias regiones: solo las vías y los `vias-notas` de la zona pedida. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ContextoNotasRegionesTest {
    @get:Rule val carpeta = TemporaryFolder()

    private var escrituras = 1
    private val viasIb get() = File(carpeta.root, "vias-es-ib.tsv.gz")
    private val viasAn get() = File(carpeta.root, "vias-es-an.tsv.gz")
    private val notasIb get() = File(carpeta.root, "vias-notas-es-ib.tsv.gz")
    private val notasAn get() = File(carpeta.root, "vias-notas-es-an.tsv.gz")
    private val cajaIb = CajaGeo(latMin = 38.6, lonMin = 1.1, latMax = 40.1, lonMax = 4.4)
    private val cajaAn = CajaGeo(latMin = 36.0, lonMin = -7.6, latMax = 38.7, lonMax = -1.6)
    private val palma = PuntoGeo(39.5502, 2.653)
    private val sevilla = PuntoGeo(37.4002, -5.99)

    private fun micro(grados: Double) = Math.round(grados * 1_000_000.0)

    private fun via(
        id: Int,
        lat: Double,
        lon: Double,
    ): String {
        val puntos = (0 until 5).joinToString(";") { "${micro(lat)},${micro(lon + it * 0.002)}" }
        return "$id\tsecondary\t50\t\t\tno\tX-$id\tVia $id\t$puntos"
    }

    private fun escribir(
        archivo: File,
        cabecera: String,
        vararg lineas: String,
    ) {
        GZIPOutputStream(archivo.outputStream()).bufferedWriter(Charsets.UTF_8).use { salida ->
            salida.write(cabecera + "\n")
            lineas.forEach { salida.write(it + "\n") }
        }
        archivo.setLastModified(archivo.lastModified() + escrituras++ * 5_000)
    }

    private fun datos() {
        escribir(viasIb, "#vias-es-ib v1", via(1, 39.55, 2.65))
        escribir(viasAn, "#vias-es-an v1", via(100, 37.40, -5.99))
        escribir(notasIb, "#vias-notas v1", "N\t39550000,2650000\tstop")
        escribir(notasAn, "#vias-notas v1", "N\t37400000,-5990000\tstop", "N\t37400500,-5990000\tsemaforo")
    }

    private fun repositorio(): ContextoNotasRepositorio {
        val regiones = listOf(ViasDeRegion(viasIb, cajaIb), ViasDeRegion(viasAn, cajaAn))
        val vias = CargadorVias({ regiones }, UnconfinedTestDispatcher(), EsperaDatosSembrados.Ninguna, { 0L })
        val notas = listOf(ViasDeRegion(notasIb, cajaIb), ViasDeRegion(notasAn, cajaAn))
        return ContextoNotasRepositorio(vias, { notas }, UnconfinedTestDispatcher())
    }

    private fun ContextoNotas.nodos() = checkNotNull(contextoVias).datosNotas.nodos.size

    @Test
    fun `con dos regiones instaladas se avisa de que hay varias`() =
        runTest(UnconfinedTestDispatcher()) {
            datos()
            assertTrue(repositorio().variasRegiones())
        }

    @Test
    fun `una ruta dentro de una region carga solo sus vias y sus notas`() =
        runTest(UnconfinedTestDispatcher()) {
            datos()

            val contexto = checkNotNull(repositorio().contextoParaRuta(listOf(sevilla)))

            assertEquals(listOf(100L), contexto.indice.vias.map { it.id })
            assertEquals(2, contexto.nodos())
            assertNull(contexto.centro)
        }

    @Test
    fun `una ruta entre dos regiones junta las vias y las notas de las dos`() =
        runTest(UnconfinedTestDispatcher()) {
            datos()

            val contexto = checkNotNull(repositorio().contextoParaRuta(listOf(sevilla, palma)))

            assertEquals(
                setOf(1L, 100L),
                contexto.indice.vias
                    .map { it.id }
                    .toSet(),
            )
            assertEquals(3, contexto.nodos())
        }

    @Test
    fun `cerca de un punto da el centro y el radio, y repetirlo reutiliza lo cargado`() =
        runTest(UnconfinedTestDispatcher()) {
            datos()
            val repo = repositorio()
            val desplazado = PuntoGeo(palma.lat + 0.0001, palma.lon)

            val primero = checkNotNull(repo.contextoCerca(palma))
            val otro = checkNotNull(repo.contextoCerca(desplazado))

            assertEquals(palma, primero.centro)
            assertEquals(CargadorVias.RADIO_SEGUIR_M, primero.radioM, 0.0)
            assertEquals(desplazado, otro.centro)
            assertSame(primero.indice, otro.indice)
            assertEquals(listOf(1L), primero.indice.vias.map { it.id })
            assertEquals(1, primero.nodos())
        }

    @Test
    fun `contexto sigue dando todas las regiones`() =
        runTest(UnconfinedTestDispatcher()) {
            datos()

            val contexto = checkNotNull(repositorio().contexto())

            assertEquals(
                setOf(1L, 100L),
                contexto.indice.vias
                    .map { it.id }
                    .toSet(),
            )
            assertEquals(3, contexto.nodos())
        }

    @Test
    fun `con una sola region la ruta y la zona dan lo mismo que contexto`() =
        runTest(UnconfinedTestDispatcher()) {
            escribir(viasIb, "#vias-es-ib v1", via(1, 39.55, 2.65))
            val vias =
                CargadorVias(
                    { listOf(ViasDeRegion(viasIb, null)) },
                    UnconfinedTestDispatcher(),
                    EsperaDatosSembrados.Ninguna,
                    { 0L },
                )
            val repo = ContextoNotasRepositorio(vias, notasIb, UnconfinedTestDispatcher())

            val todo = checkNotNull(repo.contexto())

            assertSame(todo, repo.contextoParaRuta(listOf(sevilla)))
            assertSame(todo, repo.contextoCerca(sevilla))
            assertNotNull(todo.indice)
        }
}
