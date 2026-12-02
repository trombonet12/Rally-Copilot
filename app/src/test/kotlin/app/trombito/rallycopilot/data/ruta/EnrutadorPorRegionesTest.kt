package app.trombito.rallycopilot.data.ruta

import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.ruta.ResultadoRuta
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.region.Region
import app.trombito.rallycopilot.motor.ruta.Polyline6
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class EnrutadorPorRegionesTest {
    @get:Rule val carpeta = TemporaryFolder()

    private val palma = PuntoGeo(39.5696, 2.6502)
    private val soller = PuntoGeo(39.7667, 2.7150)
    private val barcelona = PuntoGeo(41.3874, 2.1686)
    private val girona = PuntoGeo(41.9794, 2.8214)
    private val madrid = PuntoGeo(40.4168, -3.7038)

    private val baleares =
        Region("es-ib", "Illes Balears", Rectangulo(oeste = 1.1, sur = 38.6, este = 4.4, norte = 40.2))
    private val cataluna =
        Region("es-ct", "Cataluña", Rectangulo(oeste = 0.1, sur = 40.5, este = 3.4, norte = 42.9))

    private class MotorFalso(
        val respuesta: String,
    ) : MotorRutas {
        var cerrado = false
        var peticiones = 0

        override fun rutaJson(peticion: String): String {
            peticiones++
            return respuesta
        }

        override fun close() {
            cerrado = true
        }
    }

    private class FabricaFalsa(
        val respuesta: String,
    ) : FabricaMotorRutas {
        val motores = LinkedHashMap<String, MotorFalso>()

        override fun crear(tar: File): MotorRutas = MotorFalso(respuesta).also { motores[tar.name] = it }
    }

    private fun json(
        a: PuntoGeo,
        b: PuntoGeo,
    ): String {
        val medio = PuntoGeo((a.lat + b.lat) / 2, (a.lon + b.lon) / 2)
        val shape = Polyline6.codificar(listOf(a, medio, b))
        return """{"trip":{"units":"kilometers","legs":[{"shape":"$shape","maneuvers":[
            {"type":1,"instruction":"Sal","street_names":["X"],"length":10.0,"time":600.0,
             "begin_shape_index":0,"end_shape_index":1},
            {"type":4,"instruction":"Llegas","length":0.0,"time":0.0,
             "begin_shape_index":2,"end_shape_index":2}]}]}}"""
    }

    private fun tar(nombre: String): File = carpeta.newFile(nombre).also { it.writeText("x") }

    private fun enrutador(
        fabrica: FabricaFalsa,
        vararg instaladas: TarRegional,
    ) = EnrutadorPorRegiones(
        { instaladas.toList() },
        { tar -> EnrutadorValhalla(tar, fabrica, UnconfinedTestDispatcher(), System::nanoTime) },
    )

    @Test
    fun `una sola region va siempre a su tar aunque el punto caiga fuera del recuadro`() =
        runTest {
            val fabrica = FabricaFalsa(json(palma, soller))
            val e = enrutador(fabrica, TarRegional(baleares, tar("valhalla-es-ib.tar")))

            val r = e.ruta(palma, madrid, PerfilRuta.MAS_RAPIDA)

            assertTrue("$r", r is ResultadoRuta.Ok)
            assertEquals(listOf("valhalla-es-ib.tar"), fabrica.motores.keys.toList())
        }

    @Test
    fun `con dos regiones elige la que contiene origen y destino y suelta la anterior al cambiar`() =
        runTest {
            val fabrica = FabricaFalsa(json(palma, soller))
            val e =
                enrutador(
                    fabrica,
                    TarRegional(baleares, tar("valhalla-es-ib.tar")),
                    TarRegional(cataluna, tar("valhalla-es-ct.tar")),
                )

            assertTrue(e.ruta(palma, soller, PerfilRuta.MAS_RAPIDA) is ResultadoRuta.Ok)
            assertEquals(listOf("valhalla-es-ib.tar"), fabrica.motores.keys.toList())

            assertTrue(e.ruta(barcelona, girona, PerfilRuta.MAS_RAPIDA) is ResultadoRuta.Ok)

            assertEquals(listOf("valhalla-es-ib.tar", "valhalla-es-ct.tar"), fabrica.motores.keys.toList())
            assertTrue("el motor de Baleares se libera", fabrica.motores.getValue("valhalla-es-ib.tar").cerrado)
            assertFalse(fabrica.motores.getValue("valhalla-es-ct.tar").cerrado)
        }

    @Test
    fun `una parada en otra region impide elegir tar`() =
        runTest {
            val fabrica = FabricaFalsa(json(palma, soller))
            val e =
                enrutador(
                    fabrica,
                    TarRegional(baleares, tar("valhalla-es-ib.tar")),
                    TarRegional(cataluna, tar("valhalla-es-ct.tar")),
                )

            val r = e.rutaConParadas(palma, listOf(barcelona), soller, PerfilRuta.MAS_RAPIDA)

            assertTrue("$r", r is ResultadoRuta.Error)
            assertTrue(fabrica.motores.isEmpty())
        }

    @Test
    fun `una ruta entre regiones da un aviso claro y no abre ningun motor`() =
        runTest {
            val fabrica = FabricaFalsa(json(palma, soller))
            val e =
                enrutador(
                    fabrica,
                    TarRegional(baleares, tar("valhalla-es-ib.tar")),
                    TarRegional(cataluna, tar("valhalla-es-ct.tar")),
                )

            val r = e.ruta(palma, barcelona, PerfilRuta.MAS_RAPIDA)

            val motivo = (r as ResultadoRuta.Error).motivo
            assertTrue(motivo, "cruza de una región a otra" in motivo)
            assertTrue(motivo, "Illes Balears" in motivo && "Cataluña" in motivo)
            assertTrue(fabrica.motores.isEmpty())
        }

    @Test
    fun `un punto fuera de las regiones instaladas da un aviso distinto`() =
        runTest {
            val fabrica = FabricaFalsa(json(palma, soller))
            val e =
                enrutador(
                    fabrica,
                    TarRegional(baleares, tar("valhalla-es-ib.tar")),
                    TarRegional(cataluna, tar("valhalla-es-ct.tar")),
                )

            val r = e.rutaMedida(palma, emptyList(), madrid, PerfilRuta.MAS_RAPIDA)

            val motivo = (r as ResultadoRuta.Error).motivo
            assertTrue(motivo, "fuera de las regiones con rutas instaladas" in motivo)
            assertTrue(fabrica.motores.isEmpty())
        }

    @Test
    fun `una region sin tar en disco no cuenta`() =
        runTest {
            val fabrica = FabricaFalsa(json(barcelona, girona))
            val e =
                enrutador(
                    fabrica,
                    TarRegional(baleares, File(carpeta.root, "valhalla-es-ib.tar")),
                    TarRegional(cataluna, tar("valhalla-es-ct.tar")),
                )

            // Con un solo tar presente se comporta como una sola región: va a él.
            assertTrue(e.ruta(barcelona, girona, PerfilRuta.MAS_RAPIDA) is ResultadoRuta.Ok)
            assertEquals(listOf("valhalla-es-ct.tar"), fabrica.motores.keys.toList())
        }

    @Test
    fun `sin ningun tar instalado devuelve SinDatos`() =
        runTest {
            val fabrica = FabricaFalsa(json(palma, soller))
            val e = enrutador(fabrica, TarRegional(baleares, File(carpeta.root, "no-existe.tar")))

            assertEquals(ResultadoRuta.SinDatos, e.ruta(palma, soller, PerfilRuta.MAS_RAPIDA))
            assertEquals(ResultadoRuta.SinDatos, enrutador(fabrica).ruta(palma, soller, PerfilRuta.MAS_RAPIDA))
        }

    @Test
    fun `el contorno manda sobre el recuadro cuando hay dos regiones con recuadros solapados`() =
        runTest {
            // Dos regiones con recuadro igual y contornos distintos (oeste y este): decide el contorno.
            val caja = Rectangulo(oeste = 0.0, sur = 0.0, este = 2.0, norte = 1.0)
            val oeste =
                Region(
                    "es-aa",
                    "Oeste",
                    caja,
                    anillos =
                        listOf(
                            listOf(PuntoGeo(0.0, 0.0), PuntoGeo(0.0, 1.0), PuntoGeo(1.0, 1.0), PuntoGeo(1.0, 0.0)),
                        ),
                )
            val este =
                Region(
                    "es-bb",
                    "Este",
                    caja,
                    anillos =
                        listOf(
                            listOf(PuntoGeo(0.0, 1.0), PuntoGeo(0.0, 2.0), PuntoGeo(1.0, 2.0), PuntoGeo(1.0, 1.0)),
                        ),
                )
            val fabrica = FabricaFalsa(json(palma, soller))
            val e =
                enrutador(
                    fabrica,
                    TarRegional(oeste, tar("valhalla-es-aa.tar")),
                    TarRegional(este, tar("valhalla-es-bb.tar")),
                )

            e.ruta(PuntoGeo(0.5, 1.5), PuntoGeo(0.6, 1.6), PerfilRuta.MAS_RAPIDA)

            assertEquals(listOf("valhalla-es-bb.tar"), fabrica.motores.keys.toList())
        }
}
